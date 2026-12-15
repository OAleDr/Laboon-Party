package br.com.laboon.party.minigames.rajada;

import br.com.laboon.party.api.Box;
import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.RoundContext;
import br.com.laboon.party.minigames.common.Cfg;
import br.com.laboon.party.minigames.common.Items;
import br.com.laboon.party.minigames.common.Pushers;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.WindCharge;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityKnockbackByEntityEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Rodada da Rajada. Configuração: {@code charges} (cargas no começo), {@code max-charges}, {@code regen-seconds},
 * {@code shrink-every} (segundos entre cada anel removido; 0 desliga) e {@code shrink-start} (segundos até o primeiro).
 */
final class RajadaRound implements MinigameRound {

    private final RoundContext ctx;
    private final int charges;
    private final int maxCharges;
    private final int regen;
    private final int shrinkEvery;
    private final int shrinkStart;
    private final Pushers pushers = new Pushers(240);
    private final List<List<Block>> rings = new ArrayList<>();
    private int elapsed;

    RajadaRound(RoundContext ctx) {
        this.ctx = ctx;
        Cfg cfg = new Cfg(ctx);
        this.charges = Math.max(1, cfg.i("charges", 6));
        this.maxCharges = Math.max(charges, cfg.i("max-charges", 8));
        this.regen = Math.max(1, cfg.i("regen-seconds", 3));
        this.shrinkEvery = Math.max(0, cfg.i("shrink-every", 12));
        this.shrinkStart = Math.max(0, cfg.i("shrink-start", 25));
    }

    @Override
    public void prepare(Player player) {
        Items.fresh(player);
        player.getInventory().setItem(0, Items.named(Material.WIND_CHARGE, charges, "<aqua><bold>Carga de vento"));
    }

    @Override
    public void start() {
        buildRings();
        ctx.listen(ProjectileLaunchEvent.class, e -> {
            if (e.getEntity() instanceof WindCharge w && w.getShooter() instanceof Player p) ctx.stat(p, "throws", 1);
        });
        ctx.listen(EntityKnockbackByEntityEvent.class, e -> {
            if (!(e.getEntity() instanceof Player victim) || !ctx.isAlive(victim.getUniqueId())) return;
            Player by = Pushers.owner(e.getSourceEntity());
            if (by != null && !by.equals(victim) && ctx.isAlive(by.getUniqueId())) {
                pushers.record(victim, by);
                ctx.stat(by, "hits", 1);
            }
        });
        ctx.broadcast("start", Map.of());
    }

    /** Agrupa os blocos da plataforma em anéis pela distância ao centro (o mais externo some primeiro). */
    private void buildRings() {
        List<Box> boxes = ctx.arena().regions("plataforma");
        if (boxes.isEmpty() || shrinkEvery == 0) return;
        World w = ctx.arena().world();
        double cx = 0, cz = 0;
        int n = 0;
        for (Box b : boxes) {
            cx += (b.minX() + b.maxX() + 1) / 2.0;
            cz += (b.minZ() + b.maxZ() + 1) / 2.0;
            n++;
        }
        cx /= n;
        cz /= n;
        java.util.TreeMap<Integer, List<Block>> byRing = new java.util.TreeMap<>(Comparator.reverseOrder());
        for (Box b : boxes) {
            for (int x = b.minX(); x <= b.maxX(); x++) {
                for (int z = b.minZ(); z <= b.maxZ(); z++) {
                    for (int y = b.minY(); y <= b.maxY(); y++) {
                        Block block = w.getBlockAt(x, y, z);
                        if (block.getType().isAir()) continue;
                        int ring = (int) Math.floor(Math.hypot(x + 0.5 - cx, z + 0.5 - cz) / 2.0);
                        byRing.computeIfAbsent(ring, k -> new ArrayList<>()).add(block);
                    }
                }
            }
        }
        // o anel central (raio < 4) nunca some
        byRing.forEach((ring, blocks) -> {
            if (ring >= 2) rings.add(blocks);
        });
    }

    @Override
    public void second(int secondsLeft) {
        elapsed++;
        if (elapsed % regen == 0) {
            for (Player p : ctx.alive()) {
                if (Items.count(p, Material.WIND_CHARGE) < maxCharges) {
                    p.getInventory().addItem(Items.named(Material.WIND_CHARGE, 1, "<aqua><bold>Carga de vento"));
                }
            }
        }
        if (rings.isEmpty() || elapsed < shrinkStart) return;
        int since = elapsed - shrinkStart;
        if (since % shrinkEvery == shrinkEvery - 3) {
            for (Block b : rings.getFirst()) b.setType(Material.RED_STAINED_GLASS, false); // aviso: vai sumir
            for (Player p : ctx.alive()) ctx.actionBar(p, "shrink-warning", Map.of());
        } else if (since % shrinkEvery == 0 && since > 0) {
            List<Block> ring = rings.removeFirst();
            for (Block b : ring) {
                b.getWorld().spawnParticle(Particle.CLOUD, b.getLocation().add(0.5, 1, 0.5), 1, 0.1, 0.1, 0.1, 0.01);
                b.setType(Material.AIR, false);
            }
            for (Player p : ctx.alive()) p.playSound(p.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 0.7f, 0.8f);
        }
    }

    @Override
    public void onDamage(Player player, EntityDamageEvent event) {
        // a carga de vento direta e as quedas não tiram vida: só empurram
        event.setDamage(0);
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL) event.setCancelled(true);
        if (event instanceof EntityDamageByEntityEvent by) {
            Player p = Pushers.owner(by.getDamager());
            if (p != null) pushers.record(player, p);
        }
    }

    @Override
    public boolean onVoid(Player player) {
        ctx.eliminate(player, pushers.last(player));
        return false;
    }
}

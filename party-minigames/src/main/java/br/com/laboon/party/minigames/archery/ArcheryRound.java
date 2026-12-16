package br.com.laboon.party.minigames.archery;

import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.RoundContext;
import br.com.laboon.party.minigames.common.Cfg;
import br.com.laboon.party.minigames.common.Items;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Rodada de Tiro ao Alvo. Alvos = blocos {@code TARGET} do mapa; o anel acertado é calculado pela distância do ponto
 * de impacto ao centro da face. Alvos-bônus: suportes de armadura invisíveis com um alvo na cabeça que vão e voltam
 * entre pares de marcadores {@code bonus}. Configuração: {@code bonus-points}, {@code long-shot} (distância para +1),
 * {@code bonus-speed} (blocos/s).
 */
final class ArcheryRound implements MinigameRound {

    private final RoundContext ctx;
    private final int bonusPoints;
    private final double longShot;
    private final double bonusSpeed;
    private final List<Mover> movers = new ArrayList<>();

    private record Mover(ArmorStand stand, Location a, Location b, double length) {
    }

    ArcheryRound(RoundContext ctx) {
        this.ctx = ctx;
        Cfg cfg = new Cfg(ctx);
        this.bonusPoints = Math.max(1, cfg.i("bonus-points", 5));
        this.longShot = cfg.d("long-shot", 25);
        this.bonusSpeed = Math.max(0.5, cfg.d("bonus-speed", 3));
    }

    @Override
    public void prepare(Player p) {
        Items.fresh(p);
        ItemStack bow = Items.enchanted(Items.named(Material.BOW, 1, "<gold><bold>Arco do Party"), Enchantment.INFINITY, 1);
        p.getInventory().setItem(0, bow);
        p.getInventory().setItem(9, new ItemStack(Material.ARROW));
    }

    @Override
    public void start() {
        List<Location> marks = ctx.arena().markers("bonus");
        for (int i = 0; i + 1 < marks.size(); i += 2) spawnMover(marks.get(i), marks.get(i + 1));
        if (!movers.isEmpty()) ctx.every(1, 1, this::moveTargets);
        ctx.listen(ProjectileHitEvent.class, this::onHit);
        ctx.listen(EntityShootBowEvent.class, e -> {
            if (e.getEntity() instanceof Player p && ctx.isAlive(p.getUniqueId())) {
                ctx.stat(p, "shots", 1);
                if (e.getProjectile() instanceof AbstractArrow arrow) arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            }
        });
        ctx.listen(PlayerArmorStandManipulateEvent.class, e -> e.setCancelled(true));
        ctx.broadcast("start", Map.of());
    }

    private void spawnMover(Location a, Location b) {
        ArmorStand stand = ctx.arena().world().spawn(a, ArmorStand.class, s -> {
            s.setInvisible(true);
            s.setGravity(false);
            s.setInvulnerable(true);
            s.setPersistent(false);
            s.setBasePlate(false);
            s.setGlowing(true);
            s.getEquipment().setHelmet(new ItemStack(Material.GOLD_BLOCK));
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                try {
                    s.addEquipmentLock(slot, ArmorStand.LockType.REMOVING_OR_CHANGING);
                } catch (IllegalArgumentException ignored) {
                    // slots que o suporte não tem
                }
            }
        });
        movers.add(new Mover(stand, a.clone(), b.clone(), Math.max(0.1, a.distance(b))));
    }

    private void moveTargets() {
        double t = ctx.elapsedMillis() / 1000.0 * bonusSpeed;
        for (Mover m : movers) {
            if (!m.stand.isValid()) continue;
            double phase = (t % (2 * m.length)) / m.length; // 0..2
            double f = phase <= 1 ? phase : 2 - phase;
            Vector d = m.b.toVector().subtract(m.a.toVector()).multiply(f);
            m.stand.teleport(m.a.clone().add(d));
        }
    }

    private void onHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof AbstractArrow arrow) || !(arrow.getShooter() instanceof Player p) || !ctx.isAlive(p.getUniqueId())) return;
        if (!p.getWorld().equals(arrow.getWorld())) return;
        double distance = p.getLocation().distance(arrow.getLocation());
        int bonus = distance >= longShot ? 1 : 0;
        if (e.getHitEntity() instanceof ArmorStand stand && movers.stream().anyMatch(m -> m.stand.equals(stand))) {
            e.setCancelled(true);
            arrow.remove();
            award(p, bonusPoints + bonus, stand.getLocation().add(0, 1.8, 0), true);
            ctx.stat(p, "bonus_hits", 1);
            return;
        }
        Block block = e.getHitBlock();
        BlockFace face = e.getHitBlockFace();
        if (block == null || face == null || block.getType() != Material.TARGET) return;
        Location hit = arrow.getLocation();
        Vector c = block.getLocation().toVector().add(new Vector(0.5, 0.5, 0.5));
        Vector off = hit.toVector().subtract(c);
        double du;
        double dv;
        switch (face) {
            case UP, DOWN -> { du = off.getX(); dv = off.getZ(); }
            case EAST, WEST -> { du = off.getY(); dv = off.getZ(); }
            default -> { du = off.getX(); dv = off.getY(); }
        }
        double r = Math.max(Math.abs(du), Math.abs(dv));
        int ring = r < 0.13 ? 3 : r < 0.3 ? 2 : 1;
        arrow.remove();
        award(p, ring + bonus, block.getRelative(face).getLocation().add(0.5, 0.5, 0.5), ring == 3);
        if (ring == 3) ctx.stat(p, "bullseyes", 1);
    }

    private void award(Player p, int points, Location at, boolean big) {
        ctx.addScore(p, points);
        ctx.stat(p, "hits", 1);
        at.getWorld().spawnParticle(big ? Particle.TOTEM_OF_UNDYING : Particle.CRIT, at, big ? 20 : 8, 0.2, 0.2, 0.2, 0.15);
        p.playSound(p.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.8f, big ? 1.6f : 1.1f);
        ctx.actionBar(p, "hit", Map.of("points", String.valueOf(points), "score", String.valueOf(ctx.score(p.getUniqueId()))));
    }

    @Override
    public void onDamage(Player player, EntityDamageEvent event) {
        event.setCancelled(true);
    }

    @Override
    public boolean onVoid(Player player) {
        player.teleport(ctx.arena().spawn(ctx.random().nextInt(Math.max(1, ctx.arena().spawns().size()))));
        player.setFallDistance(0);
        return false;
    }

    @Override
    public void cleanup() {
        movers.forEach(m -> m.stand.remove());
        movers.clear();
    }
}

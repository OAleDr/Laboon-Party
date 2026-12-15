package br.com.laboon.party.minigames.elytra;

import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.RoundContext;
import br.com.laboon.party.minigames.common.Cfg;
import br.com.laboon.party.minigames.common.Course;
import br.com.laboon.party.minigames.common.Items;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Rodada da corrida de élitros. Cada jogador vê o próximo anel desenhado com partículas só para ele (o seguinte em
 * cinza). Configuração: {@code ring-radius} (padrão 4), {@code fireworks} (iniciais), {@code max-fireworks}.
 */
final class ElytraRound implements MinigameRound {

    private final RoundContext ctx;
    private final Course course;
    private final List<Location> rings;
    private final double radius;
    private final int fireworks;
    private final int maxFireworks;
    private final Map<UUID, Location> spawn = new HashMap<>();
    private final Map<UUID, Integer> lastCount = new HashMap<>();
    private final Map<UUID, Long> lastReset = new HashMap<>();

    ElytraRound(RoundContext ctx) {
        this.ctx = ctx;
        Cfg cfg = new Cfg(ctx);
        this.radius = Math.max(2, cfg.d("ring-radius", 4));
        this.course = new Course(ctx, "anel", radius);
        this.rings = ctx.arena().markers("anel");
        this.fireworks = Math.max(0, cfg.i("fireworks", 3));
        this.maxFireworks = Math.max(fireworks, cfg.i("max-fireworks", 5));
    }

    @Override
    public void prepare(Player p) {
        Items.fresh(p);
        spawn.put(p.getUniqueId(), p.getLocation().clone());
        ItemStack elytra = Items.enchanted(Items.named(Material.ELYTRA, 1, "<aqua><bold>Élitros"), Enchantment.BINDING_CURSE, 1);
        p.getInventory().setChestplate(elytra);
        if (fireworks > 0) p.getInventory().setItem(0, Items.named(Material.FIREWORK_ROCKET, fireworks, "<gold><bold>Foguete",
                "<gray>Botão direito voando: impulso."));
        lastCount.put(p.getUniqueId(), 0);
    }

    @Override
    public void start() {
        ctx.listen(PlayerMoveEvent.class, this::onMove);
        ctx.listen(InventoryClickEvent.class, e -> {
            if (e.getWhoClicked() instanceof Player p && ctx.isAlive(p.getUniqueId())) e.setCancelled(true);
        });
        ctx.every(5, 5, this::drawRings);
        ctx.broadcast("start", Map.of("rings", String.valueOf(rings.size())));
    }

    private void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!ctx.isAlive(p.getUniqueId())) return;
        Location to = e.getTo();
        if (course.check(p, to)) {
            ctx.record(p, "elytra_time", ctx.elapsedMillis());
            return;
        }
        int n = course.reached(p);
        if (n > lastCount.getOrDefault(p.getUniqueId(), 0)) {
            lastCount.put(p.getUniqueId(), n);
            int have = Items.count(p, Material.FIREWORK_ROCKET);
            if (have < maxFireworks) p.getInventory().addItem(Items.named(Material.FIREWORK_ROCKET, 1, "<gold><bold>Foguete",
                    "<gray>Botão direito voando: impulso."));
            ctx.stat(p, "rings", 1);
        }
        // pousou fora da largada: volta planando do último anel
        Location start = spawn.get(p.getUniqueId());
        boolean leftStart = n > 0 || (start != null && to.getY() < start.getY() - 4);
        if (leftStart && p.isOnGround() && !p.isGliding() && !course.inFinish(to)) reset(p);
    }

    private void reset(Player p) {
        long now = System.currentTimeMillis();
        if (now - lastReset.getOrDefault(p.getUniqueId(), 0L) < 1200) return;
        lastReset.put(p.getUniqueId(), now);
        int n = course.reached(p);
        Location at = course.respawn(p, spawn.get(p.getUniqueId())).add(0, 1, 0);
        if (n < rings.size()) {
            Vector dir = rings.get(n).toVector().subtract(at.toVector());
            if (dir.lengthSquared() > 0.01) at.setDirection(dir);
        }
        p.teleport(at);
        p.setFallDistance(0);
        p.setVelocity(at.getDirection().multiply(0.6));
        ctx.later(2, () -> {
            if (ctx.isAlive(p.getUniqueId()) && !p.isOnGround()) p.setGliding(true);
        });
        p.playSound(p.getLocation(), Sound.ITEM_ELYTRA_FLYING, 0.3f, 1.5f);
        ctx.stat(p, "resets", 1);
    }

    private void drawRings() {
        Particle.DustOptions next = new Particle.DustOptions(Color.fromRGB(255, 200, 40), 1.6f);
        Particle.DustOptions after = new Particle.DustOptions(Color.fromRGB(150, 150, 150), 1.2f);
        for (Player p : ctx.alive()) {
            int n = course.reached(p);
            if (n < rings.size()) circle(p, rings.get(n), next);
            if (n + 1 < rings.size()) circle(p, rings.get(n + 1), after);
        }
    }

    /** Anel vertical virado para a direção do marcador (yaw). */
    private void circle(Player viewer, Location c, Particle.DustOptions dust) {
        double yaw = Math.toRadians(c.getYaw());
        double rx = Math.cos(yaw);
        double rz = Math.sin(yaw);
        int points = 28;
        for (int i = 0; i < points; i++) {
            double a = 2 * Math.PI * i / points;
            double h = Math.cos(a) * radius;
            double v = Math.sin(a) * radius;
            viewer.spawnParticle(Particle.DUST, c.getX() + rx * h, c.getY() + v, c.getZ() + rz * h, 1, 0, 0, 0, 0, dust);
        }
    }

    @Override
    public void onDamage(Player player, EntityDamageEvent event) {
        event.setCancelled(true);
    }

    @Override
    public boolean onVoid(Player player) {
        lastReset.remove(player.getUniqueId());
        reset(player);
        return false;
    }

    @Override
    public void cleanup() {
        for (Player p : ctx.players()) {
            p.setGliding(false);
            p.getInventory().setChestplate(null);
        }
    }
}

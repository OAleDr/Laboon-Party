package br.com.laboon.party.minigames.snowball;

import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.RoundContext;
import br.com.laboon.party.minigames.common.Cfg;
import br.com.laboon.party.minigames.common.Items;
import br.com.laboon.party.minigames.common.Pushers;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.util.Vector;

import java.util.Map;

/**
 * Rodada de Snowball War. Configuração: {@code ammo} (bolas no começo), {@code max-ammo}, {@code regen-seconds}
 * (1 bola a cada N segundos), {@code knockback} (força horizontal) e {@code lift} (impulso vertical).
 */
final class SnowballRound implements MinigameRound {

    private final RoundContext ctx;
    private final int ammo;
    private final int maxAmmo;
    private final int regen;
    private final double knockback;
    private final double lift;
    private final Pushers pushers = new Pushers(200);
    private int tick;

    SnowballRound(RoundContext ctx) {
        this.ctx = ctx;
        Cfg cfg = new Cfg(ctx);
        this.ammo = Math.max(1, cfg.i("ammo", 16));
        this.maxAmmo = Math.max(ammo, cfg.i("max-ammo", 24));
        this.regen = Math.max(1, cfg.i("regen-seconds", 2));
        this.knockback = cfg.d("knockback", 1.15);
        this.lift = cfg.d("lift", 0.42);
    }

    @Override
    public void prepare(Player player) {
        Items.fresh(player);
        player.getInventory().setItem(0, Items.named(Material.SNOWBALL, ammo, "<white><bold>Bola de neve"));
    }

    @Override
    public void start() {
        ctx.listen(ProjectileLaunchEvent.class, e -> {
            if (e.getEntity() instanceof Snowball s && s.getShooter() instanceof Player p && ctx.isAlive(p.getUniqueId())) {
                ctx.stat(p, "throws", 1);
            }
        });
        ctx.broadcast("start", Map.of());
    }

    @Override
    public void second(int secondsLeft) {
        if (++tick % regen != 0) return;
        for (Player p : ctx.alive()) {
            if (Items.count(p, Material.SNOWBALL) < maxAmmo) {
                p.getInventory().addItem(Items.named(Material.SNOWBALL, 1, "<white><bold>Bola de neve"));
            }
        }
    }

    @Override
    public void onDamage(Player player, EntityDamageEvent event) {
        if (!(event instanceof EntityDamageByEntityEvent by) || !(by.getDamager() instanceof Snowball ball)) {
            event.setCancelled(true); // socos, queda: nada
            return;
        }
        event.setDamage(0);
        Player shooter = Pushers.owner(ball);
        if (shooter == null || !ctx.isAlive(shooter.getUniqueId())) return;
        pushers.record(player, shooter);
        ctx.stat(shooter, "hits", 1);
        Vector dir = ball.getVelocity().setY(0);
        if (dir.lengthSquared() < 1.0E-4) dir = player.getLocation().toVector().subtract(shooter.getLocation().toVector()).setY(0);
        Vector push = dir.normalize().multiply(knockback).setY(lift);
        ctx.later(1, () -> player.setVelocity(push));
        player.getWorld().spawnParticle(Particle.ITEM_SNOWBALL, player.getLocation().add(0, 1, 0), 8, 0.2, 0.3, 0.2, 0.05);
        shooter.playSound(shooter.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.5f, 1.6f);
    }

    @Override
    public boolean onVoid(Player player) {
        ctx.eliminate(player, pushers.last(player));
        return false;
    }
}

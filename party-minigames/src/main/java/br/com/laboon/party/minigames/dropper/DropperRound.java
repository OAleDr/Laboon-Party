package br.com.laboon.party.minigames.dropper;

import br.com.laboon.party.api.Box;
import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.RoundContext;
import br.com.laboon.party.minigames.common.Cfg;
import br.com.laboon.party.minigames.common.Items;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Rodada do Dropper. Progresso = níveis concluídos + profundidade alcançada no nível atual (desempate de quem não
 * chega). Configuração: {@code night-vision} (enxergar no poço) e {@code fail-limit} (0 = sem limite; ao passar,
 * a pessoa para de tentar e fica com o progresso que tem).
 */
final class DropperRound implements MinigameRound {

    private final RoundContext ctx;
    private final List<Location> levels;
    private final List<Box> finishes;
    private final boolean nightVision;
    private final int failLimit;
    private final Map<UUID, Location> start = new HashMap<>();
    private final Map<UUID, Integer> level = new HashMap<>();
    private final Map<UUID, Double> best = new HashMap<>();
    private final Map<UUID, Integer> fails = new HashMap<>();
    private final Map<UUID, Long> immuneUntil = new HashMap<>();

    DropperRound(RoundContext ctx) {
        this.ctx = ctx;
        this.levels = ctx.arena().markers("nivel");
        this.finishes = ctx.arena().regions("chegada");
        Cfg cfg = new Cfg(ctx);
        this.nightVision = cfg.b("night-vision", true);
        this.failLimit = Math.max(0, cfg.i("fail-limit", 0));
    }

    @Override
    public void prepare(Player p) {
        Items.fresh(p);
        start.put(p.getUniqueId(), p.getLocation().clone());
        level.put(p.getUniqueId(), 0);
        if (nightVision) p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 20 * 600, 0, false, false, false));
    }

    @Override
    public void start() {
        ctx.listen(PlayerMoveEvent.class, this::onMove);
        ctx.broadcast("start", Map.of("levels", String.valueOf(finishes.isEmpty() ? 1 : levels.size() + 1)));
    }

    private Location levelStart(Player p) {
        int n = level.getOrDefault(p.getUniqueId(), 0);
        return n == 0 ? start.get(p.getUniqueId()).clone() : levels.get(n - 1).clone();
    }

    private void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!ctx.isAlive(p.getUniqueId())) return;
        Location to = e.getTo();
        int n = level.getOrDefault(p.getUniqueId(), 0);
        // profundidade no nível atual como progresso fino
        Location from = levelStart(p);
        double depth = Math.max(0, from.getY() - to.getY());
        double progress = n + Math.min(0.99, depth / 200.0);
        if (progress > best.getOrDefault(p.getUniqueId(), 0.0)) {
            best.put(p.getUniqueId(), progress);
            ctx.setProgress(p, progress);
        }
        if (n < finishes.size() && finishes.get(n).contains(to)) {
            ctx.stat(p, "levels", 1);
            if (n + 1 >= finishes.size() || n >= levels.size()) {
                ctx.record(p, "dropper_time", ctx.elapsedMillis());
                ctx.complete(p);
                return;
            }
            level.put(p.getUniqueId(), n + 1);
            ctx.setProgress(p, n + 1);
            best.put(p.getUniqueId(), (double) (n + 1));
            immuneUntil.put(p.getUniqueId(), System.currentTimeMillis() + 1500);
            p.teleport(levels.get(n));
            p.setFallDistance(0);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
            ctx.title(p, "level.title", "level.subtitle", Map.of("level", String.valueOf(n + 2),
                    "levels", String.valueOf(levels.size() + 1)));
        }
    }

    private void fail(Player p) {
        Long immune = immuneUntil.get(p.getUniqueId());
        if (immune != null && System.currentTimeMillis() < immune) return;
        int f = fails.merge(p.getUniqueId(), 1, Integer::sum);
        ctx.stat(p, "fails", 1);
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 10, 0.3, 0.3, 0.3, 0.02);
        if (failLimit > 0 && f >= failLimit) {
            ctx.send(p, "out-of-tries", Map.of());
            ctx.eliminate(p, null);
            return;
        }
        immuneUntil.put(p.getUniqueId(), System.currentTimeMillis() + 800);
        p.teleport(levelStart(p));
        p.setFallDistance(0);
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1f);
        ctx.actionBar(p, "fail", Map.of("fails", String.valueOf(f)));
    }

    @Override
    public void onDamage(Player player, EntityDamageEvent event) {
        event.setCancelled(true);
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL && ctx.isAlive(player.getUniqueId())) fail(player);
    }

    @Override
    public boolean onVoid(Player player) {
        fail(player);
        return false;
    }

    @Override
    public void onEliminated(Player player) {
        player.removePotionEffect(PotionEffectType.NIGHT_VISION);
    }

    @Override
    public void cleanup() {
        for (Player p : ctx.players()) p.removePotionEffect(PotionEffectType.NIGHT_VISION);
    }
}

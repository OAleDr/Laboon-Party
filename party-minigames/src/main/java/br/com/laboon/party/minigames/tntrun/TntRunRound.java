package br.com.laboon.party.minigames.tntrun;

import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.RoundContext;
import br.com.laboon.party.minigames.common.Cfg;
import br.com.laboon.party.minigames.common.Items;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Rodada de TNT Run. Configuração: {@code floor} (blocos que somem), {@code delay-ticks} (quanto o bloco dura depois
 * de pisado), {@code double-jumps} e {@code grace-seconds} (segundos iniciais em que nada some).
 */
final class TntRunRound implements MinigameRound {

    private static final double[][] CORNERS = {{0, 0}, {0.3, 0.3}, {-0.3, 0.3}, {0.3, -0.3}, {-0.3, -0.3}};

    private final RoundContext ctx;
    private final Set<Material> floor;
    private final int delay;
    private final int grace;
    private final int doubleJumps;
    private final Set<Block> scheduled = new HashSet<>();
    private final Map<UUID, Integer> jumpsLeft = new HashMap<>();
    private int elapsed;

    TntRunRound(RoundContext ctx) {
        this.ctx = ctx;
        Cfg cfg = new Cfg(ctx);
        this.floor = new HashSet<>(cfg.materials("floor", List.of(Material.SAND, Material.RED_SAND, Material.GRAVEL,
                Material.SUSPICIOUS_SAND, Material.SUSPICIOUS_GRAVEL)));
        this.delay = Math.max(2, cfg.i("delay-ticks", 8));
        this.grace = Math.max(0, cfg.i("grace-seconds", 2));
        this.doubleJumps = Math.max(0, cfg.i("double-jumps", 3));
    }

    @Override
    public void prepare(Player p) {
        Items.fresh(p);
        p.setGameMode(GameMode.ADVENTURE);
        jumpsLeft.put(p.getUniqueId(), doubleJumps);
        if (doubleJumps > 0) p.getInventory().setItem(4, Items.named(Material.FEATHER, doubleJumps, "<yellow><bold>Pulo duplo",
                "<gray>Espaço duas vezes no ar."));
    }

    @Override
    public void start() {
        ctx.every(2, 2, this::tick);
        ctx.listen(PlayerToggleFlightEvent.class, this::onFlight);
        for (Player p : ctx.alive()) if (doubleJumps > 0) p.setAllowFlight(true);
        ctx.broadcast("start", Map.of());
    }

    @Override
    public void second(int secondsLeft) {
        elapsed++;
    }

    private void tick() {
        if (elapsed < grace) return;
        for (Player p : ctx.alive()) {
            Location at = p.getLocation();
            for (double[] c : CORNERS) {
                Block below = at.clone().add(c[0], -0.2, c[1]).getBlock();
                if (!floor.contains(below.getType()) || !scheduled.add(below)) continue;
                ctx.later(delay, () -> remove(below));
            }
        }
    }

    private void remove(Block b) {
        if (!floor.contains(b.getType())) return;
        b.setType(Material.AIR, false);
        Block under = b.getRelative(0, -1, 0);
        if (under.getType() == Material.TNT) under.setType(Material.AIR, false);
        b.getWorld().spawnParticle(Particle.BLOCK, b.getLocation().add(0.5, 0.5, 0.5), 6, 0.3, 0.3, 0.3,
                Material.SAND.createBlockData());
    }

    private void onFlight(PlayerToggleFlightEvent e) {
        Player p = e.getPlayer();
        if (!ctx.isAlive(p.getUniqueId()) || p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;
        e.setCancelled(true);
        p.setFlying(false);
        int left = jumpsLeft.getOrDefault(p.getUniqueId(), 0);
        if (left <= 0) {
            p.setAllowFlight(false);
            return;
        }
        jumpsLeft.put(p.getUniqueId(), left - 1);
        p.setVelocity(p.getLocation().getDirection().multiply(0.6).setY(0.9));
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 1f, 1.2f);
        ctx.stat(p, "double_jumps", 1);
        var feather = p.getInventory().getItem(4);
        if (feather != null) feather.setAmount(left - 1);
        if (left - 1 <= 0) p.setAllowFlight(false);
    }

    @Override
    public void onDamage(Player player, EntityDamageEvent event) {
        event.setCancelled(true);
    }

    @Override
    public void onEliminated(Player player) {
        jumpsLeft.remove(player.getUniqueId());
    }

    @Override
    public void cleanup() {
        for (Player p : ctx.players()) {
            p.setAllowFlight(false);
            p.setFlying(false);
        }
    }
}

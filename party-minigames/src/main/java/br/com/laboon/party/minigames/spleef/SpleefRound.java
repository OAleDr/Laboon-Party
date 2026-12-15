package br.com.laboon.party.minigames.spleef;

import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.RoundContext;
import br.com.laboon.party.minigames.common.Cfg;
import br.com.laboon.party.minigames.common.Items;
import br.com.laboon.party.minigames.common.Pushers;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Rodada de Spleef. Configuração: {@code blocks} (o que pode ser quebrado), {@code snowballs} (bolas por bloco
 * quebrado; 0 desliga), {@code liquid-eliminates} e {@code grace-seconds} (sem quebrar no começo).
 */
final class SpleefRound implements MinigameRound {

    private final RoundContext ctx;
    private final Set<Material> breakable;
    private final int snowballs;
    private final boolean liquid;
    private final int grace;
    private final Pushers pushers = new Pushers(160);
    private final Map<UUID, Set<Block>> brokenUnder = new HashMap<>();
    private int elapsed;

    SpleefRound(RoundContext ctx) {
        this.ctx = ctx;
        Cfg cfg = new Cfg(ctx);
        this.breakable = new HashSet<>(cfg.materials("blocks", List.of(Material.SNOW_BLOCK)));
        this.snowballs = Math.max(0, cfg.i("snowballs", 1));
        this.liquid = cfg.b("liquid-eliminates", true);
        this.grace = Math.max(0, cfg.i("grace-seconds", 3));
    }

    @Override
    public void prepare(Player p) {
        Items.fresh(p);
        p.setGameMode(GameMode.SURVIVAL);
        p.getInventory().setItem(0, Items.enchanted(Items.named(Material.DIAMOND_SHOVEL, 1, "<aqua><bold>Pá de Spleef"),
                Enchantment.EFFICIENCY, 5));
    }

    @Override
    public void start() {
        ctx.listen(BlockDamageEvent.class, e -> {
            if (canBreak(e.getPlayer(), e.getBlock())) e.setInstaBreak(true);
        });
        ctx.listen(BlockBreakEvent.class, this::onBreak);
        ctx.listen(ProjectileHitEvent.class, this::onHit);
        ctx.listen(org.bukkit.event.player.PlayerMoveEvent.class, e -> {
            Player p = e.getPlayer();
            if (liquid && ctx.isAlive(p.getUniqueId()) && e.getTo().getBlock().isLiquid()) ctx.eliminate(p, pushers.last(p));
        });
        ctx.broadcast("start", Map.of());
    }

    @Override
    public void second(int secondsLeft) {
        elapsed++;
    }

    private boolean canBreak(Player p, Block b) {
        return elapsed >= grace && ctx.isAlive(p.getUniqueId()) && breakable.contains(b.getType());
    }

    private void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (!canBreak(p, e.getBlock())) return; // o núcleo já cancelou
        e.setCancelled(false);
        e.setDropItems(false);
        e.setExpToDrop(0);
        ctx.stat(p, "blocks", 1);
        credit(e.getBlock(), p);
        if (snowballs > 0) p.getInventory().addItem(Items.named(Material.SNOWBALL, snowballs, "<white><bold>Bola de neve"));
    }

    private void onHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Snowball ball) || !(ball.getShooter() instanceof Player p) || !ctx.isAlive(p.getUniqueId())) return;
        Block b = e.getHitBlock();
        if (b == null || !canBreak(p, b)) return;
        credit(b, p);
        b.setType(Material.AIR, false);
        b.getWorld().playSound(b.getLocation(), Sound.BLOCK_SNOW_BREAK, 1f, 1f);
        ctx.stat(p, "snowball_breaks", 1);
    }

    /** Quem quebra um bloco embaixo de alguém ganha o abate se essa pessoa cair logo depois. */
    private void credit(Block b, Player breaker) {
        for (Player other : ctx.alive()) {
            if (other.equals(breaker)) continue;
            var at = other.getLocation();
            if (Math.abs(at.getX() - (b.getX() + 0.5)) < 1.3 && Math.abs(at.getZ() - (b.getZ() + 0.5)) < 1.3
                    && at.getY() - b.getY() < 2.5 && at.getY() >= b.getY()) {
                pushers.record(other, breaker);
            }
        }
    }

    @Override
    public void onDamage(Player player, EntityDamageEvent event) {
        event.setCancelled(true);
    }

    @Override
    public boolean onVoid(Player player) {
        ctx.eliminate(player, pushers.last(player));
        return false;
    }
}

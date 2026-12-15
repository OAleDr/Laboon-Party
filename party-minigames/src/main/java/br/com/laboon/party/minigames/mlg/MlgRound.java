package br.com.laboon.party.minigames.mlg;

import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.RoundContext;
import br.com.laboon.party.minigames.common.Cfg;
import br.com.laboon.party.minigames.common.Items;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerMoveEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Uma rodada de MLG. Ciclo de cada salto: jogadores no ponto de salto (bloco de vidro embaixo) → contagem curta → o
 * vidro some → cada um cai até salvar (chegou embaixo sem dano de queda) ou falhar (tomou dano de queda, caiu no
 * vazio ou o tempo do salto acabou). Depois de todos, limpa o que foi colocado e começa o próximo salto, mais alto.
 */
final class MlgRound implements MinigameRound {

    private enum State { WAITING, FALLING, SAVED, FAILED }

    private final RoundContext ctx;
    private final int jumps;
    private final int heightStep;
    private final int jumpTimeout;
    private final List<Material> saves;
    private final Map<UUID, State> state = new HashMap<>();
    private final Map<UUID, Location> dropPoint = new HashMap<>();
    private final Map<UUID, Long> releasedAt = new HashMap<>();
    private final Set<Block> placed = new HashSet<>();
    private final List<Block> platforms = new ArrayList<>();
    private int jump;
    private Material item;
    private int jumpSeconds;
    private boolean falling;

    MlgRound(RoundContext ctx) {
        this.ctx = ctx;
        Cfg cfg = new Cfg(ctx);
        this.jumps = Math.max(1, cfg.i("jumps", 4));
        this.heightStep = Math.max(0, cfg.i("height-step", 4));
        this.jumpTimeout = Math.max(4, cfg.i("jump-timeout", 10));
        this.saves = cfg.materials("items", List.of(Material.WATER_BUCKET, Material.SLIME_BLOCK, Material.COBWEB,
                Material.POWDER_SNOW_BUCKET, Material.WIND_CHARGE));
    }

    @Override
    public void prepare(Player player) {
        Items.fresh(player);
        player.setGameMode(GameMode.SURVIVAL);
        player.setCollidable(false);
    }

    @Override
    public void start() {
        ctx.listen(PlayerMoveEvent.class, this::onMove);
        ctx.listen(BlockPlaceEvent.class, this::onPlace);
        ctx.listen(PlayerBucketEmptyEvent.class, this::onBucket);
        ctx.listen(PlayerBucketFillEvent.class, e -> e.setCancelled(true));
        nextJump();
    }

    /** Prepara o próximo salto (ou termina a rodada). */
    private void nextJump() {
        clearPlaced();
        if (jump >= jumps || ctx.alive().isEmpty()) {
            ctx.end();
            return;
        }
        jump++;
        item = saves.get((jump - 1) % saves.size());
        falling = false;
        int i = 0;
        for (Player p : ctx.alive()) {
            Location drop = ctx.arena().spawn(i++).add(0, (jump - 1) * heightStep, 0);
            dropPoint.put(p.getUniqueId(), drop);
            Block under = drop.clone().subtract(0, 1, 0).getBlock();
            if (under.getType().isAir()) under.setType(Material.GLASS, false);
            platforms.add(under); // some na largada (no 1º salto é o bloco do mapa embaixo do spawn)
            state.put(p.getUniqueId(), State.WAITING);
            p.teleport(drop);
            p.setFallDistance(0);
            p.setVelocity(p.getVelocity().zero());
            p.getInventory().clear();
            p.getInventory().setItem(0, Items.named(item, 1, "<aqua><bold>Salvamento"));
            p.getInventory().setHeldItemSlot(0);
            ctx.title(p, "jump.title", "jump.subtitle", Map.of("jump", String.valueOf(jump), "jumps", String.valueOf(jumps),
                    "item", itemName(item)));
        }
        int[] left = {3};
        ctx.every(20, 20, new Runnable() {
            private boolean done;

            @Override
            public void run() {
                if (done) return;
                if (left[0] > 0) {
                    for (Player p : ctx.alive()) {
                        ctx.actionBar(p, "jump.countdown", Map.of("seconds", String.valueOf(left[0])));
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.4f);
                    }
                    left[0]--;
                    return;
                }
                done = true;
                release();
            }
        });
    }

    private void release() {
        for (Block b : platforms) b.setType(Material.AIR, false);
        platforms.clear();
        falling = true;
        jumpSeconds = 0;
        long now = System.currentTimeMillis();
        for (Player p : ctx.alive()) {
            state.put(p.getUniqueId(), State.FALLING);
            releasedAt.put(p.getUniqueId(), now);
            ctx.stat(p, "attempts", 1);
            p.playSound(p.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1f, 0.8f);
        }
    }

    @Override
    public void second(int secondsLeft) {
        if (!falling) return;
        if (++jumpSeconds >= jumpTimeout) {
            for (Player p : ctx.alive()) if (state.get(p.getUniqueId()) == State.FALLING) fail(p);
        }
        checkJumpOver();
    }

    private void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!falling || state.get(p.getUniqueId()) != State.FALLING) return;
        Location drop = dropPoint.get(p.getUniqueId());
        if (drop == null || e.getTo().getY() > drop.getY() - 3) return;
        Block feet = e.getTo().getBlock();
        boolean cushioned = feet.getType() == Material.WATER || feet.getType() == Material.POWDER_SNOW
                || feet.getType() == Material.COBWEB || feet.getType() == Material.SLIME_BLOCK
                || e.getTo().clone().subtract(0, 0.1, 0).getBlock().getType() == Material.SLIME_BLOCK;
        if (cushioned || p.isOnGround()) {
            // espera o tick do impacto: se houver dano de queda, onDamage marca a falha antes
            ctx.later(3, () -> {
                if (state.get(p.getUniqueId()) == State.FALLING && p.getFallDistance() < 3.5f) save(p);
            });
        }
    }

    private void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        if (state.get(p.getUniqueId()) != State.FALLING || e.getBlockPlaced().getType() != item) return;
        e.setCancelled(false);
        placed.add(e.getBlockPlaced());
    }

    private void onBucket(PlayerBucketEmptyEvent e) {
        if (state.get(e.getPlayer().getUniqueId()) != State.FALLING) {
            e.setCancelled(true);
            return;
        }
        placed.add(e.getBlockClicked().getRelative(e.getBlockFace()));
    }

    @Override
    public void onDamage(Player player, EntityDamageEvent event) {
        event.setCancelled(true);
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL && state.get(player.getUniqueId()) == State.FALLING) {
            fail(player);
        }
    }

    @Override
    public boolean onLethalDamage(Player player, EntityDamageEvent event) {
        return false;
    }

    @Override
    public boolean onVoid(Player player) {
        if (state.get(player.getUniqueId()) == State.FALLING) fail(player);
        player.teleport(ctx.arena().spectator());
        return false;
    }

    private void save(Player p) {
        state.put(p.getUniqueId(), State.SAVED);
        ctx.addScore(p, 1);
        ctx.stat(p, "saves", 1);
        Long t = releasedAt.get(p.getUniqueId());
        if (t != null) ctx.record(p, "fastest_save", System.currentTimeMillis() - t);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.6f);
        ctx.title(p, "saved.title", "saved.subtitle", Map.of("score", String.valueOf(ctx.score(p.getUniqueId()))));
        p.getInventory().clear();
        checkJumpOver();
    }

    private void fail(Player p) {
        state.put(p.getUniqueId(), State.FAILED);
        p.setFallDistance(0);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, 1f, 0.8f);
        ctx.title(p, "failed.title", "failed.subtitle", Map.of());
        p.getInventory().clear();
        checkJumpOver();
    }

    private void checkJumpOver() {
        if (!falling) return;
        for (Player p : ctx.alive()) if (state.get(p.getUniqueId()) == State.FALLING) return;
        falling = false;
        int saved = 0;
        for (Player p : ctx.alive()) if (state.get(p.getUniqueId()) == State.SAVED) saved++;
        ctx.broadcast("jump.result", Map.of("jump", String.valueOf(jump), "saved", String.valueOf(saved),
                "total", String.valueOf(ctx.alive().size())));
        ctx.later(50, this::nextJump);
    }

    private void clearPlaced() {
        for (Block b : placed) b.setType(Material.AIR, false);
        placed.clear();
    }

    private static String itemName(Material m) {
        return switch (m) {
            case WATER_BUCKET -> "Balde de água";
            case POWDER_SNOW_BUCKET -> "Neve em pó";
            case COBWEB -> "Teia";
            case SLIME_BLOCK -> "Bloco de slime";
            case WIND_CHARGE -> "Carga de vento";
            case HAY_BLOCK -> "Fardo de feno";
            case TWISTING_VINES -> "Vinhas";
            case LADDER -> "Escada";
            default -> m.name().toLowerCase().replace('_', ' ');
        };
    }

    @Override
    public void cleanup() {
        clearPlaced();
        for (Player p : ctx.players()) p.setCollidable(true);
    }
}

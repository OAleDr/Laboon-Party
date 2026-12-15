package br.com.laboon.party.minigames.redlight;

import br.com.laboon.party.api.Box;
import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.RoundContext;
import br.com.laboon.party.minigames.common.Cfg;
import br.com.laboon.party.minigames.common.Items;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Rodada da Batatinha Frita. Verde (2–5 s) → amarelo (aviso curto) → vermelho (2–4 s). A boneca (abóbora gigante
 * exibida) vira de costas no verde e de frente no vermelho; a bossbar mostra a luz. Progresso = quão perto da
 * chegada. Configuração: {@code eliminate}, {@code tolerance} (blocos de folga), {@code green-min/max},
 * {@code red-min/max}, {@code reaction-ms} (tempo de reação depois do vermelho).
 */
final class RedLightRound implements MinigameRound {

    private enum Light { GREEN, YELLOW, RED }

    private final RoundContext ctx;
    private final Box finish;
    private final boolean eliminate;
    private final double tolerance;
    private final int greenMin, greenMax, redMin, redMax;
    private final long reactionMs;
    private final Map<UUID, Location> spawn = new HashMap<>();
    private final Map<UUID, Location> frozenAt = new HashMap<>();
    private final BossBar bar;
    private final double startDistance;
    private Light light = Light.GREEN;
    private long redSince;
    private BlockDisplay doll;

    RedLightRound(RoundContext ctx) {
        this.ctx = ctx;
        Cfg cfg = new Cfg(ctx);
        List<Box> regions = ctx.arena().regions("chegada");
        this.finish = regions.isEmpty() ? null : regions.getFirst();
        this.eliminate = cfg.b("eliminate", false);
        this.tolerance = cfg.d("tolerance", 0.15);
        this.greenMin = Math.max(1, cfg.i("green-min", 2));
        this.greenMax = Math.max(greenMin, cfg.i("green-max", 5));
        this.redMin = Math.max(1, cfg.i("red-min", 2));
        this.redMax = Math.max(redMin, cfg.i("red-max", 4));
        this.reactionMs = Math.max(0, cfg.i("reaction-ms", 450));
        this.bar = BossBar.bossBar(MiniMessage.miniMessage().deserialize("<green><bold>VERDE - CORRA!"), 1f,
                BossBar.Color.GREEN, BossBar.Overlay.PROGRESS);
        Location s0 = ctx.arena().spawn(0);
        this.startDistance = finish == null ? 1 : Math.max(1, distanceToFinish(s0));
    }

    private double distanceToFinish(Location at) {
        if (finish == null) return 0;
        double cx = Math.max(finish.minX(), Math.min(at.getX(), finish.maxX() + 1));
        double cz = Math.max(finish.minZ(), Math.min(at.getZ(), finish.maxZ() + 1));
        return Math.hypot(at.getX() - cx, at.getZ() - cz);
    }

    @Override
    public void prepare(Player p) {
        Items.fresh(p);
        spawn.put(p.getUniqueId(), p.getLocation().clone());
        p.showBossBar(bar);
    }

    @Override
    public void start() {
        List<Location> marks = ctx.arena().markers("boneca");
        if (!marks.isEmpty()) {
            Location at = marks.getFirst().clone();
            at.setPitch(0);
            doll = at.getWorld().spawn(at, BlockDisplay.class, d -> {
                d.setBlock(Material.CARVED_PUMPKIN.createBlockData());
                d.setPersistent(false);
                d.setInterpolationDuration(6);
                d.setTransformation(transform(true));
            });
        }
        ctx.listen(PlayerMoveEvent.class, this::onMove);
        green();
    }

    /** De frente (vermelho) ou de costas (verde) para os jogadores; abóbora 3x centralizada. */
    private static Transformation transform(boolean back) {
        Quaternionf rot = new Quaternionf(new AxisAngle4f(back ? (float) Math.PI : 0f, 0, 1, 0));
        Vector3f scale = new Vector3f(3, 3, 3);
        Vector3f center = new Vector3f(-1.5f, 0, -1.5f);
        // girar em volta do centro: translação = -(rot * metade)
        Vector3f half = new Vector3f(1.5f, 0, 1.5f);
        rot.transform(half);
        center.set(-half.x, 0, -half.z);
        return new Transformation(center, rot, scale, new Quaternionf());
    }

    private void setDoll(boolean back) {
        if (doll == null || !doll.isValid()) return;
        doll.setInterpolationDelay(0);
        doll.setTransformation(transform(back));
    }

    private void green() {
        light = Light.GREEN;
        frozenAt.clear();
        bar.name(MiniMessage.miniMessage().deserialize("<green><bold>VERDE - CORRA!"));
        bar.color(BossBar.Color.GREEN);
        bar.progress(1f);
        setDoll(true);
        for (Player p : ctx.alive()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.6f);
        int seconds = greenMin + ctx.random().nextInt(greenMax - greenMin + 1);
        ctx.later(seconds * 20L, this::yellow);
    }

    private void yellow() {
        light = Light.YELLOW;
        bar.name(MiniMessage.miniMessage().deserialize("<yellow><bold>ATENÇÃO..."));
        bar.color(BossBar.Color.YELLOW);
        bar.progress(0.5f);
        for (Player p : ctx.alive()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 0.8f);
        ctx.later(12 + ctx.random().nextInt(10), this::red);
    }

    private void red() {
        light = Light.RED;
        redSince = System.currentTimeMillis();
        bar.name(MiniMessage.miniMessage().deserialize("<red><bold>VERMELHO - PARE!"));
        bar.color(BossBar.Color.RED);
        bar.progress(0f);
        setDoll(false);
        for (Player p : ctx.alive()) p.playSound(p.getLocation(), Sound.ENTITY_WARDEN_SONIC_CHARGE, 0.4f, 1.8f);
        int seconds = redMin + ctx.random().nextInt(redMax - redMin + 1);
        ctx.later(seconds * 20L, this::green);
    }

    private void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!ctx.isAlive(p.getUniqueId())) return;
        Location to = e.getTo();
        if (finish != null && finish.contains(to)) {
            ctx.record(p, "redlight_time", ctx.elapsedMillis());
            ctx.complete(p);
            return;
        }
        ctx.setProgress(p, Math.max(0, 1 - distanceToFinish(to) / startDistance));
        if (light != Light.RED || System.currentTimeMillis() - redSince < reactionMs) return;
        Location ref = frozenAt.computeIfAbsent(p.getUniqueId(), k -> e.getFrom().clone());
        double dx = to.getX() - ref.getX();
        double dz = to.getZ() - ref.getZ();
        if (dx * dx + dz * dz <= tolerance * tolerance) return;
        caught(p);
    }

    private void caught(Player p) {
        ctx.stat(p, "caught", 1);
        p.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, p.getLocation().add(0, 2, 0), 4, 0.3, 0.2, 0.3, 0);
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 0.8f);
        if (eliminate) {
            ctx.send(p, "caught-out", Map.of());
            ctx.eliminate(p, null);
            return;
        }
        ctx.title(p, "caught.title", "caught.subtitle", Map.of());
        frozenAt.remove(p.getUniqueId());
        p.teleport(spawn.get(p.getUniqueId()));
        frozenAt.put(p.getUniqueId(), p.getLocation().clone());
    }

    @Override
    public void onDamage(Player player, EntityDamageEvent event) {
        event.setCancelled(true);
    }

    @Override
    public boolean onVoid(Player player) {
        player.teleport(spawn.get(player.getUniqueId()));
        return false;
    }

    @Override
    public void cleanup() {
        for (Player p : ctx.players()) p.hideBossBar(bar);
        if (doll != null) doll.remove();
    }
}

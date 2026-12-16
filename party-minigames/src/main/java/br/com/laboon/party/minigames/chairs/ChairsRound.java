package br.com.laboon.party.minigames.chairs;

import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.RoundContext;
import br.com.laboon.party.minigames.common.Cfg;
import br.com.laboon.party.minigames.common.Items;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Rodada da Dança das Cadeiras. Cada cadeira = bloco exibido (BlockDisplay) + área clicável (Interaction) + suporte
 * de armadura invisível onde o jogador senta. Configuração: {@code music-min}/{@code music-max} (segundos de música),
 * {@code sit-seconds} (tempo para sentar), {@code chair-block}, {@code glow-speed} (todos ganham velocidade nas
 * últimas cadeiras).
 */
final class ChairsRound implements MinigameRound {

    private static final float[] MELODY = {1.0f, 1.19f, 1.33f, 1.5f, 1.33f, 1.19f, 1.0f, 0.89f, 1.0f, 1.33f, 1.5f, 1.78f, 1.5f, 1.33f};

    private final RoundContext ctx;
    private final int musicMin;
    private final int musicMax;
    private final int sitSeconds;
    private final BlockData chairBlock;
    private final List<Chair> chairs = new ArrayList<>();
    private final Map<UUID, Chair> seated = new HashMap<>();
    private boolean music;
    private int note;
    private int round;

    private static final class Chair {
        final BlockDisplay display;
        final Interaction hitbox;
        final ArmorStand seat;
        UUID taken;

        Chair(BlockDisplay display, Interaction hitbox, ArmorStand seat) {
            this.display = display;
            this.hitbox = hitbox;
            this.seat = seat;
        }

        void remove() {
            seat.getPassengers().forEach(seat::removePassenger);
            display.remove();
            hitbox.remove();
            seat.remove();
        }
    }

    ChairsRound(RoundContext ctx) {
        this.ctx = ctx;
        Cfg cfg = new Cfg(ctx);
        this.musicMin = Math.max(3, cfg.i("music-min", 6));
        this.musicMax = Math.max(musicMin, cfg.i("music-max", 13));
        this.sitSeconds = Math.max(2, cfg.i("sit-seconds", 6));
        Material m = Material.matchMaterial(cfg.str("chair-block", "OAK_STAIRS"));
        this.chairBlock = (m != null && m.isBlock() ? m : Material.OAK_STAIRS).createBlockData();
    }

    @Override
    public void prepare(Player p) {
        Items.fresh(p);
    }

    @Override
    public void start() {
        ctx.listen(PlayerInteractEntityEvent.class, e -> {
            if (e.getRightClicked() instanceof Interaction hit) {
                for (Chair c : chairs) if (c.hitbox.equals(hit)) {
                    e.setCancelled(true);
                    sit(e.getPlayer(), c);
                    return;
                }
            }
        });
        ctx.listen(EntityDismountEvent.class, e -> {
            if (e.getEntity() instanceof Player p && seated.containsKey(p.getUniqueId()) && !music) e.setCancelled(true);
        });
        ctx.every(4, 4, this::tick);
        ctx.broadcast("start", Map.of());
        startMusic();
    }

    private void startMusic() {
        clearChairs();
        round++;
        music = true;
        note = 0;
        int seconds = musicMin + ctx.random().nextInt(musicMax - musicMin + 1);
        for (Player p : ctx.alive()) {
            ctx.actionBar(p, "music", Map.of());
            if (ctx.alive().size() <= 3) p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 30, 0, false, false, false));
        }
        ctx.later(seconds * 20L, this::stopMusic);
    }

    private void stopMusic() {
        if (!music) return;
        music = false;
        List<Location> spots = new ArrayList<>(ctx.arena().markers("cadeira"));
        Collections.shuffle(spots, ctx.random());
        int count = Math.max(1, Math.min(spots.size(), ctx.alive().size() - 1));
        for (int i = 0; i < count; i++) chairs.add(spawnChair(spots.get(i)));
        for (Player p : ctx.alive()) {
            ctx.title(p, "stop.title", "stop.subtitle", Map.of("chairs", String.valueOf(count)));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
        }
        ctx.later(sitSeconds * 20L, this::judge);
    }

    private Chair spawnChair(Location at) {
        Location base = at.getBlock().getLocation().add(0.5, 0, 0.5);
        base.setYaw(at.getYaw());
        BlockDisplay display = base.getWorld().spawn(base, BlockDisplay.class, d -> {
            d.setBlock(chairBlock);
            d.setPersistent(false);
            d.setGlowing(true);
            d.setTransformation(new Transformation(new Vector3f(-0.5f, 0, -0.5f), new Quaternionf(), new Vector3f(1, 1, 1),
                    new Quaternionf()));
        });
        Interaction hitbox = base.getWorld().spawn(base, Interaction.class, i -> {
            i.setInteractionWidth(1.2f);
            i.setInteractionHeight(1.2f);
            i.setPersistent(false);
        });
        ArmorStand seat = base.getWorld().spawn(base.clone().add(0, -0.2, 0), ArmorStand.class, s -> {
            s.setInvisible(true);
            s.setMarker(true);
            s.setGravity(false);
            s.setInvulnerable(true);
            s.setPersistent(false);
            s.setSmall(true);
        });
        base.getWorld().spawnParticle(Particle.POOF, base.clone().add(0, 0.6, 0), 8, 0.3, 0.3, 0.3, 0.02);
        return new Chair(display, hitbox, seat);
    }

    private void tick() {
        if (music) {
            float pitch = MELODY[note++ % MELODY.length];
            for (Player p : ctx.alive()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HARP, 0.8f, pitch);
            return;
        }
        // encostar numa cadeira livre também senta
        for (Player p : ctx.alive()) {
            if (seated.containsKey(p.getUniqueId())) continue;
            for (Chair c : chairs) {
                Location at = p.getLocation();
                if (c.taken == null && at.getWorld().equals(c.display.getWorld()) && c.display.getLocation().distanceSquared(at) < 0.9) {
                    sit(p, c);
                    break;
                }
            }
        }
    }

    private void sit(Player p, Chair c) {
        if (music || !ctx.isAlive(p.getUniqueId()) || seated.containsKey(p.getUniqueId()) || c.taken != null) return;
        c.taken = p.getUniqueId();
        seated.put(p.getUniqueId(), c);
        c.seat.addPassenger(p);
        c.display.setGlowing(false);
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 1.2f);
        ctx.stat(p, "chairs", 1);
        ctx.addScore(p, 1);
        if (seated.size() >= chairs.size()) judge();
    }

    private void judge() {
        if (music || chairs.isEmpty()) return;
        List<Player> out = new ArrayList<>();
        for (Player p : ctx.alive()) if (!seated.containsKey(p.getUniqueId())) out.add(p);
        clearChairs();
        if (!out.isEmpty() && out.size() == ctx.alive().size()) {
            // ninguém sentou: eliminar todos deixaria o vencedor por ordem da lista; a música volta
            for (Player p : out) ctx.send(p, "nobody-sat", Map.of());
            ctx.later(50, this::startMusic);
            return;
        }
        for (Player p : out) {
            ctx.send(p, "no-chair", Map.of());
            ctx.eliminate(p, null);
        }
        if (ctx.alive().size() > 1) ctx.later(50, this::startMusic);
    }

    private void clearChairs() {
        seated.clear(); // antes de remover: o EntityDismountEvent só segura quem está em "seated"
        List<Chair> old = new ArrayList<>(chairs);
        chairs.clear();
        for (Chair c : old) c.remove();
    }

    @Override
    public void onDamage(Player player, EntityDamageEvent event) {
        event.setCancelled(true);
    }

    @Override
    public boolean onVoid(Player player) {
        player.teleport(ctx.arena().spawn(ctx.random().nextInt(Math.max(1, ctx.arena().spawns().size()))));
        return false;
    }

    @Override
    public void cleanup() {
        clearChairs();
        for (Player p : ctx.players()) {
            p.removePotionEffect(PotionEffectType.SPEED);
            Entity v = p.getVehicle();
            if (v != null) v.removePassenger(p);
        }
    }
}

package br.com.laboon.party.round;

import br.com.laboon.party.api.ArenaView;
import br.com.laboon.party.api.Minigame;
import br.com.laboon.party.api.MinigameInfo;
import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.RoundContext;
import br.com.laboon.party.api.RoundTask;
import br.com.laboon.party.config.Messages;
import br.com.laboon.party.scoring.RoundResult;
import br.com.laboon.party.scoring.ScoreTable;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityEvent;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.event.vehicle.VehicleEvent;
import org.bukkit.event.world.WorldEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Uma rodada em andamento: implementa o {@link RoundContext} que o minigame recebe e guarda o estado da rodada
 * ({@link RoundTracker}). Isolada por construção: tarefas e listeners criados pelo contexto morrem no fim, os
 * listeners só recebem eventos do mundo da rodada, e qualquer chamada depois do fim é ignorada.
 * <p>
 * Ciclo: {@link #prepare()} (itens, jogadores parados) → contagem → {@link #start()} → segundos → fim (por
 * {@link #end()}, tempo esgotado ou falta de jogadores). Exceções do minigame são registradas e encerram a rodada
 * com o que já aconteceu, sem derrubar a partida.
 */
public final class RoundRuntime implements RoundContext {

    /** Golpe recebido há menos que isso dá o abate a quem bateu (queda no vazio, por exemplo). */
    private static final long CREDIT_TICKS = 200;

    private final RoundHost host;
    private final String matchId;
    private final int round;
    private final int totalRounds;
    private final Plugin plugin;
    private final Minigame minigame;
    private final MinigameInfo info;
    private final PartyArenaView arena;
    private final ConfigurationSection settings;
    private final Messages messages;
    private final ScoreTable scoring;
    private final List<Integer> warnings;
    private final Random random;
    private final RoundTracker tracker;
    private final Set<UUID> participants = new LinkedHashSet<>();
    private final List<BukkitTask> tasks = new ArrayList<>();
    private final Listener listener = new Listener() { };
    private final Map<UUID, Map<String, Long>> statsAdd = new HashMap<>();
    private final Map<UUID, Map<String, Long>> statsMax = new HashMap<>();
    private final Map<UUID, Map<String, Long>> records = new HashMap<>();
    private final Map<UUID, UUID> lastDamager = new HashMap<>();
    private final Map<UUID, Long> lastDamageTick = new HashMap<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    private MinigameRound game;
    private BukkitTask countdownTask;
    private boolean started;
    private boolean ended;
    private long startMillis;
    private int secondsLeft;
    private int startedWith;

    public RoundRuntime(RoundHost host, String matchId, int round, int totalRounds, Plugin plugin, Minigame minigame,
                        MinigameInfo info, PartyArenaView arena, ConfigurationSection settings, Messages messages,
                        ScoreTable scoring, List<Integer> warnings, Random random, Collection<Player> players) {
        this.host = host;
        this.matchId = matchId;
        this.round = round;
        this.totalRounds = totalRounds;
        this.plugin = plugin;
        this.minigame = minigame;
        this.info = info;
        this.arena = arena;
        this.settings = settings;
        this.messages = messages;
        this.scoring = scoring;
        this.warnings = List.copyOf(warnings);
        this.random = random;
        this.tracker = new RoundTracker(info.ranking());
        for (Player p : players) {
            participants.add(p.getUniqueId());
            tracker.add(p.getUniqueId(), p.getName());
        }
        this.secondsLeft = info.timeLimitSeconds();
    }

    // ------------------------------------------------------------------ ciclo (chamado pela partida)

    /** Cria a rodada do minigame e prepara cada jogador (já no seu spawn). */
    public void prepare() {
        game = minigame.createRound(this);
        for (Player p : players()) {
            if (!safe("prepare", () -> game.prepare(p))) return;
        }
    }

    /** Contagem antes de começar; jogadores ficam parados se o minigame pedir. */
    public void countdown(int seconds) {
        if (ended || started) return;
        int[] left = {Math.max(1, seconds)};
        host.onCountdown(this, left[0]);
        countdownTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (ended) return;
            left[0]--;
            if (left[0] > 0) {
                host.onCountdown(this, left[0]);
                return;
            }
            start();
        }, 20L, 20L);
    }

    private void start() {
        if (started || ended) return;
        if (countdownTask != null) countdownTask.cancel();
        started = true;
        startMillis = System.currentTimeMillis();
        startedWith = tracker.aliveCount();
        host.onStarted(this);
        if (!safe("start", game::start)) return;
        every(20, 20, this::second);
        checkEnd();
    }

    private void second() {
        if (ended) return;
        secondsLeft--;
        if (warnings.contains(secondsLeft)) host.onTimeWarning(this, secondsLeft);
        if (secondsLeft <= 0) {
            safe("onTimeUp", game::onTimeUp);
            end();
            return;
        }
        safe("second", () -> game.second(secondsLeft));
    }

    /** Roda o código do minigame; se ele falhar, a rodada termina com o que já aconteceu. */
    private boolean safe(String what, Runnable code) {
        try {
            code.run();
            return true;
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().log(Level.SEVERE, "[Party " + matchId + "] minigame " + minigame.id() + " falhou em " + what
                    + " (rodada encerrada)", e);
            end();
            return false;
        }
    }

    // ------------------------------------------------------------------ eventos roteados pela partida

    public boolean started() {
        return started;
    }

    public boolean ended() {
        return ended;
    }

    /** Parado no lugar (contagem antes da rodada). */
    public boolean frozen(UUID player) {
        return !started && !ended && info.freezeOnCountdown() && tracker.isAlive(player);
    }

    public void handleVoid(Player player) {
        if (ended) return;
        UUID id = player.getUniqueId();
        if (!started || !tracker.isAlive(id)) {
            player.teleport(started || !tracker.isAlive(id) ? arena.spectator() : spawnOf(player));
            player.setFallDistance(0);
            return;
        }
        boolean[] eliminate = {true};
        if (!safe("onVoid", () -> eliminate[0] = game.onVoid(player))) return;
        if (eliminate[0]) eliminate(player, recentDamager(id));
    }

    /** Dano num participante. Nunca deixa a morte real acontecer. */
    public void handleDamage(Player victim, Player attacker, EntityDamageEvent event) {
        UUID id = victim.getUniqueId();
        if (ended || !started || !tracker.isAlive(id) || (attacker != null && !tracker.isAlive(attacker.getUniqueId()))) {
            event.setCancelled(true);
            return;
        }
        if (attacker != null && attacker.equals(victim)) attacker = null;
        if (!safe("onDamage", () -> game.onDamage(victim, event))) {
            event.setCancelled(true);
            return;
        }
        if (event.isCancelled()) return;
        if (attacker != null) {
            lastDamager.put(id, attacker.getUniqueId());
            lastDamageTick.put(id, (long) Bukkit.getCurrentTick());
        }
        if (victim.getHealth() - event.getFinalDamage() > 0) return;
        event.setCancelled(true);
        boolean[] eliminate = {true};
        if (!safe("onLethalDamage", () -> eliminate[0] = game.onLethalDamage(victim, event))) return;
        if (eliminate[0]) eliminate(victim, attacker != null ? attacker : recentDamager(id));
    }

    /** O jogador saiu do servidor: sem colocação nesta rodada. */
    public void handleQuit(UUID player) {
        if (ended || !participants.contains(player)) return;
        tracker.leave(player);
        safe("onQuit", () -> game.onQuit(player));
        checkEnd();
    }

    private Player recentDamager(UUID victim) {
        UUID by = lastDamager.get(victim);
        Long tick = lastDamageTick.get(victim);
        if (by == null || tick == null || Bukkit.getCurrentTick() - tick > CREDIT_TICKS) return null;
        Player p = Bukkit.getPlayer(by);
        return p != null && participants.contains(by) ? p : null;
    }

    private org.bukkit.Location spawnOf(Player player) {
        int i = 0;
        for (UUID id : participants) {
            if (id.equals(player.getUniqueId())) return arena.spawn(i);
            i++;
        }
        return arena.spectator();
    }

    private void checkEnd() {
        if (ended || !started) return;
        int alive = tracker.aliveCount();
        if (alive == 0 || (info.ranking() == br.com.laboon.party.api.Ranking.SURVIVAL && startedWith >= 2 && alive <= 1)) end();
    }

    // ------------------------------------------------------------------ RoundContext

    @Override public String matchId() { return matchId; }
    @Override public int round() { return round; }
    @Override public int totalRounds() { return totalRounds; }
    @Override public Plugin plugin() { return plugin; }
    @Override public ArenaView arena() { return arena; }
    @Override public ConfigurationSection settings() { return settings; }
    @Override public Random random() { return random; }
    @Override public int startedWith() { return startedWith == 0 ? tracker.size() : startedWith; }
    @Override public int score(UUID player) { return tracker.score(player); }

    public Minigame minigame() { return minigame; }
    public MinigameInfo info() { return info; }
    public PartyArenaView view() { return arena; }
    public RoundTracker tracker() { return tracker; }
    public Messages messages() { return messages; }
    public World world() { return arena.world(); }
    public Set<UUID> participantIds() { return Set.copyOf(participants); }

    @Override
    public Collection<Player> players() {
        List<Player> out = new ArrayList<>();
        for (UUID id : participants) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.isOnline()) out.add(p);
        }
        return out;
    }

    @Override
    public Collection<Player> alive() {
        List<Player> out = new ArrayList<>();
        for (UUID id : tracker.alive()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.isOnline()) out.add(p);
        }
        return out;
    }

    @Override
    public boolean isAlive(UUID player) {
        return !ended && tracker.isAlive(player);
    }

    @Override
    public void eliminate(Player player, Player by) {
        if (ended || player == null) return;
        if (!tracker.eliminate(player.getUniqueId(), Bukkit.getCurrentTick(), elapsedMillis())) return;
        if (by != null && (by.equals(player) || !participants.contains(by.getUniqueId()))) by = null;
        if (by != null) kills.merge(by.getUniqueId(), 1, Integer::sum);
        host.onEliminated(this, player, by);
        safe("onEliminated", () -> game.onEliminated(player));
        checkEnd();
    }

    @Override
    public void complete(Player player) {
        if (ended || !started || player == null) return;
        long millis = elapsedMillis();
        if (!tracker.complete(player.getUniqueId(), Bukkit.getCurrentTick(), millis)) return;
        host.onCompleted(this, player, millis);
        checkEnd();
    }

    @Override
    public void addScore(Player player, int amount) {
        if (!ended && player != null) tracker.addScore(player.getUniqueId(), amount);
    }

    @Override
    public void setProgress(Player player, double progress) {
        if (!ended && player != null) tracker.setProgress(player.getUniqueId(), progress);
    }

    /** Termina a rodada (uma vez): para tarefas e listeners, limpa o minigame e entrega o resultado. */
    @Override
    public void end() {
        if (ended) return;
        ended = true;
        cancelTasks();
        HandlerList.unregisterAll(listener);
        if (game != null) {
            try {
                game.cleanup();
            } catch (RuntimeException | LinkageError e) {
                plugin.getLogger().log(Level.SEVERE, "[Party " + matchId + "] minigame " + minigame.id() + " falhou na limpeza", e);
            }
        }
        host.onRoundEnded(this, result());
    }

    /** Resultado com colocações (do {@link RoundTracker}) e pontos da tabela. */
    public RoundResult result() {
        Map<UUID, Integer> placements = tracker.placements();
        List<RoundResult.Entry> entries = new ArrayList<>();
        for (RoundTracker.Entry e : tracker.entries()) {
            int placement = placements.getOrDefault(e.id(), 0);
            entries.add(new RoundResult.Entry(e.id(), e.name(), placement, scoring.points(placement), e.score()));
        }
        entries.sort(java.util.Comparator.comparingInt((RoundResult.Entry e) -> e.placement() == 0 ? Integer.MAX_VALUE : e.placement()));
        return new RoundResult(round, minigame.id(), arena.id(), entries);
    }

    @Override
    public long elapsedMillis() {
        return started ? System.currentTimeMillis() - startMillis : 0;
    }

    @Override
    public int secondsLeft() {
        return Math.max(0, secondsLeft);
    }

    @Override
    public RoundTask later(long ticks, Runnable task) {
        if (ended || !plugin.isEnabled()) return CANCELLED;
        BukkitTask t = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!ended) safe("tarefa", task);
        }, Math.max(0, ticks));
        tasks.add(t);
        return wrap(t);
    }

    @Override
    public RoundTask every(long delayTicks, long periodTicks, Runnable task) {
        if (ended || !plugin.isEnabled()) return CANCELLED;
        BukkitTask t = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!ended) safe("tarefa", task);
        }, Math.max(0, delayTicks), Math.max(1, periodTicks));
        tasks.add(t);
        return wrap(t);
    }

    private void cancelTasks() {
        if (countdownTask != null) countdownTask.cancel();
        for (BukkitTask t : tasks) t.cancel();
        tasks.clear();
    }

    @Override
    public <T extends Event> void listen(Class<T> type, Consumer<T> handler) {
        if (ended) return;
        Bukkit.getPluginManager().registerEvent(type, listener, EventPriority.NORMAL, (l, event) -> {
            if (ended || !type.isInstance(event) || !inRoundWorld(event)) return;
            T typed = type.cast(event);
            safe("listener " + type.getSimpleName(), () -> handler.accept(typed));
        }, plugin, false);
    }

    private boolean inRoundWorld(Event event) {
        World w = arena.world();
        World of = switch (event) {
            case PlayerEvent e -> e.getPlayer().getWorld();
            case EntityEvent e -> worldOf(e.getEntity());
            case BlockEvent e -> e.getBlock().getWorld();
            case VehicleEvent e -> e.getVehicle().getWorld();
            case WorldEvent e -> e.getWorld();
            default -> null;
        };
        return of == null || of.equals(w);
    }

    private static World worldOf(Entity entity) {
        return entity == null ? null : entity.getWorld();
    }

    @Override
    public void send(Player player, String key, Map<String, String> placeholders) {
        messages.send(player, key, kv(placeholders));
    }

    @Override
    public void broadcast(String key, Map<String, String> placeholders) {
        messages.broadcast(players(), key, kv(placeholders));
    }

    @Override
    public void actionBar(Player player, String key, Map<String, String> placeholders) {
        messages.actionBar(player, key, kv(placeholders));
    }

    @Override
    public void title(Player player, String titleKey, String subtitleKey, Map<String, String> placeholders) {
        String[] kv = kv(placeholders);
        player.showTitle(net.kyori.adventure.title.Title.title(
                titleKey == null ? net.kyori.adventure.text.Component.empty() : messages.get(titleKey, kv),
                subtitleKey == null ? net.kyori.adventure.text.Component.empty() : messages.get(subtitleKey, kv),
                net.kyori.adventure.title.Title.Times.times(java.time.Duration.ofMillis(150), java.time.Duration.ofMillis(1500),
                        java.time.Duration.ofMillis(300))));
    }

    private static String[] kv(Map<String, String> placeholders) {
        if (placeholders == null || placeholders.isEmpty()) return new String[0];
        String[] out = new String[placeholders.size() * 2];
        int i = 0;
        for (Map.Entry<String, String> e : placeholders.entrySet()) {
            out[i++] = e.getKey();
            out[i++] = e.getValue();
        }
        return out;
    }

    @Override
    public void stat(Player player, String key, long amount) {
        if (player == null || amount == 0 || !validStatKey(key)) return;
        statsAdd.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>()).merge(key, amount, Long::sum);
    }

    @Override
    public void statMax(Player player, String key, long value) {
        if (player == null || !validStatKey(key)) return;
        statsMax.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>()).merge(key, value, Math::max);
    }

    @Override
    public void record(Player player, String key, long millis) {
        if (player == null || millis <= 0 || !validStatKey(key)) return;
        records.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>()).merge(key, millis, Math::min);
    }

    private static boolean validStatKey(String key) {
        return key != null && key.matches("[a-z0-9_]{1,40}");
    }

    public Map<String, Long> statsAdd(UUID player) { return Map.copyOf(statsAdd.getOrDefault(player, Map.of())); }
    public Map<String, Long> statsMax(UUID player) { return Map.copyOf(statsMax.getOrDefault(player, Map.of())); }
    public Map<String, Long> records(UUID player) { return Map.copyOf(records.getOrDefault(player, Map.of())); }
    public int kills(UUID player) { return kills.getOrDefault(player, 0); }

    private static final RoundTask CANCELLED = new RoundTask() {
        @Override public void cancel() { }
        @Override public boolean cancelled() { return true; }
    };

    private static RoundTask wrap(BukkitTask task) {
        return new RoundTask() {
            @Override public void cancel() { task.cancel(); }
            @Override public boolean cancelled() { return task.isCancelled(); }
        };
    }
}

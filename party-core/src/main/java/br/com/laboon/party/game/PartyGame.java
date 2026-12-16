package br.com.laboon.party.game;

import br.com.laboon.game.Game;
import br.com.laboon.game.GameState;
import br.com.laboon.game.match.JoinResult;
import br.com.laboon.game.match.Match;
import br.com.laboon.game.match.MatchResult;
import br.com.laboon.game.player.GamePlayer;
import br.com.laboon.game.player.PlayerState;
import br.com.laboon.party.api.Minigame;
import br.com.laboon.party.api.MinigameInfo;
import br.com.laboon.party.arena.PartyArena;
import br.com.laboon.party.config.Messages;
import br.com.laboon.party.config.PartyConfig;
import br.com.laboon.party.hud.PartyScoreboards;
import br.com.laboon.party.hud.ScoreboardConfig;
import br.com.laboon.party.minigame.MinigameSettings;
import br.com.laboon.party.round.MinigameSelector;
import br.com.laboon.party.round.PartyArenaView;
import br.com.laboon.party.round.RoundHost;
import br.com.laboon.party.round.RoundRuntime;
import br.com.laboon.party.scoring.RoundResult;
import br.com.laboon.party.scoring.Standings;
import br.com.laboon.party.stats.MatchOutcome;
import br.com.laboon.party.util.Coords;
import br.com.laboon.party.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.logging.Level;

/**
 * Uma partida do Party numa sala: a partida do Laboon-Game ({@link Match}: entrada, contagem, reconexão, tempo de
 * encerramento) mais o que é do Party: sorteio das rodadas, mundo de cada rodada, pontuação acumulada, placar,
 * espectadores e resultado. Tudo na thread principal e só desta sala.
 * <pre>
 * WAITING → STARTING → PREPARING (sorteio, mundo da rodada, contagem) → RUNNING (rodada)
 *        → INTERMISSION (resultado da rodada, no hub) → PREPARING ... → ENDING (pódio) → FINISHED
 * </pre>
 * A partida do Laboon fica RUNNING do primeiro sorteio ao fim; cair numa rodada só tira o jogador daquela rodada.
 * Partida de teste (começada à força com menos jogadores que o mínimo) não grava nada.
 */
public final class PartyGame implements RoundHost {

    private final PartyServices services;
    private final String roomId;
    private final int number;
    private final PartyArena hub;
    private final Game game;
    private final Match match;
    private final Function<GamePlayer, JoinResult> joiner;
    private final PartyConfig config;
    private final Map<UUID, PartyParticipant> participants = new LinkedHashMap<>();
    private final Set<UUID> leaving = new HashSet<>();
    private final Standings standings;
    private final PartyScoreboards boards;
    private final Random random = new Random();
    private final List<String> played = new ArrayList<>();
    private PartyPhase phase = PartyPhase.WAITING;
    private int countdown;
    private int round;
    private int failedLoads;
    private RoundRuntime current;
    private String roundWorld;
    private BukkitTask intermissionTask;
    private BukkitTask boardTask;
    private int intermissionLeft;
    private boolean testMatch;
    /** Minigame forçado na próxima rodada (/party proximo); null = sorteio. */
    private String forcedNext;
    private boolean disposed;
    private int startPlayers;
    private long startedAtMillis;
    private int spawnCursor;
    private RoundResult lastResult;
    private List<UUID> winners = List.of();

    public PartyGame(PartyServices services, String roomId, int number, PartyArena hub, Game game,
                     Function<GamePlayer, JoinResult> joiner) {
        this.services = services;
        this.roomId = roomId;
        this.number = number;
        this.hub = hub;
        this.game = game;
        this.match = game.getMatch();
        this.joiner = joiner;
        this.config = services.config().get();
        this.standings = new Standings(config.tiebreakers());
        this.boards = new PartyScoreboards(services.plugin().getLogger());
        this.boardTask = Bukkit.getScheduler().runTaskTimer(services.plugin(), this::refreshBoards, 20L, 20L);
    }

    // ------------------------------------------------------------------ consulta

    public String roomId() { return roomId; }
    public int number() { return number; }
    public PartyArena hub() { return hub; }
    public Game laboon() { return game; }
    public Match match() { return match; }
    public PartyPhase phase() { return phase; }
    public int round() { return round; }
    public int totalRounds() { return config.match().rounds(); }
    public boolean testMatch() { return testMatch; }
    public boolean disposed() { return disposed; }
    public Standings standings() { return standings; }
    public Optional<RoundRuntime> currentRound() { return Optional.ofNullable(current).filter(r -> !r.ended()); }
    public List<String> played() { return List.copyOf(played); }
    public String displayName() { return config.displayName(); }

    public Messages messages() {
        return services.messages().get();
    }

    public World hubWorld() {
        return Bukkit.getWorld(game.getArena().getWorldName());
    }

    public Collection<PartyParticipant> participants() {
        return List.copyOf(participants.values());
    }

    public Optional<PartyParticipant> participant(UUID id) {
        return Optional.ofNullable(participants.get(id));
    }

    public List<Player> online() {
        List<Player> out = new ArrayList<>();
        for (UUID id : participants.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.isOnline()) out.add(p);
        }
        return out;
    }

    /** Ainda na partida (jogando ou desconectado esperando voltar). */
    private static boolean active(PartyParticipant p) {
        PlayerState s = p.laboon().getState();
        return s == PlayerState.PLAYING || s == PlayerState.DISCONNECTED;
    }

    private int activeCount() {
        int n = 0;
        for (PartyParticipant p : participants.values()) if (active(p)) n++;
        return n;
    }

    /** Online e jogando (não desconectado). */
    private List<Player> playing() {
        List<Player> out = new ArrayList<>();
        for (PartyParticipant p : participants.values()) {
            if (p.laboon().getState() != PlayerState.PLAYING) continue;
            Player pl = Bukkit.getPlayer(p.id());
            if (pl != null && pl.isOnline()) out.add(pl);
        }
        return out;
    }

    /** Quem ainda disputa a rodada atual (o espectador segue estes). */
    public List<Player> roundAlivePlayers() {
        return current == null || current.ended() ? List.of() : List.copyOf(current.alive());
    }

    public Location hubSpawn() {
        List<br.com.laboon.game.geometry.Coordinate> spawns = hub.spawns();
        World w = hubWorld();
        if (spawns.isEmpty()) return w.getSpawnLocation();
        return Coords.location(w, spawns.get(Math.floorMod(spawnCursor++, spawns.size())));
    }

    /** Onde o espectador fica: na rodada, o ponto de espectador da arena; fora dela, o hub. */
    public Location spectatorLocation() {
        if (current != null && !current.ended()) return current.view().spectator();
        return hub.spectator().map(c -> Coords.location(hubWorld(), c)).orElseGet(this::hubSpawn);
    }

    public boolean inRoundWorld(Player p) {
        return roundWorld != null && p.getWorld().getName().equals(roundWorld);
    }

    public double hubVoidY() {
        return hub.effectiveVoidY();
    }

    /** Parado no lugar (contagem antes da rodada). */
    public boolean frozen(UUID id) {
        return current != null && current.frozen(id);
    }

    // ------------------------------------------------------------------ entrada e saída

    public JoinOutcome join(Player player) {
        if (disposed || !phase.lobby()) return JoinOutcome.NOT_JOINABLE;
        if (player.isDead()) player.spigot().respawn(); // morto não teleporta: renasce antes de ir ao hub
        UUID id = player.getUniqueId();
        if (participants.containsKey(id) || services.index().inGame(id)) return JoinOutcome.ALREADY_IN_GAME;
        PartyParticipant p = new PartyParticipant(player, PlayerSnapshot.capture(player));
        participants.put(id, p);
        JoinResult result = joiner.apply(p.laboon());
        if (!result.isSuccess()) {
            participants.remove(id);
            return switch (result) {
                case FULL -> JoinOutcome.FULL;
                case ALREADY_JOINED -> JoinOutcome.ALREADY_IN_GAME;
                case CANCELLED -> JoinOutcome.CANCELLED;
                default -> JoinOutcome.NOT_JOINABLE;
            };
        }
        services.index().bind(id, this);
        services.snapshots().save(id, p.snapshot());
        p.joinedAtMillis(System.currentTimeMillis());
        services.stats().load(id);
        toHub(player);
        boards.add(player, services.scoreboard().get().title());
        services.observers().forEach(o -> o.onPlayerJoined(this, id));
        messages().broadcast(online(), "join.joined", "player", player.getName(),
                "players", String.valueOf(match.getPlayers().size()), "max", String.valueOf(match.getSettings().maxPlayers()));
        refreshBoards();
        return JoinOutcome.JOINED;
    }

    /** Corpo limpo no hub, com os itens do hub (espera, intervalos e resultado final). */
    private void toHub(Player player) {
        if (player.isDead()) player.spigot().respawn(); // morto ignora teleporte (e o reset deixaria a vida cheia)
        PartySpectators.leave(player);
        PlayerSnapshot.reset(player);
        player.setGameMode(GameMode.ADVENTURE);
        player.setInvulnerable(true);
        player.teleport(hubSpawn());
        HubItems.give(player, messages());
        participant(player.getUniqueId()).ifPresent(p -> p.spectating(false));
        services.observers().forEach(o -> o.onVisibilityChanged(this, player.getUniqueId()));
    }

    /** Sai da sala. Com a partida começada, fica sem pontos na rodada atual e sem recompensa. */
    public void leave(UUID id, boolean toLobby) {
        PartyParticipant p = participants.get(id);
        if (p == null) return;
        leaving.add(id);
        try {
            if (current != null) current.handleQuit(id);
            if (match.findPlayer(id).isPresent()) match.removePlayer(id);
        } catch (RuntimeException e) {
            services.plugin().getLogger().log(Level.WARNING, "Erro ao tirar " + p.name() + " da sala " + roomId, e);
        }
        finish(p, toLobby);
    }

    /** Desconexão: com reconexão ligada e a partida começada, o jogador fica na partida pelo prazo. */
    public void disconnect(UUID id) {
        PartyParticipant p = participants.get(id);
        if (p == null) return;
        if (phase.started() && !phase.terminal() && phase != PartyPhase.ENDING && config.match().rejoinSeconds() > 0
                && p.laboon().getState() == PlayerState.PLAYING && match.disconnect(id)) {
            if (current != null) current.handleQuit(id);
            boards.remove(id);
            messages().broadcast(online(), "rejoin.disconnected", "player", p.name(),
                    "seconds", String.valueOf(config.match().rejoinSeconds()));
            checkContinue();
            return;
        }
        leave(id, false);
    }

    /** Reconexão dentro do prazo: assiste a rodada em andamento e joga a próxima. */
    public boolean rejoin(Player player) {
        PartyParticipant p = participants.get(player.getUniqueId());
        if (p == null || p.laboon().getState() != PlayerState.DISCONNECTED || !match.reconnect(player.getUniqueId())) return false;
        p.laboon().setHandle(player);
        boards.add(player, services.scoreboard().get().title());
        if (current != null && !current.ended()) spectate(player, p);
        else toHub(player);
        messages().broadcast(online(), "rejoin.back", "player", player.getName());
        refreshBoards();
        return true;
    }

    /** O Laboon-Game tirou o jogador (prazo de reconexão esgotado). */
    void onLaboonLeave(UUID id) {
        if (leaving.contains(id)) return;
        PartyParticipant p = participants.get(id);
        if (p == null) return;
        if (phase.started()) messages().broadcast(online(), "rejoin.timeout", "player", p.name());
        finish(p, false);
    }

    private void finish(PartyParticipant p, boolean toLobby) {
        participants.remove(p.id());
        leaving.remove(p.id());
        boards.remove(p.id());
        services.index().unbind(p.id(), this);
        boolean started = phase.started() && !phase.terminal();
        if (started && !p.recorded()) record(p, 0, false);
        if (phase != PartyPhase.ENDING) standings.remove(p.id());
        Player pl = Bukkit.getPlayer(p.id());
        if (pl != null) PartySpectators.leave(pl);
        if (pl != null && pl.isOnline()) restore(pl, p);
        else services.index().restoreLater(p.id(), p.snapshot());
        services.observers().forEach(o -> o.onPlayerLeft(this, p.id(), toLobby));
        if (phase.lobby() && pl != null) {
            messages().broadcast(online(), "join.left", "player", p.name(),
                    "players", String.valueOf(match.getPlayers().size()), "max", String.valueOf(match.getSettings().maxPlayers()));
        }
        if (started) checkContinue();
        refreshBoards();
    }

    private void restore(Player pl, PartyParticipant p) {
        try {
            pl.setInvulnerable(false);
            p.snapshot().restore(pl);
        } catch (RuntimeException e) {
            services.plugin().getLogger().log(Level.WARNING, "Falha ao restaurar " + p.name(), e);
            PlayerSnapshot.reset(pl);
            pl.teleport(Bukkit.getWorlds().getFirst().getSpawnLocation());
        }
        services.snapshots().delete(p.id());
    }

    // ------------------------------------------------------------------ estados do Laboon-Game

    void onLaboonState(GameState from, GameState to) {
        switch (to) {
            case STARTING -> {
                if (go(PartyPhase.STARTING)) countdown = match.getSettings().lobbyCountdownSeconds();
            }
            case WAITING -> {
                if (from == GameState.STARTING && go(PartyPhase.WAITING)) {
                    messages().broadcast(online(), "countdown.cancelled", "min", String.valueOf(match.getSettings().minPlayers()));
                }
            }
            case RUNNING -> beginParty();
            case ENDING -> onEnding();
            case ENDED -> {
                // o PartyGameManager descarta a sala (dispose) e o RoomManager devolve o mundo do hub
            }
        }
        refreshBoards();
    }

    void onCountdownTick(int seconds) {
        countdown = seconds;
        if (announced(seconds)) {
            for (Player p : online()) {
                messages().send(p, "countdown.tick", "seconds", String.valueOf(seconds));
                if (seconds <= 5) {
                    messages().title(p, "titles.countdown", 0, 25, 5, "seconds", String.valueOf(seconds));
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1f);
                }
            }
        }
        refreshBoards();
    }

    private boolean announced(int seconds) {
        for (String s : messages().list("countdown.announce")) {
            try {
                if (Integer.parseInt(s.trim()) == seconds) return true;
            } catch (NumberFormatException ignored) {
                // valor inválido no messages.yml
            }
        }
        return false;
    }

    /** Troca de fase controlada: transição fora da tabela é recusada (e registrada). */
    private boolean go(PartyPhase next) {
        if (phase == next) return true;
        if (!phase.canGo(next)) {
            services.plugin().getLogger().fine("[Sala " + roomId + "] transição recusada " + phase + " → " + next);
            return false;
        }
        phase = next;
        return true;
    }

    private void beginParty() {
        if (!go(PartyPhase.PREPARING)) return;
        startPlayers = activeCount();
        testMatch = startPlayers < config.match().minPlayers();
        startedAtMillis = System.currentTimeMillis();
        for (PartyParticipant p : participants.values()) standings.add(p.id(), p.name());
        messages().broadcast(online(), "match.started", "rounds", String.valueOf(totalRounds()));
        if (testMatch) messages().broadcast(online(), "test.not-recorded");
        nextRound();
    }

    // ------------------------------------------------------------------ rodadas

    private void nextRound() {
        if (disposed || phase != PartyPhase.PREPARING) return;
        List<Player> players = playing();
        if (players.isEmpty()) {
            finishParty();
            return;
        }
        Optional<Choice> choice = choose(players.size());
        if (choice.isEmpty()) {
            messages().broadcast(online(), "round.none-available");
            services.plugin().getLogger().warning("[Sala " + roomId + "] nenhum minigame com arena publicada para "
                    + players.size() + " jogador(es)");
            finishParty();
            return;
        }
        round++;
        Choice c = choice.get();
        played.add(c.minigame().id());
        String worldId = roomId + "-r" + round;
        MinigameInfo info = c.settings().info();
        for (Player p : online()) {
            messages().title(p, "titles.round-drawn", 5, 50, 10, "minigame", info.name(), "objective", info.objective(),
                    "round", String.valueOf(round), "rounds", String.valueOf(totalRounds()));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.4f);
        }
        messages().broadcast(online(), "round.drawn", "minigame", info.name(), "objective", info.objective(),
                "round", String.valueOf(round), "rounds", String.valueOf(totalRounds()), "arena", c.arena().name());
        int expectedRound = round;
        services.arenas().worlds().orElseThrow().loadAsync(c.arena().mapName(), worldId).whenComplete((world, error) ->
                onMain(() -> {
                    if (error != null || world == null) {
                        services.plugin().getLogger().log(Level.WARNING, "[Sala " + roomId + "] falha ao carregar a arena "
                                + c.arena().id(), error);
                        roundLoadFailed(c);
                        return;
                    }
                    if (disposed || phase != PartyPhase.PREPARING || round != expectedRound) {
                        services.arenas().worlds().ifPresent(w -> w.unload(world.getName()));
                        return;
                    }
                    startRound(c, world);
                }));
    }

    private void roundLoadFailed(Choice c) {
        played.remove(played.size() - 1);
        round--;
        messages().broadcast(online(), "round.load-failed", "minigame", c.settings().info().name());
        if (++failedLoads >= 3 || disposed || phase != PartyPhase.PREPARING) {
            finishParty();
            return;
        }
        nextRound();
    }

    private record Choice(Minigame minigame, MinigameSettings settings, PartyArena arena) {}

    /** Sorteia um minigame ligado, com arena e que aceita esta quantidade de jogadores (teste aceita qualquer). */
    private Optional<Choice> choose(int players) {
        Map<String, Choice> options = new HashMap<>();
        List<MinigameSelector.Candidate> candidates = new ArrayList<>();
        for (Minigame m : services.minigames().enabled()) {
            MinigameSettings s = services.minigames().settings(m);
            if (s.weight() <= 0) continue;
            if (!testMatch && (players < s.info().minPlayers() || players > s.info().maxPlayers())) continue;
            List<PartyArena> arenas = services.arenas().playable(m.id());
            if (arenas.isEmpty()) continue;
            options.put(m.id(), new Choice(m, s, arenas.get(random.nextInt(arenas.size()))));
            candidates.add(new MinigameSelector.Candidate(m.id(), s.weight()));
        }
        if (forcedNext != null) {
            Choice forced = options.get(forcedNext);
            forcedNext = null;
            if (forced != null) return Optional.of(forced);
        }
        return services.selector().pick(candidates, played, random).map(options::get);
    }

    private void startRound(Choice c, World world) {
        roundWorld = world.getName();
        List<Player> players = playing();
        PartyArenaView view = new PartyArenaView(c.arena(), world);
        Messages minigameMessages = new Messages(c.settings().messages(), messages().prefix());
        current = new RoundRuntime(this, match.getId().toString(), round, totalRounds(), services.plugin(), c.minigame(),
                c.settings().info(), view, c.settings().settings(), minigameMessages, config.scoring(),
                config.match().warnings(), random, players);
        int i = 0;
        for (Player p : players) {
            PartySpectators.leave(p);
            PlayerSnapshot.reset(p);
            p.setGameMode(GameMode.ADVENTURE);
            p.teleport(view.spawn(i++));
            participant(p.getUniqueId()).ifPresent(pp -> {
                pp.spectating(false);
                pp.addRound();
            });
            services.observers().forEach(o -> o.onVisibilityChanged(this, p.getUniqueId()));
        }
        // quem está online mas não joga esta rodada (voltou de queda) assiste
        for (Player p : online()) {
            if (!players.contains(p)) participant(p.getUniqueId()).ifPresent(pp -> spectate(p, pp));
        }
        current.prepare();
        if (current.ended()) return;
        current.countdown(config.match().roundCountdown());
        refreshBoards();
    }

    private void spectate(Player p, PartyParticipant pp) {
        pp.spectating(true);
        p.setInvulnerable(true);
        p.teleport(spectatorLocation());
        PartySpectators.enter(p, this);
        services.observers().forEach(o -> o.onVisibilityChanged(this, p.getUniqueId()));
    }

    @Override
    public void onCountdown(RoundRuntime r, int seconds) {
        if (r != current) return;
        for (Player p : r.players()) {
            p.showTitle(net.kyori.adventure.title.Title.title(messages().get("titles.round-countdown.title", "seconds", String.valueOf(seconds)),
                    messages().get("titles.round-countdown.subtitle", "objective", r.info().objective()),
                    net.kyori.adventure.title.Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ofMillis(100))));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1f);
        }
    }

    @Override
    public void onStarted(RoundRuntime r) {
        if (r != current || !go(PartyPhase.RUNNING)) return;
        for (Player p : r.players()) {
            messages().title(p, "titles.round-go", 0, 20, 5, "minigame", r.info().name());
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 2f);
        }
        refreshBoards();
    }

    @Override
    public void onEliminated(RoundRuntime r, Player player, Player by) {
        if (r != current || disposed) return;
        participant(player.getUniqueId()).ifPresent(PartyParticipant::addElimination);
        if (by != null) participant(by.getUniqueId()).ifPresent(p -> p.addKills(1));
        String remaining = String.valueOf(r.tracker().aliveCount());
        if (by == null) messages().broadcast(online(), "round.eliminated", "player", player.getName(), "alive", remaining);
        else messages().broadcast(online(), "round.eliminated-by", "player", player.getName(), "killer", by.getName(), "alive", remaining);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_HURT, 1f, 0.8f);
        participant(player.getUniqueId()).ifPresent(pp -> spectate(player, pp));
        refreshBoards();
    }

    @Override
    public void onCompleted(RoundRuntime r, Player player, long millis) {
        if (r != current || disposed) return;
        int position = (int) r.tracker().entries().stream()
                .filter(e -> e.status() == br.com.laboon.party.round.RoundTracker.Status.COMPLETED).count();
        messages().broadcast(online(), "round.completed", "player", player.getName(), "time", Text.millis(millis),
                "position", String.valueOf(position));
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.4f);
        participant(player.getUniqueId()).ifPresent(pp -> spectate(player, pp));
        refreshBoards();
    }

    @Override
    public void onTimeWarning(RoundRuntime r, int secondsLeft) {
        if (r != current) return;
        for (Player p : online()) {
            messages().actionBar(p, "round.time-left", "seconds", String.valueOf(secondsLeft));
            if (secondsLeft <= 5) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 1.6f);
        }
    }

    @Override
    public void onRoundEnded(RoundRuntime r, RoundResult result) {
        if (r != current) return;
        String world = roundWorld;
        if (disposed) {
            unloadRoundWorld(world);
            return;
        }
        if (standings.apply(result)) {
            lastResult = result;
            collectStats(r, result);
        }
        // todos de volta ao hub antes de descartar o mundo da rodada
        for (Player p : online()) toHub(p);
        Bukkit.getScheduler().runTask(services.plugin(), () -> unloadRoundWorld(world));
        roundWorld = null;
        current = null;
        if (phase.terminal() || phase == PartyPhase.ENDING) return;
        if (!go(PartyPhase.INTERMISSION)) return;
        showRoundResult(result);
        intermissionLeft = config.match().intermission();
        intermissionTask = Bukkit.getScheduler().runTaskTimer(services.plugin(), () -> {
            if (disposed || phase != PartyPhase.INTERMISSION) {
                cancelIntermission();
                return;
            }
            intermissionLeft--;
            if (intermissionLeft > 0) return;
            cancelIntermission();
            if (round >= totalRounds() || !enoughPlayers()) finishParty();
            else if (go(PartyPhase.PREPARING)) nextRound();
        }, 20L, 20L);
        refreshBoards();
    }

    private void cancelIntermission() {
        if (intermissionTask != null) intermissionTask.cancel();
        intermissionTask = null;
    }

    private void unloadRoundWorld(String world) {
        if (world == null) return;
        World w = Bukkit.getWorld(world);
        if (w != null) {
            Location fallback = hubWorld() != null ? hubSpawn() : Bukkit.getWorlds().getFirst().getSpawnLocation();
            for (Player p : List.copyOf(w.getPlayers())) p.teleport(fallback);
        }
        services.arenas().worlds().ifPresent(rw -> {
            try {
                rw.unload(world);
            } catch (RuntimeException e) {
                services.plugin().getLogger().log(Level.WARNING, "Falha ao descarregar " + world, e);
            }
        });
    }

    /** Números da rodada para as estatísticas de cada jogador (gravadas no fim). */
    private void collectStats(RoundRuntime r, RoundResult result) {
        String id = r.minigame().id();
        for (RoundResult.Entry e : result.entries()) {
            PartyParticipant p = participants.get(e.player());
            if (p == null || e.left()) continue;
            p.add(id + "_played", 1);
            if (e.placement() == 1) p.add(id + "_wins", 1);
            p.add(id + "_points", e.points());
            int kills = r.kills(e.player());
            if (kills > 0) p.add(id + "_kills", kills);
            r.statsAdd(e.player()).forEach((k, v) -> p.add(id + "_" + k, v));
            r.statsMax(e.player()).forEach((k, v) -> p.max(id + "_" + k, v));
            r.records(e.player()).forEach((k, v) -> p.record(id + "_" + k, v));
        }
    }

    private void showRoundResult(RoundResult result) {
        String minigame = services.minigames().find(result.minigame()).map(m -> services.minigames().settings(m).info().name())
                .orElse(result.minigame());
        String winnerNames = String.join(", ", result.winners().stream().map(RoundResult.Entry::name).toList());
        List<net.kyori.adventure.text.Component> top = new ArrayList<>();
        for (RoundResult.Entry e : result.entries()) {
            if (e.left() || top.size() >= 5) continue;
            top.add(Text.parse(messages().raw("round.result-line"), "placement", String.valueOf(e.placement()),
                    "player", e.name(), "points", String.valueOf(e.points()),
                    "detail", e.score() > 0 ? " · " + e.score() + " no jogo" : ""));
        }
        for (Player p : online()) {
            RoundResult.Entry mine = result.entries().stream().filter(e -> e.player().equals(p.getUniqueId())).findFirst().orElse(null);
            String placement = mine == null || mine.left() ? "-" : String.valueOf(mine.placement());
            String points = mine == null ? "0" : String.valueOf(mine.points());
            for (String line : messages().list("round.result")) {
                if (line.contains("<top>")) {
                    top.forEach(p::sendMessage);
                    continue;
                }
                p.sendMessage(Text.parse(line, "minigame", minigame, "winner", winnerNames.isEmpty() ? "-" : winnerNames,
                        "placement", placement, "points", points, "total", String.valueOf(standings.points(p.getUniqueId())),
                        "position", String.valueOf(standings.placementOf(p.getUniqueId())),
                        "round", String.valueOf(result.round()), "rounds", String.valueOf(totalRounds())));
            }
            messages().title(p, mine != null && mine.placement() == 1 ? "titles.round-won" : "titles.round-result", 5, 50, 10,
                    "placement", placement, "points", points, "minigame", minigame);
        }
    }

    // ------------------------------------------------------------------ fim da partida

    private boolean enoughPlayers() {
        int active = activeCount();
        return active > 0 && (testMatch || active >= config.match().minToContinue());
    }

    /** Alguém saiu: com jogadores de menos (fora de teste), a partida termina com a pontuação atual. */
    private void checkContinue() {
        if (disposed || !phase.started() || phase.terminal() || phase == PartyPhase.ENDING || enoughPlayers()) return;
        messages().broadcast(online(), "match.not-enough");
        if (current != null && !current.ended()) {
            current.end(); // o resultado da rodada chega em onRoundEnded e a partida termina no intervalo
            return;
        }
        if (phase == PartyPhase.INTERMISSION || phase == PartyPhase.PREPARING) finishParty();
    }

    /** Fim das rodadas: vencedores pela classificação e encerramento da partida do Laboon (pódio em {@link #onEnding}). */
    private void finishParty() {
        if (disposed || phase == PartyPhase.ENDING || phase.terminal()) return;
        cancelIntermission();
        if (current != null && !current.ended()) return;
        List<Standings.Ranked> ranking = standings.ranking();
        if (standings.size() == 0 || played.isEmpty() || lastResult == null) {
            go(PartyPhase.CANCELLED);
            messages().broadcast(online(), "match.cancelled");
            if (match.getState() != GameState.ENDED) match.stop();
            return;
        }
        List<UUID> top = ranking.stream().filter(r -> r.placement() == 1).map(r -> r.row().player())
                .filter(participants::containsKey).toList();
        winners = top;
        go(PartyPhase.ENDING);
        if (match.getState() == GameState.RUNNING) {
            List<GamePlayer> winnerPlayers = top.stream().map(participants::get).map(PartyParticipant::laboon).toList();
            match.end(MatchResult.forPlayers(winnerPlayers, List.of()));
        } else {
            onEnding();
        }
    }

    /** Laboon decide o fim só quando ninguém mais está na partida. */
    Optional<MatchResult> decide() {
        if (!phase.started() || phase == PartyPhase.ENDING || phase.terminal()) return Optional.empty();
        return activeCount() == 0 ? Optional.of(MatchResult.draw(List.of())) : Optional.empty();
    }

    private boolean ended;

    /** Pódio, classificação final, estatísticas e recompensas (uma vez). */
    private void onEnding() {
        if (ended) return;
        ended = true;
        if (phase != PartyPhase.ENDING && !phase.terminal()) go(PartyPhase.ENDING);
        cancelIntermission();
        if (current != null && !current.ended()) current.end();
        List<Standings.Ranked> ranking = standings.ranking().stream().filter(r -> participants.containsKey(r.row().player())).toList();
        String winnerNames = String.join(", ", ranking.stream().filter(r -> r.placement() == 1).map(r -> r.row().name()).toList());
        for (Player p : online()) {
            toHub(p);
            Standings.Ranked mine = ranking.stream().filter(r -> r.row().player().equals(p.getUniqueId())).findFirst().orElse(null);
            int placement = mine == null ? 0 : mine.placement();
            if (placement >= 1 && placement <= 3) {
                hub.markers("podio-" + placement).stream().findFirst().ifPresent(c -> p.teleport(Coords.location(hubWorld(), c)));
            }
            messages().title(p, placement == 1 ? "titles.victory" : "titles.final", 5, 80, 20, "winner", winnerNames.isEmpty() ? "-" : winnerNames,
                    "placement", placement == 0 ? "-" : String.valueOf(placement));
            if (placement == 1) p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }
        for (Player p : online()) {
            for (String line : messages().list("final.header")) p.sendMessage(Text.parse(line, "winner", winnerNames.isEmpty() ? "-" : winnerNames));
            for (Standings.Ranked r : ranking.subList(0, Math.min(8, ranking.size()))) {
                p.sendMessage(Text.parse(messages().raw("final.line"), "placement", String.valueOf(r.placement()), "player", r.row().name(),
                        "points", String.valueOf(r.row().points()), "wins", String.valueOf(r.row().wins())));
            }
        }
        // estatísticas e recompensas
        boolean valid = !testMatch && startPlayers >= config.antiFarm().minPlayers() && played.size() >= config.antiFarm().minRounds();
        for (PartyParticipant p : participants.values()) {
            if (p.recorded()) continue;
            int placement = ranking.stream().filter(r -> r.row().player().equals(p.id())).map(Standings.Ranked::placement).findFirst().orElse(0);
            MatchOutcome outcome = record(p, placement, valid);
            Player pl = Bukkit.getPlayer(p.id());
            if (pl != null && outcome != null) {
                for (String line : messages().list("final.you")) {
                    pl.sendMessage(Text.parse(line, "placement", placement == 0 ? "-" : String.valueOf(placement),
                            "points", String.valueOf(standings.points(p.id())), "coins", String.valueOf(services.stats().coins(outcome)),
                            "xp", String.valueOf(services.stats().experience(outcome))));
                }
            }
        }
        if (testMatch) messages().broadcast(online(), "test.not-recorded");
        firework();
        refreshBoards();
    }

    private void firework() {
        World w = hubWorld();
        if (w == null) return;
        Location at = hub.markers("podio-1").stream().findFirst().map(c -> Coords.location(w, c)).orElse(null);
        if (at == null) return;
        try {
            Firework fw = w.spawn(at.clone().add(0, 1, 0), Firework.class);
            FireworkMeta meta = fw.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE).withColor(Color.AQUA, Color.YELLOW).withFade(Color.WHITE).build());
            meta.setPower(1);
            fw.setFireworkMeta(meta);
        } catch (RuntimeException ignored) {
            // efeito opcional
        }
    }

    /**
     * Grava a partida de um jogador (uma vez). {@code placement} 0 = saiu antes do fim (sem recompensa).
     *
     * @return o resultado gravado, ou null se o jogador não jogou nenhuma rodada
     */
    private MatchOutcome record(PartyParticipant p, int placement, boolean valid) {
        p.recorded(true);
        if (p.roundsPlayed() == 0 && placement == 0) return null;
        boolean stillValid = valid || (placement == 0 && !testMatch && startPlayers >= config.antiFarm().minPlayers());
        MatchOutcome o = new MatchOutcome(p.id(), p.name(), match.getId().toString(), stillValid, valid && placement > 0, placement,
                standings.points(p.id()), p.roundsPlayed(), standings.row(p.id()).map(Standings.Row::wins).orElse(0),
                p.kills(), p.eliminations(), p.statsAdd(), p.statsMax(), p.records());
        try {
            br.com.laboon.party.stats.StatsService.LevelChange change = services.stats().record(o);
            Player pl = Bukkit.getPlayer(p.id());
            if (change != null && pl != null) {
                // a mensagem do resultado vem logo antes; o nível entra depois dela
                Bukkit.getScheduler().runTask(services.plugin(), () -> showLevel(pl, change));
            }
        } catch (RuntimeException e) {
            services.plugin().getLogger().log(Level.WARNING, "Falha ao registrar estatísticas de " + p.name(), e);
        }
        return o;
    }

    private void showLevel(Player pl, br.com.laboon.party.stats.StatsService.LevelChange change) {
        if (!pl.isOnline()) return;
        int level = change.after();
        long into = br.com.laboon.party.stats.PartyLevel.into(change.xpAfter());
        long cost = br.com.laboon.party.stats.PartyLevel.cost(level);
        messages().send(pl, "level.progress", "level", String.valueOf(level), "gained", String.valueOf(change.gained()),
                "into", String.valueOf(into), "cost", String.valueOf(cost),
                "bar", "|".repeat(20), // messages.yml antigo (antes de bar_full/bar_empty)
                "bar_full", "|".repeat(br.com.laboon.party.stats.PartyLevel.filled(change.xpAfter(), 20)),
                "bar_empty", "|".repeat(20 - br.com.laboon.party.stats.PartyLevel.filled(change.xpAfter(), 20)));
        if (change.leveledUp()) {
            messages().title(pl, "titles.level-up", 5, 60, 15, "level", String.valueOf(level));
            pl.playSound(pl.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.1f);
            messages().broadcast(online(), "level.up-broadcast", "player", pl.getName(), "level", String.valueOf(level));
        }
    }

    /**
     * Fim da sala: devolve todos (restaurados) e descarta o mundo da rodada, se houver. Depois o RoomManager descarta
     * a cópia do hub.
     */
    public void dispose() {
        if (disposed) return;
        disposed = true;
        cancelIntermission();
        if (boardTask != null) boardTask.cancel();
        boardTask = null;
        String world = roundWorld;
        if (current != null && !current.ended()) {
            try {
                current.end();
            } catch (RuntimeException e) {
                services.plugin().getLogger().log(Level.WARNING, "Falha ao encerrar a rodada da sala " + roomId, e);
            }
        }
        current = null;
        if (!phase.terminal()) phase = phase == PartyPhase.ENDING ? PartyPhase.FINISHED : PartyPhase.CANCELLED;
        List<UUID> players = new ArrayList<>(participants.keySet());
        for (PartyParticipant p : List.copyOf(participants.values())) {
            participants.remove(p.id());
            boards.remove(p.id());
            services.index().unbind(p.id(), this);
            Player pl = Bukkit.getPlayer(p.id());
            if (pl != null) PartySpectators.leave(pl);
            if (pl != null && pl.isOnline()) restore(pl, p);
            else services.index().restoreLater(p.id(), p.snapshot());
        }
        boards.clear();
        unloadRoundWorld(world);
        roundWorld = null;
        services.observers().forEach(o -> o.onRoomFinished(this, players));
    }

    /** Para a partida (admin/desligamento). */
    public void stop() {
        if (match.getState() != GameState.ENDED) match.stop();
    }

    /** Começa já (admin ou teste). */
    public boolean forceStart() {
        if (!phase.lobby() || match.getPlayers().isEmpty()) return false;
        match.start();
        return true;
    }

    /** Termina a rodada atual agora (admin). */
    /** Força o minigame da próxima rodada (admin). */
    public void forceNext(String minigameId) { this.forcedNext = minigameId; }

    public String forcedNext() { return forcedNext; }

    public boolean skipRound() {
        if (current == null || current.ended()) return false;
        current.end();
        return true;
    }

    // ------------------------------------------------------------------ placar

    public void refreshBoards() {
        if (disposed) return;
        ScoreboardConfig sc = services.scoreboard().get();
        ScoreboardConfig.Stage stage = switch (phase) {
            case WAITING -> ScoreboardConfig.Stage.WAITING;
            case STARTING -> ScoreboardConfig.Stage.STARTING;
            case PREPARING, RUNNING -> ScoreboardConfig.Stage.ROUND;
            default -> ScoreboardConfig.Stage.RESULTS;
        };
        RoundRuntime r = current != null && !current.ended() ? current : null;
        String minigame = r != null ? r.info().name() : lastResult == null ? "-"
                : services.minigames().find(lastResult.minigame()).map(m -> services.minigames().settings(m).info().name()).orElse("-");
        String leader = standings.ranking().stream().findFirst().map(x -> x.row().name()).orElse("-");
        String next = round >= totalRounds() ? messages().raw("scoreboard.final") : String.valueOf(round + 1);
        boards.render(sc.lines().get(stage), p -> new String[]{
                "players", String.valueOf(match.getPlayers().size()),
                "max", String.valueOf(match.getSettings().maxPlayers()),
                "min", String.valueOf(match.getSettings().minPlayers()),
                "countdown", String.valueOf(countdown),
                "room", String.valueOf(number),
                "round", String.valueOf(Math.max(round, 1)),
                "rounds", String.valueOf(totalRounds()),
                "minigame", minigame,
                "time", r == null ? "-" : Text.clock(r.secondsLeft()),
                "alive", r == null ? "-" : String.valueOf(r.tracker().aliveCount()),
                "points", String.valueOf(standings.points(p.getUniqueId())),
                "position", phase.started() ? String.valueOf(standings.placementOf(p.getUniqueId())) : "-",
                "leader", leader,
                "next", next,
                "intermission", String.valueOf(Math.max(0, intermissionLeft)),
                "level", String.valueOf(services.stats().level(p.getUniqueId())),
                "date", java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yy"))});
    }

    private void onMain(Runnable task) {
        if (Bukkit.isPrimaryThread()) {
            task.run();
            return;
        }
        if (!services.plugin().isEnabled()) return;
        Bukkit.getScheduler().runTask(services.plugin(), task);
    }

    public List<UUID> winners() {
        return List.copyOf(winners);
    }
}

package br.com.laboon.party.room;

import br.com.laboon.bukkit.game.RoomWorlds;
import br.com.laboon.core.server.room.RoomServices;
import br.com.laboon.game.Game;
import br.com.laboon.game.room.RoomCapacity;
import br.com.laboon.game.room.RoomManager;
import br.com.laboon.game.room.RoomPublisher;
import br.com.laboon.game.room.RoomSettings;
import br.com.laboon.game.room.redis.RedisRoomPublisher;
import br.com.laboon.game.room.redis.RedisRoomRequestHandler;
import br.com.laboon.party.arena.ArenaService;
import br.com.laboon.party.config.PartyConfig;
import br.com.laboon.party.game.GameObserver;
import br.com.laboon.party.game.JoinOutcome;
import br.com.laboon.party.game.PartyGame;
import br.com.laboon.party.game.PartyGameManager;
import br.com.laboon.party.game.PartyServices;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Salas sob demanda do Party sobre o {@link RoomManager} do Laboon-Game (o mesmo mecanismo do CTF e do Hide and Seek):
 * o servidor sobe sem salas; uma sala abre quando o proxy pede (Redis) ou quando alguém entra; cada sala roda numa
 * cópia de um hub e fecha no fim (cópia descartada) ou quando fica vazia.
 */
public final class PartyRooms implements GameObserver, AutoCloseable {

    private final Plugin plugin;
    private final PartyServices services;
    private final PartyGameManager games;
    private final ArenaService arenas;
    private final RoomWorlds worlds;
    private final RoomServices network;
    private final LobbyService lobby;
    private final PartyArenaProvider provider;
    private final RoomManager rooms;
    private final RoomPublisher publisher;
    private CompletableFuture<Optional<PartyGame>> opening;
    private BukkitTask ticker;

    public PartyRooms(Plugin plugin, PartyServices services, PartyGameManager games, ArenaService arenas, RoomWorlds worlds,
                      RoomServices network, LobbyService lobby, PartyConfig.Rooms config, LongSupplier clock) {
        this.plugin = plugin;
        this.services = services;
        this.games = games;
        this.arenas = arenas;
        this.worlds = worlds;
        this.network = network;
        this.lobby = lobby;
        this.provider = new PartyArenaProvider(arenas, worlds);
        games.registerMode();
        RoomCapacity.Settings capacity = new RoomCapacity.Settings(config.maxRooms(), config.maxMemoryUsage(),
                config.reservedMemoryMb(), config.memoryPerRoomMb(), 0.3);
        this.publisher = network != null ? new RedisRoomPublisher(network.rooms(), network.serverType()) : RoomPublisher.NONE;
        String server = !config.serverName().isEmpty() ? config.serverName()
                : network != null ? network.serverName() : plugin.getServer().getName().toLowerCase(Locale.ROOT) + "-party";
        this.rooms = new RoomManager(server, games.laboon(), provider, new RoomCapacity(capacity), publisher, clock);
        rooms.registerMode(PartyGameManager.MODE, new RoomSettings(config.warmRooms(), config.maxRooms(), config.idleTimeoutSeconds()));
    }

    public void start() {
        int removed = worlds.cleanup();
        if (removed > 0) plugin.getLogger().info("[Salas] " + removed + " cópia(s) de mapa antigas apagadas.");
        worlds.publishMissing(arenas::settingsForMap);
        if (publisher instanceof RedisRoomPublisher redis) {
            try {
                new RedisRoomRequestHandler(rooms, redis, network.requests(), task -> Bukkit.getScheduler().runTask(plugin, task)).start();
                plugin.getLogger().info("[Salas] atendendo pedidos do proxy como " + rooms.getServer() + ".");
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "[Salas] pedidos do proxy indisponíveis; salas só locais", e);
            }
        } else {
            plugin.getLogger().info("[Salas] sem rede (rooms.standalone): salas abertas por quem entra neste servidor.");
        }
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public RoomManager rooms() { return rooms; }
    public PartyArenaProvider provider() { return provider; }
    public Optional<RoomServices> network() { return Optional.ofNullable(network); }

    public void tick() {
        for (Game g : rooms.rooms()) attach(g);
        rooms.tick();
    }

    /** {@link PartyGame} da sala (criado na primeira vez). */
    public Optional<PartyGame> attach(Game game) {
        Optional<String> roomId = rooms.roomIdOf(game);
        Optional<PartyArenaProvider.Bound> bound = provider.boundOf(game.getArena());
        if (roomId.isEmpty() || bound.isEmpty()) return Optional.empty();
        String id = roomId.get();
        return Optional.of(games.attach(game, id, bound.get().hub(), gp -> rooms.join(id, gp)));
    }

    /**
     * Põe o jogador numa sala: a reservada pelo proxy; senão a sala aguardando mais adiantada; senão abre uma
     * (o hub carrega fora da thread principal; o resultado chega depois, na thread principal).
     */
    public CompletableFuture<JoinOutcome> join(Player player, String assignedRoom) {
        if (services.index().inGame(player.getUniqueId())) return CompletableFuture.completedFuture(JoinOutcome.ALREADY_IN_GAME);
        if (assignedRoom != null) {
            Optional<PartyGame> assigned = rooms.findRoom(assignedRoom).flatMap(this::attach);
            if (assigned.isPresent()) {
                JoinOutcome r = assigned.get().join(player);
                if (r.success()) return CompletableFuture.completedFuture(r);
            }
        }
        for (Game g : rooms.findJoinable(PartyGameManager.MODE, 1)) {
            Optional<PartyGame> pg = attach(g);
            if (pg.isPresent() && pg.get().phase().lobby()) {
                JoinOutcome r = pg.get().join(player);
                if (r.success()) return CompletableFuture.completedFuture(r);
            }
        }
        return openAndJoin(player, open());
    }

    /** Sala nova num hub específico (admin/testes). */
    public CompletableFuture<JoinOutcome> joinHub(Player player, String hub) {
        if (services.index().inGame(player.getUniqueId())) return CompletableFuture.completedFuture(JoinOutcome.ALREADY_IN_GAME);
        provider.forceNext(hub);
        return openAndJoin(player, openNew());
    }

    private CompletableFuture<JoinOutcome> openAndJoin(Player player, CompletableFuture<Optional<PartyGame>> future) {
        UUID id = player.getUniqueId();
        return future.thenCompose(game -> onMain(() -> {
            Player online = Bukkit.getPlayer(id);
            if (online == null) return JoinOutcome.CANCELLED;
            if (services.index().inGame(id)) return JoinOutcome.ALREADY_IN_GAME;
            return game.map(g -> g.join(online)).orElse(JoinOutcome.NO_ROOM);
        }));
    }

    /** Sala nova; quem pede junto espera a mesma abertura. */
    public synchronized CompletableFuture<Optional<PartyGame>> open() {
        if (opening != null && !opening.isDone()) return opening;
        CompletableFuture<Optional<PartyGame>> started = openNew();
        opening = started.isDone() ? null : started;
        return started;
    }

    private CompletableFuture<Optional<PartyGame>> openNew() {
        return rooms.openRoomAsync(PartyGameManager.MODE)
                .exceptionally(error -> {
                    plugin.getLogger().log(Level.WARNING, "[Salas] falha ao abrir sala", error);
                    return Optional.empty();
                })
                .thenCompose(game -> onMain(() -> game.flatMap(this::attach)));
    }

    private <T> CompletableFuture<T> onMain(Supplier<T> task) {
        if (Bukkit.isPrimaryThread()) {
            try {
                return CompletableFuture.completedFuture(task.get());
            } catch (RuntimeException e) {
                return CompletableFuture.failedFuture(e);
            }
        }
        CompletableFuture<T> future = new CompletableFuture<>();
        if (!plugin.isEnabled()) {
            future.completeExceptionally(new IllegalStateException("Party desligado"));
            return future;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            try {
                future.complete(task.get());
            } catch (RuntimeException e) {
                future.completeExceptionally(e);
            }
        });
        return future;
    }

    // ------------------------------------------------------------------ observador

    @Override
    public void onPlayerLeft(PartyGame game, UUID player, boolean toLobby) {
        if (!toLobby || network == null) return;
        Player p = Bukkit.getPlayer(player);
        if (p != null) lobby.sendToLobby(p);
    }

    @Override
    public void onRoomFinished(PartyGame game, List<UUID> players) {
        if (!plugin.isEnabled()) return;
        for (UUID id : players) {   // entre uma sala e outra ninguém toma dano (sufocar no spawn do servidor, void...)
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.setInvulnerable(true);
        }
        if (network != null) {
            for (UUID id : players) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) lobby.sendToLobby(p);
            }
        }
        // Quem não saiu do servidor (sem lobby disponível, ou fora da rede) não fica solto no mundo do servidor:
        // entra numa sala nova do Party, como o "jogar novamente".
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (UUID id : players) {
                Player p = Bukkit.getPlayer(id);
                if (p != null && games.gameOf(id).isEmpty()) join(p, null);
            }
        }, network != null ? 100L : 20L);
    }

    @Override
    public void close() {
        if (ticker != null) ticker.cancel();
        ticker = null;
        rooms.close();
    }
}

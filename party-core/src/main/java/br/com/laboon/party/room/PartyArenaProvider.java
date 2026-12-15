package br.com.laboon.party.room;

import br.com.laboon.bukkit.game.RoomWorlds;
import br.com.laboon.game.arena.Arena;
import br.com.laboon.game.room.ArenaProvider;
import br.com.laboon.game.arena.SimpleArena;
import br.com.laboon.game.arena.SpawnPoint;
import br.com.laboon.game.geometry.Coordinate;
import br.com.laboon.party.arena.ArenaService;
import br.com.laboon.party.arena.PartyArena;
import org.bukkit.World;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * {@link ArenaProvider} das salas do Party: a "arena" da sala no Laboon-Game é o hub (mapa de espera, intervalos e
 * pódio). Cada sala carrega uma cópia de um hub publicado pelo {@link RoomWorlds}; os mundos das rodadas são
 * carregados à parte pela própria partida. No fim da sala a cópia é descartada.
 */
public final class PartyArenaProvider implements ArenaProvider {

    /** Hub de uma sala aberta. */
    public record Bound(PartyArena hub, String roomId) {}

    private final ArenaService arenas;
    private final RoomWorlds worlds;
    private final Map<String, Bound> byWorld = new ConcurrentHashMap<>();
    private final Deque<String> forced = new ArrayDeque<>();

    public PartyArenaProvider(ArenaService arenas, RoomWorlds worlds) {
        this.arenas = arenas;
        this.worlds = worlds;
    }

    public Optional<Bound> boundOf(Arena arena) {
        return arena == null ? Optional.empty() : Optional.ofNullable(byWorld.get(arena.getWorldName()));
    }

    public synchronized void forceNext(String hub) {
        forced.add(hub);
    }

    /** Hubs que podem virar sala agora. */
    public List<PartyArena> candidates() {
        return arenas.playable(PartyArena.HUB);
    }

    private synchronized Optional<PartyArena> pick() {
        String wanted = forced.poll();
        List<PartyArena> options = candidates();
        if (wanted != null) return options.stream().filter(a -> a.id().equalsIgnoreCase(wanted)).findFirst();
        if (options.isEmpty()) return Optional.empty();
        Map<String, Long> open = new HashMap<>();
        for (Bound b : byWorld.values()) open.merge(b.hub().id(), 1L, Long::sum);
        long fewest = options.stream().mapToLong(a -> open.getOrDefault(a.id(), 0L)).min().orElse(0);
        List<PartyArena> best = options.stream().filter(a -> open.getOrDefault(a.id(), 0L) == fewest)
                .sorted(Comparator.comparing(PartyArena::id)).toList();
        return Optional.of(best.get(ThreadLocalRandom.current().nextInt(best.size())));
    }

    @Override
    public Optional<Arena> acquire(String modeId, String roomId) {
        Optional<PartyArena> hub = pick();
        if (hub.isEmpty()) return Optional.empty();
        World world = worlds.load(hub.get().mapName(), roomId);
        return Optional.of(bind(hub.get(), world, roomId));
    }

    @Override
    public CompletableFuture<Optional<Arena>> acquireAsync(String modeId, String roomId) {
        Optional<PartyArena> hub = pick();
        if (hub.isEmpty()) return CompletableFuture.completedFuture(Optional.empty());
        return worlds.loadAsync(hub.get().mapName(), roomId).thenApply(world -> Optional.of(bind(hub.get(), world, roomId)));
    }

    private Arena bind(PartyArena template, World world, String roomId) {
        PartyArena hub = template.copy();
        byWorld.put(world.getName(), new Bound(hub, roomId));
        UUID id = UUID.nameUUIDFromBytes(("party-room:" + roomId).getBytes(StandardCharsets.UTF_8));
        SimpleArena.Builder b = SimpleArena.builder(hub.name(), world.getName()).id(id);
        List<Coordinate> spawns = hub.spawns();
        for (int i = 0; i < spawns.size(); i++) b.spawn(point("spawn-" + i, spawns.get(i)));
        if (!spawns.isEmpty()) b.lobby(point("lobby", spawns.getFirst()));
        hub.spectator().or(() -> spawns.stream().findFirst()).ifPresent(c -> b.spectator(point("spectator", c)));
        return b.build();
    }

    private static SpawnPoint point(String name, Coordinate c) {
        return new SpawnPoint(name, c.x(), c.y(), c.z(), c.yaw(), c.pitch());
    }

    @Override
    public void release(String modeId, Arena arena) {
        byWorld.remove(arena.getWorldName());
        worlds.unload(arena.getWorldName());
    }

    public RoomWorlds worlds() {
        return worlds;
    }

    public Map<String, Bound> open() {
        return Map.copyOf(byWorld);
    }

    static String key(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}

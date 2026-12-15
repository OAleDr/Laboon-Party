package br.com.laboon.party.arena;

import br.com.laboon.game.geometry.Coordinate;
import br.com.laboon.party.api.ArenaSpec;
import br.com.laboon.party.api.Box;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Arena de um minigame (ou o hub de espera, minigame {@value #HUB}), editada no jogo ({@code /party arena}) e gravada
 * em {@code arenas.yml}. O mundo é guardado como mapa de sala do Laboon com o nome {@link #mapName()} (prefixo
 * {@code party_}, para não colidir com mapas de outros jogos no banco Slime). Cada rodada carrega uma cópia nova.
 */
public final class PartyArena implements ArenaSpec {

    /** Minigame do hub: a sala espera, vê os resultados e o pódio aqui. */
    public static final String HUB = "hub";
    public static final String MAP_PREFIX = "party_";

    private final UUID uuid;
    private final String id;
    private String name;
    private String minigame;
    private String world;
    private boolean published;
    private long lastModified;
    private final List<Coordinate> spawns = new ArrayList<>();
    private Coordinate spectator;
    private final Map<String, List<Coordinate>> markers = new LinkedHashMap<>();
    private final Map<String, List<Box>> regions = new LinkedHashMap<>();
    private Box bounds;
    private Double voidY;
    private final Map<String, String> settings = new LinkedHashMap<>();

    public PartyArena(UUID uuid, String id, String minigame) {
        if (!isValidId(id)) throw new IllegalArgumentException("id inválido: " + id);
        this.uuid = uuid;
        this.id = id.toLowerCase(Locale.ROOT);
        this.name = id;
        this.minigame = minigame.toLowerCase(Locale.ROOT);
    }

    public static boolean isValidId(String id) {
        return id != null && id.matches("[A-Za-z0-9_-]{2,32}");
    }

    public static boolean isValidKey(String key) {
        return key != null && key.matches("[a-z0-9_-]{1,32}");
    }

    public PartyArena copy() {
        PartyArena c = new PartyArena(uuid, id, minigame);
        c.name = name;
        c.world = world;
        c.published = published;
        c.lastModified = lastModified;
        c.spawns.addAll(spawns);
        c.spectator = spectator;
        markers.forEach((k, v) -> c.markers.put(k, new ArrayList<>(v)));
        regions.forEach((k, v) -> c.regions.put(k, new ArrayList<>(v)));
        c.bounds = bounds;
        c.voidY = voidY;
        c.settings.putAll(settings);
        return c;
    }

    // ------------------------------------------------------------------ ArenaSpec

    @Override public String id() { return id; }
    @Override public String name() { return name; }
    @Override public String minigame() { return minigame; }
    @Override public int spawnCount() { return spawns.size(); }
    @Override public int markerCount(String name) { return markers.getOrDefault(name, List.of()).size(); }
    @Override public int regionCount(String name) { return regions.getOrDefault(name, List.of()).size(); }
    @Override public boolean hasBounds() { return bounds != null; }
    @Override public Optional<String> setting(String key) { return Optional.ofNullable(settings.get(key)); }

    // ------------------------------------------------------------------ dados

    public UUID uuid() { return uuid; }
    public boolean hub() { return HUB.equals(minigame); }
    public String mapName() { return MAP_PREFIX + id; }
    public Optional<String> world() { return Optional.ofNullable(world); }
    public boolean published() { return published; }
    public long lastModified() { return lastModified; }
    public List<Coordinate> spawns() { return List.copyOf(spawns); }
    public Optional<Coordinate> spectator() { return Optional.ofNullable(spectator); }
    public Optional<Box> bounds() { return Optional.ofNullable(bounds); }
    public Optional<Double> voidY() { return Optional.ofNullable(voidY); }
    public Map<String, String> settings() { return Map.copyOf(settings); }

    public List<Coordinate> markers(String name) {
        return List.copyOf(markers.getOrDefault(name, List.of()));
    }

    public Map<String, List<Coordinate>> allMarkers() {
        Map<String, List<Coordinate>> out = new LinkedHashMap<>();
        markers.forEach((k, v) -> out.put(k, List.copyOf(v)));
        return out;
    }

    public List<Box> regions(String name) {
        return List.copyOf(regions.getOrDefault(name, List.of()));
    }

    public Map<String, List<Box>> allRegions() {
        Map<String, List<Box>> out = new LinkedHashMap<>();
        regions.forEach((k, v) -> out.put(k, List.copyOf(v)));
        return out;
    }

    /** Altura de queda: a configurada; senão 1 bloco abaixo dos limites; senão 12 abaixo do spawn mais baixo. */
    public double effectiveVoidY() {
        if (voidY != null) return voidY;
        if (bounds != null) return bounds.minY() - 1;
        double min = spawns.stream().mapToDouble(Coordinate::y).min().orElse(0);
        return min - 12;
    }

    // ------------------------------------------------------------------ edição

    private PartyArena touch() {
        lastModified = System.currentTimeMillis();
        return this;
    }

    public PartyArena name(String name) { this.name = name == null || name.isBlank() ? id : name; return touch(); }
    public PartyArena minigame(String minigame) { this.minigame = minigame.toLowerCase(Locale.ROOT); return touch(); }
    public PartyArena world(String world) { this.world = world; return touch(); }
    public PartyArena published(boolean published) { this.published = published; return touch(); }
    public PartyArena spectator(Coordinate c) { this.spectator = c; return touch(); }
    public PartyArena bounds(Box box) { this.bounds = box; return touch(); }
    public PartyArena voidY(Double y) { this.voidY = y; return touch(); }
    public PartyArena addSpawn(Coordinate c) { spawns.add(c); return touch(); }
    public PartyArena clearSpawns() { spawns.clear(); return touch(); }

    public PartyArena addMarker(String name, Coordinate c) {
        markers.computeIfAbsent(name, k -> new ArrayList<>()).add(c);
        return touch();
    }

    public PartyArena clearMarkers(String name) {
        markers.remove(name);
        return touch();
    }

    public PartyArena addRegion(String name, Box box) {
        regions.computeIfAbsent(name, k -> new ArrayList<>()).add(box);
        return touch();
    }

    public PartyArena clearRegions(String name) {
        regions.remove(name);
        return touch();
    }

    public PartyArena setting(String key, String value) {
        if (value == null || value.isBlank()) settings.remove(key);
        else settings.put(key, value);
        return touch();
    }

    /** Usado só ao ler do arquivo (não muda a data). */
    void lastModified(long millis) {
        this.lastModified = millis;
    }
}

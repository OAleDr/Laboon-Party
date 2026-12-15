package br.com.laboon.party.arena;

import br.com.laboon.game.geometry.Coordinate;
import br.com.laboon.party.api.Box;
import br.com.laboon.party.util.Coords;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * {@code arenas.yml}, com as garantias dos mapas dos outros minigames: formato versionado, gravação atômica
 * (temporário + move), backup antes de remover e recuperação do último backup válido se o arquivo corromper.
 * <pre>
 * format-version: 1
 * arenas:
 *   sumo_classico:
 *     id: 6f1c...
 *     name: Sumo Clássico
 *     minigame: sumo
 *     world: party_sumo_classico
 *     published: true
 *     spawns: [{x: 0.5, y: 65, z: 4.5, yaw: 180}]
 *     spectator: {x: 0.5, y: 75, z: 0.5}
 *     markers: {checkpoint: [{...}]}
 *     regions: {chegada: [{x1: 0, y1: 60, z1: 0, x2: 5, y2: 64, z2: 5}]}
 *     bounds: {x1: -20, y1: 50, z1: -20, x2: 20, y2: 90, z2: 20}
 *     void-y: 58
 *     settings: {raio: "6"}
 * </pre>
 */
public final class ArenaRepository {

    public static final int FORMAT_VERSION = 1;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

    public record LoadResult(List<PartyArena> arenas, List<String> errors, boolean recoveredFromBackup) {}

    private final Path file;
    private final Path backups;
    private final int maxBackups;

    public ArenaRepository(Path file, Path backups, int maxBackups) {
        this.file = file;
        this.backups = backups;
        this.maxBackups = Math.max(1, maxBackups);
    }

    public Path file() {
        return file;
    }

    public synchronized LoadResult load() {
        List<String> errors = new ArrayList<>();
        if (!Files.exists(file)) return new LoadResult(List.of(), errors, false);
        YamlConfiguration yaml = new YamlConfiguration();
        boolean recovered = false;
        try {
            yaml.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | InvalidConfigurationException e) {
            errors.add("arenas.yml corrompido: " + e.getMessage());
            try {
                Files.copy(file, file.resolveSibling(file.getFileName() + ".corrupt-" + LocalDateTime.now().format(STAMP)),
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
                // melhor esforço
            }
            Optional<YamlConfiguration> backup = latestValidBackup();
            if (backup.isEmpty()) return new LoadResult(List.of(), errors, false);
            yaml = backup.get();
            recovered = true;
            errors.add("Arenas recuperadas do último backup válido");
        }
        int version = yaml.getInt("format-version", FORMAT_VERSION);
        if (version > FORMAT_VERSION) {
            errors.add("arenas.yml usa o formato " + version + ", mais novo que o suportado (" + FORMAT_VERSION + ")");
        }
        List<PartyArena> arenas = new ArrayList<>();
        ConfigurationSection root = yaml.getConfigurationSection("arenas");
        if (root != null) {
            for (String key : root.getKeys(false)) {
                try {
                    arenas.add(read(key, root.getConfigurationSection(key)));
                } catch (RuntimeException e) {
                    errors.add("Arena '" + key + "' ignorada: " + e.getMessage());
                }
            }
        }
        return new LoadResult(arenas, errors, recovered);
    }

    public synchronized void save(Collection<PartyArena> arenas) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().setHeader(List.of("Arenas do Laboon Party. Prefira o editor no jogo (/party arena).",
                "format-version identifica o formato para migrações automáticas."));
        yaml.set("format-version", FORMAT_VERSION);
        for (PartyArena a : arenas.stream().sorted(Comparator.comparing(PartyArena::id)).toList()) write(yaml, "arenas." + a.id(), a);
        String data = yaml.saveToString();
        try {
            new YamlConfiguration().loadFromString(data);
        } catch (InvalidConfigurationException e) {
            throw new IOException("Falha ao validar o YAML gerado", e);
        }
        Files.createDirectories(file.toAbsolutePath().getParent());
        backup("save"); // a versão anterior fica guardada (recuperação se o arquivo corromper)
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, data, StandardCharsets.UTF_8);
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public synchronized Optional<Path> backup(String reason) {
        if (!Files.exists(file)) return Optional.empty();
        try {
            Files.createDirectories(backups);
            Path target = backups.resolve("arenas-" + LocalDateTime.now().format(STAMP) + "-"
                    + (reason == null ? "manual" : reason.replaceAll("[^A-Za-z0-9_-]", "_")) + ".yml");
            Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
            List<Path> all = backups();
            for (int i = maxBackups; i < all.size(); i++) Files.deleteIfExists(all.get(i));
            return Optional.of(target);
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    public List<Path> backups() {
        if (!Files.isDirectory(backups)) return List.of();
        try (Stream<Path> s = Files.list(backups)) {
            return s.filter(p -> p.getFileName().toString().startsWith("arenas-"))
                    .sorted(Comparator.comparing(Path::getFileName).reversed()).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private Optional<YamlConfiguration> latestValidBackup() {
        for (Path p : backups()) {
            try {
                YamlConfiguration y = new YamlConfiguration();
                y.loadFromString(Files.readString(p, StandardCharsets.UTF_8));
                return Optional.of(y);
            } catch (IOException | InvalidConfigurationException ignored) {
                // próximo
            }
        }
        return Optional.empty();
    }

    // ------------------------------------------------------------------ (de)serialização

    public static PartyArena read(String key, ConfigurationSection s) {
        if (s == null) throw new IllegalArgumentException("seção vazia");
        if (!PartyArena.isValidId(key)) throw new IllegalArgumentException("id inválido");
        String minigame = s.getString("minigame", "");
        if (minigame.isBlank()) throw new IllegalArgumentException("sem minigame");
        UUID id;
        try {
            id = UUID.fromString(s.getString("id", ""));
        } catch (IllegalArgumentException e) {
            id = UUID.nameUUIDFromBytes(("party-arena:" + key).getBytes(StandardCharsets.UTF_8));
        }
        PartyArena a = new PartyArena(id, key, minigame);
        a.name(s.getString("name", key));
        a.world(s.getString("world"));
        for (Map<?, ?> m : s.getMapList("spawns")) Coords.fromMap(m).ifPresent(a::addSpawn);
        Coords.fromSection(s.getConfigurationSection("spectator")).ifPresent(a::spectator);
        ConfigurationSection markers = s.getConfigurationSection("markers");
        if (markers != null) {
            for (String name : markers.getKeys(false)) {
                if (!PartyArena.isValidKey(name)) continue;
                for (Map<?, ?> m : markers.getMapList(name)) Coords.fromMap(m).ifPresent(c -> a.addMarker(name, c));
            }
        }
        ConfigurationSection regions = s.getConfigurationSection("regions");
        if (regions != null) {
            for (String name : regions.getKeys(false)) {
                if (!PartyArena.isValidKey(name)) continue;
                for (Map<?, ?> m : regions.getMapList(name)) box(m).ifPresent(b -> a.addRegion(name, b));
            }
        }
        ConfigurationSection bounds = s.getConfigurationSection("bounds");
        if (bounds != null) box(bounds.getValues(false)).ifPresent(a::bounds);
        if (s.isSet("void-y")) a.voidY(s.getDouble("void-y"));
        ConfigurationSection settings = s.getConfigurationSection("settings");
        if (settings != null) {
            for (String k : settings.getKeys(false)) if (PartyArena.isValidKey(k)) a.setting(k, settings.getString(k));
        }
        a.published(s.getBoolean("published", false));
        a.lastModified(s.getLong("last-modified", 0L));
        return a;
    }

    public static void write(YamlConfiguration yaml, String path, PartyArena a) {
        yaml.set(path + ".id", a.uuid().toString());
        yaml.set(path + ".name", a.name());
        yaml.set(path + ".minigame", a.minigame());
        yaml.set(path + ".world", a.world().orElse(null));
        yaml.set(path + ".published", a.published());
        yaml.set(path + ".last-modified", a.lastModified());
        yaml.set(path + ".spawns", a.spawns().stream().map(Coords::toMap).toList());
        a.spectator().ifPresent(c -> yaml.createSection(path + ".spectator", Coords.toMap(c)));
        for (Map.Entry<String, List<Coordinate>> e : a.allMarkers().entrySet()) {
            yaml.set(path + ".markers." + e.getKey(), e.getValue().stream().map(Coords::toMap).toList());
        }
        for (Map.Entry<String, List<Box>> e : a.allRegions().entrySet()) {
            yaml.set(path + ".regions." + e.getKey(), e.getValue().stream().map(ArenaRepository::boxMap).toList());
        }
        a.bounds().ifPresent(b -> yaml.createSection(path + ".bounds", boxMap(b)));
        a.voidY().ifPresent(y -> yaml.set(path + ".void-y", y));
        if (!a.settings().isEmpty()) {
            new java.util.TreeMap<>(a.settings()).forEach((k, v) -> yaml.set(path + ".settings." + k, v));
        }
    }

    static Map<String, Object> boxMap(Box b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("x1", b.minX());
        m.put("y1", b.minY());
        m.put("z1", b.minZ());
        m.put("x2", b.maxX());
        m.put("y2", b.maxY());
        m.put("z2", b.maxZ());
        return m;
    }

    static Optional<Box> box(Map<?, ?> m) {
        if (m == null) return Optional.empty();
        Integer[] v = new Integer[6];
        String[] keys = {"x1", "y1", "z1", "x2", "y2", "z2"};
        for (int i = 0; i < 6; i++) {
            Object o = m.get(keys[i]);
            if (o instanceof Number n) v[i] = n.intValue();
            else if (o instanceof String str) {
                try {
                    v[i] = Integer.parseInt(str.trim());
                } catch (NumberFormatException e) {
                    return Optional.empty();
                }
            } else return Optional.empty();
        }
        return Optional.of(Box.of(v[0], v[1], v[2], v[3], v[4], v[5]));
    }
}

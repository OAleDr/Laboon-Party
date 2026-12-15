package br.com.laboon.party.arena;

import br.com.laboon.bukkit.game.MapSettings;
import br.com.laboon.bukkit.game.RoomWorlds;
import br.com.laboon.game.geometry.Coordinate;
import br.com.laboon.party.api.MinigameRegistry;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

import java.io.IOException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Catálogo das arenas (rascunhos e publicadas) e publicação. O mundo de construção é guardado como mapa de sala do
 * Laboon ({@link RoomWorlds}, Slime no banco ou pasta) com o nome {@link PartyArena#mapName()}. Editar uma arena nunca
 * mexe em rodadas abertas (elas rodam numa cópia).
 */
public final class ArenaService {

    public record Result(boolean ok, String message) {}

    /** Resultado de {@link #openWorld}: o mundo (ou null) e uma mensagem. */
    public record Opened(World world, String message) {}

    private final ArenaRepository repository;
    private final MinigameRegistry registry;
    private final Logger logger;
    private final Map<String, PartyArena> arenas = new LinkedHashMap<>();
    private final Map<String, PartyArena> drafts = new LinkedHashMap<>();
    private RoomWorlds worlds;
    private String difficulty = "peaceful";

    public ArenaService(ArenaRepository repository, MinigameRegistry registry, Logger logger) {
        this.repository = repository;
        this.registry = registry;
        this.logger = logger;
    }

    public void useWorlds(RoomWorlds worlds, String difficulty) {
        this.worlds = worlds;
        this.difficulty = difficulty;
    }

    public Optional<RoomWorlds> worlds() {
        return Optional.ofNullable(worlds);
    }

    public synchronized ArenaRepository.LoadResult load() {
        ArenaRepository.LoadResult r = repository.load();
        arenas.clear();
        for (PartyArena a : r.arenas()) arenas.put(a.id(), a);
        return r;
    }

    public synchronized Optional<PartyArena> find(String id) {
        return id == null ? Optional.empty() : Optional.ofNullable(arenas.get(key(id)));
    }

    public synchronized List<PartyArena> all() {
        return List.copyOf(arenas.values());
    }

    public synchronized List<PartyArena> published() {
        return arenas.values().stream().filter(PartyArena::published).toList();
    }

    /** Arenas publicadas e guardadas (prontas para virar rodada) de um minigame. */
    public synchronized List<PartyArena> playable(String minigame) {
        return arenas.values().stream()
                .filter(a -> a.published() && a.minigame().equals(minigame))
                .filter(a -> roomValidator().validate(a).publishable())
                .filter(a -> stored(a.mapName()))
                .toList();
    }

    private boolean stored(String map) {
        if (worlds == null) return false;
        try {
            return worlds.exists(map);
        } catch (RuntimeException e) {
            logger.warning("Não foi possível ler o mapa " + map + ": " + e.getMessage());
            return false;
        }
    }

    // ------------------------------------------------------------------ edição

    public synchronized Optional<PartyArena> draft(String id) {
        PartyArena d = drafts.get(key(id));
        if (d != null) return Optional.of(d);
        PartyArena stored = arenas.get(key(id));
        if (stored == null) return Optional.empty();
        PartyArena copy = stored.copy();
        drafts.put(key(id), copy);
        return Optional.of(copy);
    }

    public synchronized boolean hasDraft(String id) {
        return drafts.containsKey(key(id));
    }

    public synchronized void discard(String id) {
        drafts.remove(key(id));
    }

    public synchronized Result create(String id, String minigame, String world) {
        if (!PartyArena.isValidId(id)) return new Result(false, "Id inválido (2-32: letras, números, _ ou -)");
        String game = minigame.toLowerCase(Locale.ROOT);
        if (!game.equals(PartyArena.HUB) && registry.find(game).isEmpty()) return new Result(false, "Minigame desconhecido: " + minigame);
        if (arenas.containsKey(key(id)) || drafts.containsKey(key(id))) return new Result(false, "Já existe uma arena " + id);
        drafts.put(key(id), new PartyArena(UUID.randomUUID(), id, game).world(world));
        return new Result(true, "Arena " + id + " (" + game + ") criada em " + world + " (rascunho). Use /party arena salvar.");
    }

    public ArenaValidator.Report validate(PartyArena arena) {
        return new ArenaValidator(registry, new ArenaValidator.BlockProbe() {
            @Override
            public boolean worldLoaded(String world) {
                return Bukkit.getWorld(world) != null;
            }

            @Override
            public boolean standable(String world, double x, double y, double z) {
                World w = Bukkit.getWorld(world);
                if (w == null) return false;
                Block feet = w.getBlockAt((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
                return !feet.getType().isSolid() && !feet.getRelative(BlockFace.UP).getType().isSolid()
                        && feet.getRelative(BlockFace.DOWN).getType().isSolid();
            }
        }).validate(arena);
    }

    /** Validação para abrir rodada: só a estrutura (o mundo da rodada é a cópia conferida ao publicar). */
    public ArenaValidator roomValidator() {
        return new ArenaValidator(registry, ArenaValidator.BlockProbe.trusting());
    }

    /** Grava o rascunho. Uma arena publicada que passou a ter erro crítico volta a rascunho. */
    public synchronized Result save(String id) {
        PartyArena draft = drafts.get(key(id));
        if (draft == null) return new Result(false, "Nada para salvar em " + id);
        PartyArena copy = draft.copy();
        if (copy.published() && !validate(copy).publishable()) copy.published(false);
        PartyArena previous = arenas.put(key(id), copy);
        try {
            repository.save(arenas.values());
        } catch (IOException e) {
            if (previous == null) arenas.remove(key(id));
            else arenas.put(key(id), previous);
            return new Result(false, "Falha ao gravar arenas.yml: " + e.getMessage());
        }
        drafts.remove(key(id));
        return new Result(true, "Arena " + id + " salva" + (copy.published() ? " (publicada)" : " (rascunho)"));
    }

    /** Valida, salva como publicada e guarda o mundo de construção como mapa das salas. */
    public synchronized Result publish(String id) {
        PartyArena draft = draft(id).orElse(null);
        if (draft == null) return new Result(false, "Arena não encontrada: " + id);
        ArenaValidator.Report report = validate(draft);
        if (!report.publishable()) {
            return new Result(false, "Publicação bloqueada: " + String.join("; ",
                    report.of(ArenaValidator.Severity.CRITICAL).stream().map(ArenaValidator.Issue::message).toList()));
        }
        draft.published(true);
        Result saved = save(id);
        if (!saved.ok()) return saved;
        return new Result(true, "Arena " + id + " publicada" + saveWorld(arenas.get(key(id))));
    }

    private String saveWorld(PartyArena arena) {
        if (worlds == null) return "";
        World world = arena.world().map(Bukkit::getWorld).orElse(null);
        if (world == null) return " (mundo não carregado: o mapa não foi gravado)";
        try {
            worlds.saveMap(arena.mapName(), world, settings(arena)).whenComplete((ok, error) -> {
                if (error != null) logger.log(Level.WARNING, "Falha ao gravar o mapa " + arena.mapName(), error);
                else logger.info("Arena " + arena.id() + " gravada como " + arena.mapName()
                        + (worlds.kind().equals("slime") ? " (publicada no banco Slime)" : " em " + worlds.mapsDirectory()));
            });
        } catch (RuntimeException e) {
            logger.log(Level.WARNING, "Falha ao gravar o mapa " + arena.mapName(), e);
            return " (o mapa não foi gravado: " + e.getMessage() + ")";
        }
        return "; mundo sendo gravado como " + arena.mapName();
    }

    /** Configurações gravadas com o mapa: spawn do mundo, dificuldade; PvP ligado nas arenas (o plugin filtra o dano). */
    public MapSettings settings(PartyArena arena) {
        Coordinate spawn = arena.spawns().stream().findFirst().or(arena::spectator).orElse(new Coordinate(0.5, 100, 0.5));
        return new MapSettings((int) Math.floor(spawn.x()), (int) Math.floor(spawn.y()), (int) Math.floor(spawn.z()),
                spawn.yaw(), difficulty, !arena.hub(), false, false, "normal");
    }

    /** Configurações para {@code publishMissing}: mapas na pasta que ainda não estão no banco. */
    public synchronized Optional<MapSettings> settingsForMap(String map) {
        if (map == null || !map.startsWith(PartyArena.MAP_PREFIX)) return Optional.empty();
        return find(map.substring(PartyArena.MAP_PREFIX.length())).filter(PartyArena::published).map(this::settings);
    }

    /**
     * Mundo de construção para editar dentro da rede: o mundo do rascunho se já carregado; senão o original gravado
     * ({@code maps/<mapName>}) é aberto pelo {@link RoomWorlds}. Só na thread principal.
     */
    public synchronized Opened openWorld(PartyArena draft) {
        String worldName = draft.world().orElse(draft.mapName());
        World world = Bukkit.getWorld(worldName);
        if (world != null) return new Opened(world, "");
        if (worlds == null) return new Opened(null, "Mundo " + worldName + " não está carregado.");
        try {
            world = worlds.openForEditing(draft.mapName());
        } catch (RuntimeException e) {
            logger.log(Level.WARNING, "Falha ao abrir a arena " + draft.id() + " para edição", e);
            return new Opened(null, "Falha ao abrir o mundo: " + e.getMessage());
        }
        if (world == null) {
            return new Opened(null, "A arena " + draft.id() + " não tem mundo gravado (" + draft.mapName() + ").");
        }
        if (!world.getName().equals(worldName)) {
            draft.world(world.getName());
            return new Opened(world, "Mundo da arena agora é " + world.getName() + " (salve/publique para gravar).");
        }
        return new Opened(world, "");
    }

    public synchronized Result unpublish(String id) {
        PartyArena d = draft(id).orElse(null);
        if (d == null) return new Result(false, "Arena não encontrada");
        d.published(false);
        return save(id);
    }

    public synchronized Result delete(String id) {
        PartyArena a = arenas.get(key(id));
        drafts.remove(key(id));
        if (a == null) return new Result(false, "Arena não encontrada");
        repository.backup("delete-" + id);
        arenas.remove(key(id));
        try {
            repository.save(arenas.values());
        } catch (IOException e) {
            arenas.put(key(id), a);
            return new Result(false, "Falha ao gravar: " + e.getMessage());
        }
        return new Result(true, "Arena " + id + " removida (backup criado)");
    }

    public synchronized Collection<PartyArena> drafts() {
        return List.copyOf(drafts.values());
    }

    private static String key(String id) {
        return id.toLowerCase(Locale.ROOT);
    }
}

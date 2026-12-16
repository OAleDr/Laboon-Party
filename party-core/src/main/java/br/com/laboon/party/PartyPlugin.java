package br.com.laboon.party;

import br.com.laboon.bukkit.game.RoomCatalog;
import br.com.laboon.bukkit.game.RoomWorlds;
import br.com.laboon.core.server.ServerRole;
import br.com.laboon.core.server.ServerType;
import br.com.laboon.core.server.catalog.CatalogGame;
import br.com.laboon.core.server.catalog.GameCatalog;
import br.com.laboon.core.server.room.RoomServices;
import br.com.laboon.game.GameContext;
import br.com.laboon.party.api.Minigame;
import br.com.laboon.party.arena.ArenaRepository;
import br.com.laboon.party.arena.ArenaService;
import br.com.laboon.party.arena.PartyArena;
import br.com.laboon.party.command.PartyCommand;
import br.com.laboon.party.config.Messages;
import br.com.laboon.party.config.PartyConfig;
import br.com.laboon.party.game.BukkitGameScheduler;
import br.com.laboon.party.game.GameObserver;
import br.com.laboon.party.game.HubItems;
import br.com.laboon.party.gui.PartyMenus;
import br.com.laboon.party.game.PartyGameManager;
import br.com.laboon.party.game.PartyServices;
import br.com.laboon.party.game.PartySpectators;
import br.com.laboon.party.game.SnapshotStore;
import br.com.laboon.party.hud.ScoreboardConfig;
import br.com.laboon.party.listener.ConnectionListener;
import br.com.laboon.party.listener.GameplayListener;
import br.com.laboon.party.listener.Guard;
import br.com.laboon.party.listener.IsolationListener;
import br.com.laboon.party.minigame.MinigameCatalog;
import br.com.laboon.party.minigame.MinigameSettings;
import br.com.laboon.party.minigame.SimpleMinigameRegistry;
import br.com.laboon.party.minigames.Minigames;
import br.com.laboon.party.room.LobbyService;
import br.com.laboon.party.room.PartyRooms;
import br.com.laboon.party.round.MinigameSelector;
import br.com.laboon.party.stats.LaboonBridge;
import br.com.laboon.party.stats.StatsService;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;

/**
 * Laboon Party: partidas com uma sequência de minigames sorteados, pontuação acumulada e pódio. Monta os serviços em
 * ordem de dependência, registra listeners e o comando uma vez e desmonta tudo no desligamento (jogadores devolvidos →
 * salas fechadas → GameManager).
 * <p>
 * Salas, mundos, estatísticas, ranking, missões, recompensas, catálogo dos lobbies e espectadores usam a
 * infraestrutura compartilhada do Laboon (Laboon-Game, RoomWorlds, RoomCatalog, perfis e progressão).
 */
public class PartyPlugin extends JavaPlugin {

    private static final String[] FILES = {"config.yml", "messages.yml", "scoreboard.yml"};
    private static final RoomCatalog.Info CATALOG_DEFAULTS = new RoomCatalog.Info(true, "Party", "<aqua>", "CAKE",
            List.of("Minigames sorteados em sequência:", "pontue em cada rodada e suba ao pódio!"), "party", Map.of());

    private final AtomicReference<PartyConfig> config = new AtomicReference<>();
    private final AtomicReference<Messages> messages = new AtomicReference<>();
    private final AtomicReference<ScoreboardConfig> scoreboard = new AtomicReference<>();
    private volatile boolean joinOnConnect = true;

    private GameContext gameContext;
    private PartyGameManager games;
    private PartyRooms rooms;
    private RoomCatalog catalog;
    private ArenaService arenas;
    private MinigameCatalog minigames;
    private PartyServices services;
    private boolean started;

    @Override
    public void onEnable() {
        if (Bukkit.getPluginManager().getPlugin("Laboon") == null) {
            getLogger().severe("Party precisa do plugin Laboon instalado e habilitado.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        br.com.laboon.bukkit.world.NaturalMobBlocker.install(this);
        // texturas dos menus: vão para a pasta que o Laboon junta no resource pack (antes de ele exportar o pack)
        try {
            var pack = new br.com.laboon.party.util.ResourcePackBootstrap(this::getResource, getDataFolder().toPath(), getLogger())
                    .copyDefaults();
            if (pack.total() > 0) getLogger().info("[ResourcePack] " + pack.total() + " arquivo(s) dos menus copiado(s).");
        } catch (RuntimeException e) {
            getLogger().log(Level.WARNING, "[ResourcePack] falha ao copiar as texturas dos menus", e);
        }
        try {
            start();
            started = true;
            getLogger().info("Laboon Party " + getPluginMeta().getVersion() + " habilitado: " + minigames.all().size()
                    + " minigame(s), " + arenas.published().size() + " arena(s) publicada(s).");
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Falha ao iniciar o Party; o plugin será desabilitado", e);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    private void start() {
        HubItems.init(this);
        for (String f : FILES) if (!new File(getDataFolder(), f).exists()) saveResource(f, false);

        SimpleMinigameRegistry registry = new SimpleMinigameRegistry();
        Minigames.registerAll(registry);
        minigames = new MinigameCatalog(registry);
        for (Minigame m : registry.all()) {
            String file = "minigames/" + m.id() + ".yml";
            if (!new File(getDataFolder(), file).exists() && getResource(file) != null) saveResource(file, false);
        }
        List<String> issues = loadConfigs();
        issues.forEach(i -> getLogger().warning("Configuração: " + i));

        Path data = getDataFolder().toPath();
        StatsService stats = new StatsService(new LaboonBridge(this), config::get, getLogger());
        arenas = new ArenaService(new ArenaRepository(data.resolve("arenas.yml"), data.resolve("arenas").resolve("backups"), 10),
                registry, getLogger());
        arenas.load().errors().forEach(e -> getLogger().warning("Arenas: " + e));
        List<GameObserver> observers = new CopyOnWriteArrayList<>();
        services = new PartyServices(this, config::get, messages::get, scoreboard::get, minigames, arenas,
                new MinigameSelector(config.get().match().avoidRecent()), stats, new SnapshotStore(data.resolve("snapshots"), getLogger()),
                new PartyServices.Index(), observers);

        gameContext = GameContext.create(new BukkitGameScheduler(this));
        games = new PartyGameManager(services, gameContext);

        PartyConfig.Rooms roomConfig = config.get().rooms();
        RoomWorlds worlds = RoomWorlds.resolve(this, roomConfig.storage());
        arenas.useWorlds(worlds, roomConfig.difficulty());
        RoomServices network = network(roomConfig);
        joinOnConnect = roomConfig.joinOnConnect();
        LobbyService lobby = new LobbyService(this, () -> config.get().lobbyServer(), messages::get, network);
        rooms = new PartyRooms(this, services, games, arenas, worlds, network, lobby, roomConfig,
                () -> getServer().getCurrentTick() * 50L);
        IsolationListener isolation = new IsolationListener(this, services.index());
        observers.add(rooms);
        observers.add(isolation);

        PartyMenus menus = new PartyMenus(services);
        installMenus(menus);
        Guard guard = new Guard(services);
        List<Listener> listeners = List.of(
                new ConnectionListener(this, guard, rooms, lobby, messages::get, () -> joinOnConnect),
                new GameplayListener(guard, menus), menus, isolation);
        for (Listener l : listeners) getServer().getPluginManager().registerEvents(l, this);

        PluginCommand command = getCommand("party");
        if (command == null) throw new IllegalStateException("Comando /party ausente no plugin.yml");
        PartyCommand executor = new PartyCommand(services, rooms, games, this::reloadAll);
        executor.menus(menus);
        command.setExecutor(executor);
        command.setTabCompleter(executor);

        PartySpectators.install(this, (p, map) -> rooms.join(p, null).whenComplete((outcome, error) -> {
            if (p.isOnline() && (error != null || outcome == null || !outcome.success())) messages.get().send(p, "join.no-room");
        }));
        rooms.start();

        catalog = new RoomCatalog(this, ServerType.PARTY,
                network == null ? null : new GameCatalog(network.redis()), network == null ? null : network.messageBus(),
                rooms.rooms().getServer(), () -> RoomCatalog.Info.load(getConfig().getConfigurationSection("catalog"), CATALOG_DEFAULTS),
                this::catalogSnapshot, () -> network != null && joinOnConnect);
        catalog.start();
    }

    /** Menus no layout do lobby (sem o Laboon completo, os comandos respondem no chat). */
    private void installMenus(PartyMenus menus) {
        try {
            var gui = getServer().getServicesManager().load(br.com.laboon.bukkit.api.gui.custom.menu.GuiService.class);
            var textures = getServer().getServicesManager().load(br.com.laboon.bukkit.api.resourcepack.TextureResourceManager.class);
            boolean ok = menus.install(this, gui, textures);
            getLogger().info("[Menus] " + (ok ? "minigames e estatísticas no layout do lobby." : "indisponíveis; usando o chat."));
        } catch (RuntimeException | LinkageError e) {
            getLogger().warning("[Menus] layout do lobby indisponível: " + e);
        }
    }

    /** O Party como os lobbies o veem (thread principal; só dados em memória). */
    private CatalogGame catalogSnapshot() {
        RoomCatalog.Info info = RoomCatalog.Info.load(getConfig().getConfigurationSection("catalog"), CATALOG_DEFAULTS);
        PartyConfig.Match match = config.get().match();
        List<RoomCatalog.ModeSpec> specs = List.of(new RoomCatalog.ModeSpec(PartyGameManager.MODE, 1, match.minPlayers(),
                match.maxPlayers(), config.get().displayName()));
        Map<String, List<String>> byMode = new LinkedHashMap<>();
        Map<String, String> mapNames = new HashMap<>();
        List<PartyArena> hubs = rooms.provider().candidates();
        byMode.put(PartyGameManager.MODE, hubs.stream().map(PartyArena::id).toList());
        hubs.forEach(h -> mapNames.put(h.id(), h.name()));
        return RoomCatalog.build(ServerType.PARTY, info, specs, byMode, mapNames);
    }

    private RoomServices network(PartyConfig.Rooms rooms) {
        RoomServices network = Bukkit.getServicesManager().load(RoomServices.class);
        if (network == null) {
            if (rooms.standalone()) return null;
            throw new IllegalStateException("RoomServices do Laboon ausente (Laboon sem Redis). Sem rede, use rooms.standalone: true.");
        }
        if (network.serverType() != ServerType.PARTY || network.serverRole() != ServerRole.GAME) {
            getLogger().warning("Laboon com server.type " + network.serverType() + " / server.role " + network.serverRole()
                    + ": para o proxy mandar jogadores de Party use server.type: PARTY e server.role: GAME.");
        }
        return network;
    }

    /** Lê config, mensagens, placar e os arquivos de cada minigame. */
    private List<String> loadConfigs() {
        List<String> issues = new ArrayList<>();
        config.set(PartyConfig.load(yaml("config.yml"), issues));
        YamlConfiguration msg = yaml("messages.yml");
        messages.set(new Messages(msg));
        scoreboard.set(ScoreboardConfig.load(yaml("scoreboard.yml"), issues));
        Map<String, MinigameSettings> settings = new HashMap<>();
        for (Minigame m : minigames.all()) settings.put(m.id(), MinigameSettings.load(m, yaml("minigames/" + m.id() + ".yml"), issues));
        minigames.settings(settings);
        return issues;
    }

    private YamlConfiguration yaml(String file) {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(new File(getDataFolder(), file));
        try (var in = getResource(file)) {
            if (in != null) y.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
        } catch (IOException ignored) {
            // sem padrões embutidos
        }
        return y;
    }

    /** /party reload: configurações novas valem para as próximas salas. */
    public synchronized List<String> reloadAll() {
        reloadConfig();
        List<String> issues = loadConfigs();
        joinOnConnect = config.get().rooms().joinOnConnect();
        arenas.load().errors().forEach(issues::add);
        return issues;
    }

    @Override
    public void onDisable() {
        if (!started) return;
        started = false;
        if (catalog != null) catalog.close();
        try {
            if (games != null) games.disposeAll();
            if (rooms != null) rooms.close();
            if (games != null) games.close();
        } catch (RuntimeException e) {
            getLogger().log(Level.SEVERE, "Erro ao encerrar as salas", e);
        }
        if (gameContext != null) gameContext.close();
    }

    // ------------------------------------------------------------------ acesso (integrações e testes)

    public PartyServices services() { return services; }
    public PartyRooms rooms() { return rooms; }
    public PartyGameManager games() { return games; }
    public ArenaService arenas() { return arenas; }
}

package br.com.laboon.party.command;

import br.com.laboon.bukkit.game.VanishEntry;
import br.com.laboon.party.api.Minigame;
import br.com.laboon.party.arena.ArenaService;
import br.com.laboon.party.arena.ArenaValidator;
import br.com.laboon.party.arena.PartyArena;
import br.com.laboon.party.config.Messages;
import br.com.laboon.party.game.PartyGame;
import br.com.laboon.party.game.PartyGameManager;
import br.com.laboon.party.game.PartyServices;
import br.com.laboon.party.minigame.MinigameCatalog;
import br.com.laboon.party.minigame.MinigameSettings;
import br.com.laboon.party.room.PartyRooms;
import br.com.laboon.party.stats.StatsService;
import br.com.laboon.party.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * {@code /party}: jogar, sair, estatísticas, lista de minigames e administração (salas, partida de teste, pular
 * rodada, ligar/desligar minigames, editor de arenas, diagnóstico, reload).
 */
public final class PartyCommand implements TabExecutor {

    private static final List<String> STAT_KEYS = List.of("matches", "wins", "losses", "podiums", "points", "best_points",
            "rounds", "round_wins", "kills", "deaths");

    private final PartyServices services;
    private final PartyRooms rooms;
    private final PartyGameManager games;
    private final Supplier<Messages> messages;
    private final ArenaCommand arena;
    private final Supplier<List<String>> reload;

    public PartyCommand(PartyServices services, PartyRooms rooms, PartyGameManager games, Supplier<List<String>> reload) {
        this.services = services;
        this.rooms = rooms;
        this.games = games;
        this.messages = services.messages();
        this.reload = reload;
        this.arena = new ArenaCommand(services.arenas(), services.minigames().registry(),
                p -> services.index().gameOf(p.getUniqueId()).ifPresent(g -> g.leave(p.getUniqueId(), false)));
    }

    private br.com.laboon.party.gui.PartyMenus menus;

    public void menus(br.com.laboon.party.gui.PartyMenus menus) {
        this.menus = menus;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "ajuda" : args[0].toLowerCase(Locale.ROOT);
        String[] rest = args.length == 0 ? new String[0] : Arrays.copyOfRange(args, 1, args.length);
        switch (sub) {
            case "jogar", "join", "play", "entrar" -> join(sender);
            case "sair", "leave" -> leave(sender);
            case "stats", "estatisticas" -> {
                if (rest.length == 0 && sender instanceof Player p && menus != null && menus.openStats(p)) break;
                stats(sender, rest);
            }
            case "minigames", "jogos" -> {
                if (sender instanceof Player p && menus != null && menus.openMinigames(p)) break;
                minigames(sender);
            }
            case "nivel", "level" -> level(sender);
            case "arena", "arenas" -> {
                if (admin(sender, "party.admin.arena")) arena.execute(sender, rest);
            }
            case "salas", "rooms", "partidas" -> {
                if (admin(sender, "party.admin")) rooms(sender);
            }
            case "info" -> {
                if (admin(sender, "party.admin")) target(sender, rest).ifPresentOrElse(g -> info(sender, g),
                        () -> send(sender, "<red>Sala não encontrada."));
            }
            case "start", "iniciar" -> {
                if (!admin(sender, "party.admin")) break;
                Optional<PartyGame> g = target(sender, rest);
                if (g.isPresent() && g.get().forceStart()) send(sender, "<green>Partida iniciada.");
                else send(sender, "<red>Nenhuma sala aguardando com jogadores. <gray>Para testar sozinho: <yellow>/party test");
            }
            case "test", "teste" -> {
                if (admin(sender, "party.admin")) player(sender).ifPresent(p -> test(p, rest));
            }
            case "pular", "skip" -> {
                if (!admin(sender, "party.admin")) break;
                Optional<PartyGame> g = target(sender, rest);
                if (g.isPresent() && g.get().skipRound()) send(sender, "<yellow>Rodada encerrada.");
                else send(sender, "<red>Nenhuma rodada em andamento.");
            }
            case "stop", "parar", "encerrar" -> {
                if (!admin(sender, "party.admin")) break;
                target(sender, rest).ifPresentOrElse(g -> {
                    g.stop();
                    send(sender, "<yellow>Sala " + g.roomId() + " encerrada.");
                }, () -> send(sender, "<red>Sala não encontrada."));
            }
            case "proximo", "next" -> {
                if (admin(sender, "party.admin")) forceNext(sender, rest);
            }
            case "jogo", "minigame" -> {
                if (admin(sender, "party.admin")) toggle(sender, rest);
            }
            case "diagnostico", "diag" -> {
                if (admin(sender, "party.admin")) diagnostics(sender);
            }
            case "reload" -> {
                if (!admin(sender, "party.admin")) break;
                List<String> issues = reload.get();
                send(sender, "<green>Party recarregado (" + issues.size() + " aviso(s)); salas abertas mantêm a configuração.");
                issues.forEach(i -> send(sender, "<yellow>⚠ " + i));
            }
            default -> {
                messages.get().list("help.player").forEach(l -> sender.sendMessage(Text.parse(l)));
                if (sender.hasPermission("party.admin")) messages.get().list("help.admin").forEach(l -> sender.sendMessage(Text.parse(l)));
            }
        }
        return true;
    }

    private void join(CommandSender sender) {
        player(sender).ifPresent(p -> {
            if (services.index().inGame(p.getUniqueId())) {
                messages.get().send(p, "join.already");
                return;
            }
            messages.get().send(p, "join.searching");
            rooms.join(p, null).whenComplete((outcome, error) -> {
                if (!p.isOnline()) return;
                if (error != null || outcome == null || !outcome.success()) messages.get().send(p, "join.no-room");
            });
        });
    }

    private void leave(CommandSender sender) {
        player(sender).ifPresent(p -> {
            Optional<PartyGame> g = services.index().gameOf(p.getUniqueId());
            if (g.isEmpty()) {
                messages.get().send(p, "leave.not-in-game");
                return;
            }
            g.get().leave(p.getUniqueId(), true);
            messages.get().send(p, "leave.left");
        });
    }

    private void level(CommandSender sender) {
        if (!(sender instanceof Player p)) return;
        services.stats().bridge().read(p.getUniqueId(), StatsService.MODE, List.of("xp"), s -> {
            long xp = s == null ? services.stats().xp(p.getUniqueId()) : s.getOrDefault("xp", 0L);
            int level = br.com.laboon.party.stats.PartyLevel.level(xp);
            messages.get().send(p, "level.info", "level", String.valueOf(level),
                    "into", String.valueOf(br.com.laboon.party.stats.PartyLevel.into(xp)),
                    "cost", level >= br.com.laboon.party.stats.PartyLevel.MAX ? "MAX" : String.valueOf(br.com.laboon.party.stats.PartyLevel.cost(level)),
                    "bar", "|".repeat(20), // messages.yml antigo (antes de bar_full/bar_empty)
                    "bar_full", "|".repeat(br.com.laboon.party.stats.PartyLevel.filled(xp, 20)),
                    "bar_empty", "|".repeat(20 - br.com.laboon.party.stats.PartyLevel.filled(xp, 20)), "xp", String.valueOf(xp));
        });
    }

    private void stats(CommandSender sender, String[] args) {
        UUID id;
        String name;
        if (args.length > 0 && !(sender instanceof Player self && self.getName().equalsIgnoreCase(args[0]))) {
            if (!sender.hasPermission("party.stats.others")) {
                messages.get().send(sender, "no-permission");
                return;
            }
            Player online = Bukkit.getPlayerExact(args[0]);
            OfflinePlayer off = online != null ? online : Bukkit.getOfflinePlayerIfCached(args[0]);
            if (off == null) {
                send(sender, "<red>Jogador desconhecido: " + args[0]);
                return;
            }
            id = off.getUniqueId();
            name = off.getName() != null ? off.getName() : args[0];
        } else if (sender instanceof Player p) {
            id = p.getUniqueId();
            name = p.getName();
        } else {
            send(sender, "<red>Uso: /party stats <jogador>");
            return;
        }
        StatsService stats = services.stats();
        stats.bridge().read(id, StatsService.MODE, STAT_KEYS, s -> {
            if (s == null) {
                send(sender, "<red>Estatísticas indisponíveis agora.");
                return;
            }
            long matches = s.getOrDefault("matches", 0L);
            long wins = s.getOrDefault("wins", 0L);
            String winRate = matches == 0 ? "0%" : Math.round(wins * 100.0 / matches) + "%";
            for (String line : messages.get().list("stats.lines")) {
                sender.sendMessage(Text.parse(line, "player", name, "matches", String.valueOf(matches), "wins", String.valueOf(wins),
                        "losses", String.valueOf(s.getOrDefault("losses", 0L)), "win_rate", winRate,
                        "podiums", String.valueOf(s.getOrDefault("podiums", 0L)), "points", String.valueOf(s.getOrDefault("points", 0L)),
                        "best_points", String.valueOf(s.getOrDefault("best_points", 0L)),
                        "rounds", String.valueOf(s.getOrDefault("rounds", 0L)), "round_wins", String.valueOf(s.getOrDefault("round_wins", 0L)),
                        "kills", String.valueOf(s.getOrDefault("kills", 0L)), "deaths", String.valueOf(s.getOrDefault("deaths", 0L))));
            }
        });
    }

    private void minigames(CommandSender sender) {
        MinigameCatalog catalog = services.minigames();
        for (Minigame m : catalog.all()) {
            MinigameSettings s = catalog.settings(m);
            int arenas = services.arenas().playable(m.id()).size();
            boolean on = catalog.enabled(m);
            send(sender, (on && arenas > 0 ? "<green>● " : on ? "<gold>◐ " : "<red>○ ") + "<white>" + s.info().name() + " <gray>(" + m.id()
                    + ") " + s.info().minPlayers() + "-" + s.info().maxPlayers() + " jogadores, " + arenas + " arena(s)"
                    + "<dark_gray> — " + s.info().objective());
        }
    }

    private void rooms(CommandSender sender) {
        if (games.games().isEmpty()) send(sender, "<gray>Nenhuma sala aberta.");
        for (PartyGame g : games.games()) {
            String minigame = g.currentRound().map(r -> r.info().name()).orElse("-");
            send(sender, "<gold>#" + g.number() + " <white>" + g.roomId() + " <gray>hub " + g.hub().id() + " / " + g.phase()
                    + " / rodada " + g.round() + "/" + g.totalRounds() + " (" + minigame + ") / " + g.participants().size()
                    + " jogador(es)" + (g.testMatch() ? " <yellow>(teste)" : ""));
        }
    }

    private void info(CommandSender sender, PartyGame g) {
        send(sender, "<gold>Sala " + g.roomId() + " <gray>(" + g.phase() + ", rodada " + g.round() + "/" + g.totalRounds() + ")");
        send(sender, "<gray>Rodadas jogadas: <white>" + (g.played().isEmpty() ? "-" : String.join(", ", g.played())));
        g.standings().ranking().forEach(r -> send(sender, "<gray>" + r.placement() + "º <white>" + r.row().name() + " <gray>"
                + r.row().points() + " pts, " + r.row().wins() + " vitória(s)"));
    }

    /**
     * Partida de teste: sala nova (no hub pedido ou em qualquer um), você dentro e começando já. Sozinho não grava
     * estatísticas e aceita qualquer minigame.
     * <pre>/party test [hub]</pre>
     */
    private void test(Player p, String[] args) {
        if (services.index().inGame(p.getUniqueId())) {
            send(p, "<red>Saia da sala atual primeiro (/party sair).");
            return;
        }
        String hub = args.length > 0 ? args[0] : null;
        if (hub != null && services.arenas().playable(PartyArena.HUB).stream().noneMatch(a -> a.id().equalsIgnoreCase(hub))) {
            send(p, "<red>Hub não publicado: " + hub);
            return;
        }
        VanishEntry.leave(p);
        send(p, "<gray>Abrindo uma sala de teste" + (hub == null ? "" : " no hub <white>" + hub) + "<gray>...");
        UUID id = p.getUniqueId();
        if (hub != null) {
            rooms.joinHub(p, hub).whenComplete((outcome, error) -> Bukkit.getScheduler().runTask(services.plugin(),
                    () -> afterTestJoin(id, error == null && outcome != null && outcome.success())));
            return;
        }
        // sala nova só para o teste (não entra numa sala aguardando de outros jogadores)
        rooms.open().whenComplete((game, error) -> Bukkit.getScheduler().runTask(services.plugin(), () -> {
            Player online = Bukkit.getPlayer(id);
            if (online == null) return;
            if (game == null || game.isEmpty()) {
                send(online, "<red>Não foi possível abrir a sala (sem hub publicado ou sem memória).");
                return;
            }
            afterTestJoin(id, game.get().join(online).success());
        }));
    }

    private void afterTestJoin(UUID id, boolean joined) {
        Player online = Bukkit.getPlayer(id);
        if (online == null) return;
        Optional<PartyGame> game = services.index().gameOf(id);
        if (!joined || game.isEmpty()) {
            send(online, "<red>Não foi possível entrar na sala de teste.");
            return;
        }
        game.get().forceStart();
        send(online, "<green>Partida de teste na sala " + game.get().roomId()
                + "<gray>. Com menos jogadores que o mínimo, não grava estatísticas. Pule rodadas com <yellow>/party pular");
    }

    private void forceNext(CommandSender sender, String[] args) {
        if (args.length < 1) {
            send(sender, "<red>Uso: /party proximo <minigame> [sala]");
            return;
        }
        Optional<Minigame> m = services.minigames().find(args[0].toLowerCase(Locale.ROOT));
        if (m.isEmpty()) {
            send(sender, "<red>Minigame desconhecido: " + args[0]);
            return;
        }
        if (services.arenas().playable(m.get().id()).isEmpty()) {
            send(sender, "<red>" + m.get().id() + " não tem arena publicada.");
            return;
        }
        String[] room = args.length > 1 ? new String[]{args[1]} : new String[0];
        target(sender, room).ifPresentOrElse(g -> {
            g.forceNext(m.get().id());
            send(sender, "<green>Próxima rodada: <white>" + m.get().id());
        }, () -> send(sender, "<red>Sala não encontrada."));
    }

    private void toggle(CommandSender sender, String[] args) {
        if (args.length < 2) {
            send(sender, "<red>Uso: /party jogo <ligar|desligar> <minigame>");
            return;
        }
        boolean on = args[0].equalsIgnoreCase("ligar") || args[0].equalsIgnoreCase("on");
        Optional<Minigame> m = services.minigames().find(args[1].toLowerCase(Locale.ROOT));
        if (m.isEmpty()) {
            send(sender, "<red>Minigame desconhecido: " + args[1]);
            return;
        }
        services.minigames().setRuntimeEnabled(m.get().id(), on);
        send(sender, (on ? "<green>" : "<yellow>") + m.get().id() + (on ? " ligado" : " desligado")
                + "<gray> (até reiniciar; para sempre: enabled no minigames/" + m.get().id() + ".yml)");
    }

    /** Arenas inválidas, minigames sem arena, hubs e salas presas. */
    private void diagnostics(CommandSender sender) {
        ArenaService arenas = services.arenas();
        send(sender, "<gold>Diagnóstico do Party");
        send(sender, "<gray>Mundos das salas: <white>" + arenas.worlds().map(w -> w.kind()).orElse("indisponível"));
        int hubs = arenas.playable(PartyArena.HUB).size();
        send(sender, (hubs > 0 ? "<green>✔ " : "<red>✖ ") + "<gray>Hubs jogáveis: <white>" + hubs);
        int playableGames = 0;
        for (Minigame m : services.minigames().all()) {
            int n = arenas.playable(m.id()).size();
            boolean on = services.minigames().enabled(m);
            if (on && n > 0) playableGames++;
            send(sender, (on && n > 0 ? "<green>✔ " : on ? "<yellow>⚠ " : "<dark_gray>○ ") + "<gray>" + m.id() + ": <white>" + n + " arena(s)"
                    + (on ? "" : " <dark_gray>(desligado)"));
        }
        if (playableGames == 0) send(sender, "<red>✖ Nenhum minigame jogável: as partidas não começam.");
        for (PartyArena a : arenas.all()) {
            ArenaValidator.Report r = arenas.validate(a);
            for (ArenaValidator.Issue i : r.issues()) {
                send(sender, (i.severity() == ArenaValidator.Severity.CRITICAL ? "<red>✖ " : "<yellow>⚠ ") + "<white>" + a.id() + "<gray>: " + i.message());
            }
            if (a.published() && arenas.playable(a.minigame()).stream().noneMatch(x -> x.id().equals(a.id()))) {
                send(sender, "<red>✖ <white>" + a.id() + "<gray>: publicada mas sem mundo gravado (" + a.mapName() + ") — publique de novo.");
            }
        }
        for (PartyGame g : games.games()) {
            if (g.phase().started() && g.participants().isEmpty()) {
                send(sender, "<yellow>⚠ Sala " + g.roomId() + " em " + g.phase() + " sem jogadores (fecha sozinha; /party parar " + g.roomId() + ")");
            }
        }
        send(sender, "<gray>Salas abertas: <white>" + games.games().size() + " <gray>Jogadores em sala: <white>" + services.index().size());
    }

    private Optional<PartyGame> target(CommandSender sender, String[] args) {
        if (args.length > 0) {
            return games.games().stream().filter(g -> g.roomId().equalsIgnoreCase(args[0]) || String.valueOf(g.number()).equals(args[0])).findFirst();
        }
        if (sender instanceof Player p) return services.index().gameOf(p.getUniqueId());
        return games.games().size() == 1 ? games.games().stream().findFirst() : Optional.empty();
    }

    private Optional<Player> player(CommandSender sender) {
        if (sender instanceof Player p) return Optional.of(p);
        send(sender, "<red>Só jogadores.");
        return Optional.empty();
    }

    private boolean admin(CommandSender sender, String permission) {
        if (sender.hasPermission(permission)) return true;
        messages.get().send(sender, "no-permission");
        return false;
    }

    private static void send(CommandSender sender, String mini) {
        sender.sendMessage(Text.parse(mini));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> options;
        if (args.length == 1) {
            options = new ArrayList<>(List.of("jogar", "sair", "stats", "minigames", "nivel"));
            if (sender.hasPermission("party.admin")) options.addAll(List.of("salas", "info", "start", "test", "pular", "proximo", "parar", "jogo", "diagnostico", "reload"));
            if (sender.hasPermission("party.admin.arena")) options.add("arena");
        } else if (args[0].equalsIgnoreCase("arena") && sender.hasPermission("party.admin.arena")) {
            options = arena.complete(Arrays.copyOfRange(args, 1, args.length));
        } else if (args[0].equalsIgnoreCase("jogo") && sender.hasPermission("party.admin")) {
            options = args.length == 2 ? List.of("ligar", "desligar") : services.minigames().all().stream().map(Minigame::id).toList();
        } else if (args[0].equalsIgnoreCase("proximo") && args.length == 2 && sender.hasPermission("party.admin")) {
            options = services.minigames().enabled().stream().map(Minigame::id).toList();
        } else if ((args[0].equalsIgnoreCase("test") || args[0].equalsIgnoreCase("teste")) && args.length == 2) {
            options = services.arenas().playable(PartyArena.HUB).stream().map(PartyArena::id).toList();
        } else if (List.of("info", "start", "pular", "parar", "stop").contains(args[0].toLowerCase(Locale.ROOT)) && args.length == 2) {
            options = games.games().stream().map(PartyGame::roomId).toList();
        } else {
            return List.of();
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(last)).toList();
    }
}

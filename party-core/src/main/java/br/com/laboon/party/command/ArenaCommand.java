package br.com.laboon.party.command;

import br.com.laboon.game.geometry.Coordinate;
import br.com.laboon.party.api.Box;
import br.com.laboon.party.api.Minigame;
import br.com.laboon.party.api.MinigameRegistry;
import br.com.laboon.party.arena.ArenaService;
import br.com.laboon.party.arena.ArenaValidator;
import br.com.laboon.party.arena.PartyArena;
import br.com.laboon.party.util.Coords;
import br.com.laboon.party.util.Text;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Editor de arenas por comando ({@code party.admin.arena}). Posições vêm de onde o administrador está (centro do
 * bloco, com a direção do olhar); caixas usam pos1/pos2 do próprio administrador.
 * <pre>
 * /party arena lista | criar &lt;arena&gt; &lt;minigame|hub&gt;
 * /party arena &lt;arena&gt; info | editar | validar | salvar | publicar | despublicar | descartar | remover
 * /party arena &lt;arena&gt; spawn [limpar] | espectador | marcador &lt;nome&gt; [limpar]
 * /party arena &lt;arena&gt; pos1 | pos2 | regiao &lt;nome&gt; [limpar] | limites [limpar]
 * /party arena &lt;arena&gt; void &lt;y|limpar&gt; | config &lt;chave&gt; [valor] | nome &lt;texto&gt;
 * </pre>
 */
final class ArenaCommand {

    private static final List<String> ACTIONS = List.of("info", "editar", "validar", "salvar", "publicar", "despublicar",
            "descartar", "remover", "spawn", "espectador", "marcador", "pos1", "pos2", "regiao", "limites", "void", "config", "nome");

    private final ArenaService arenas;
    private final MinigameRegistry registry;
    private final Consumer<Player> leaveRoom;
    private final Map<UUID, Coordinate[]> selections = new HashMap<>();

    ArenaCommand(ArenaService arenas, MinigameRegistry registry, Consumer<Player> leaveRoom) {
        this.arenas = arenas;
        this.registry = registry;
        this.leaveRoom = leaveRoom;
    }

    void execute(CommandSender sender, String[] a) {
        if (a.length == 0 || a[0].equalsIgnoreCase("ajuda") || a[0].equalsIgnoreCase("help")) {
            help(sender);
            return;
        }
        String first = a[0].toLowerCase(Locale.ROOT);
        if (first.equals("lista") || first.equals("listar") || first.equals("list")) {
            list(sender);
            return;
        }
        if (first.equals("criar") || first.equals("create")) {
            if (!(sender instanceof Player p) || a.length < 3) {
                send(sender, "<red>Uso: /party arena criar <arena> <minigame|hub> (estando no mundo da arena)");
                return;
            }
            result(sender, arenas.create(a[1], a[2], p.getWorld().getName()));
            return;
        }
        String id = a[0];
        if (a.length < 2) {
            info(sender, id);
            return;
        }
        String action = a[1].toLowerCase(Locale.ROOT);
        String[] args = Arrays.copyOfRange(a, 2, a.length);
        switch (action) {
            case "info" -> info(sender, id);
            case "editar", "edit", "tp" -> edit(sender, id);
            case "validar", "validate" -> validate(sender, id);
            case "salvar", "save" -> result(sender, arenas.save(id));
            case "publicar", "publish" -> {
                arenas.draft(id).ifPresent(d -> printReport(sender, arenas.validate(d)));
                result(sender, arenas.publish(id));
            }
            case "despublicar", "unpublish" -> result(sender, arenas.unpublish(id));
            case "descartar", "discard" -> {
                arenas.discard(id);
                send(sender, "<yellow>Alterações não salvas de " + id + " descartadas.");
            }
            case "remover", "delete" -> result(sender, arenas.delete(id));
            case "spawn" -> spawn(sender, id, args);
            case "espectador", "spectator" -> draftOr(sender, id).ifPresent(d -> inWorld(sender, d).ifPresent(p -> {
                Coordinate c = Coords.blockCenter(p.getLocation());
                d.spectator(c);
                send(sender, "<green>Espectadores em <white>" + Coords.format(c) + saveHint(id));
            }));
            case "marcador", "marker" -> marker(sender, id, args);
            case "pos1" -> corner(sender, id, 0);
            case "pos2" -> corner(sender, id, 1);
            case "regiao", "region" -> region(sender, id, args);
            case "limites", "bounds" -> bounds(sender, id, args);
            case "void" -> voidY(sender, id, args);
            case "config", "setting" -> setting(sender, id, args);
            case "nome", "name" -> {
                if (args.length == 0) {
                    send(sender, "<red>Uso: /party arena " + id + " nome <texto>");
                    break;
                }
                String name = String.join(" ", args);
                draftOr(sender, id).ifPresent(d -> {
                    d.name(name);
                    send(sender, "<green>Nome: <white>" + name + saveHint(id));
                });
            }
            default -> help(sender);
        }
    }

    // ------------------------------------------------------------------ ações

    private void list(CommandSender sender) {
        if (arenas.all().isEmpty() && arenas.drafts().isEmpty()) {
            send(sender, "<gray>Nenhuma arena. Crie com <yellow>/party arena criar <arena> <minigame|hub>");
            return;
        }
        Map<String, List<PartyArena>> byGame = new LinkedHashMap<>();
        for (PartyArena arena : arenas.all()) byGame.computeIfAbsent(arena.minigame(), k -> new ArrayList<>()).add(arena);
        for (PartyArena d : arenas.drafts()) {
            if (arenas.find(d.id()).isEmpty()) byGame.computeIfAbsent(d.minigame(), k -> new ArrayList<>()).add(d);
        }
        byGame.forEach((game, list) -> {
            send(sender, "<gold>" + game + " <gray>(" + list.size() + ")");
            for (PartyArena arena : list) {
                boolean playable = arena.published() && arenas.playable(arena.minigame()).stream().anyMatch(x -> x.id().equals(arena.id()));
                send(sender, (playable ? " <green>● " : arena.published() ? " <gold>◐ " : " <yellow>○ ") + "<white>" + arena.id()
                        + " <gray>(" + arena.name() + ", " + arena.spawnCount() + " spawn(s), mundo " + arena.world().orElse("?") + ")"
                        + (arenas.hasDraft(arena.id()) ? " <red>*" : ""));
            }
        });
        send(sender, "<dark_gray>● jogável  ◐ publicada sem mundo gravado  ○ rascunho  * alterações não salvas");
    }

    private void edit(CommandSender sender, String id) {
        if (!(sender instanceof Player p)) {
            send(sender, "<red>Só jogadores.");
            return;
        }
        Optional<PartyArena> draft = draftOr(sender, id);
        if (draft.isEmpty()) return;
        ArenaService.Opened opened = arenas.openWorld(draft.get());
        if (opened.world() == null) {
            send(sender, "<red>" + opened.message());
            return;
        }
        leaveRoom.accept(p);
        PartyArena arena = draft.get();
        Coordinate at = arena.spectator().or(() -> arena.spawns().stream().findFirst()).orElse(null);
        Location target = at == null ? opened.world().getSpawnLocation() : Coords.location(opened.world(), at);
        p.teleport(target);
        p.setGameMode(GameMode.CREATIVE);
        p.setAllowFlight(true);
        p.setFlying(true);
        send(sender, "<green>Editando <white>" + arena.id() + "<green> (" + arena.minigame() + ") no mundo <white>"
                + opened.world().getName() + "<green>. " + opened.message());
        send(sender, "<gray>Ajuste com /party arena " + arena.id() + " ... e grave com <yellow>/party arena " + arena.id()
                + " publicar<gray>. Teste: <yellow>/party test");
    }

    private void spawn(CommandSender sender, String id, String[] args) {
        draftOr(sender, id).ifPresent(d -> {
            if (args.length > 0 && args[0].equalsIgnoreCase("limpar")) {
                d.clearSpawns();
                send(sender, "<yellow>Spawns removidos." + saveHint(id));
                return;
            }
            inWorld(sender, d).ifPresent(p -> {
                Coordinate c = Coords.blockCenter(p.getLocation());
                d.addSpawn(c);
                send(sender, "<green>Spawn #" + d.spawnCount() + " em <white>" + Coords.format(c) + saveHint(id));
            });
        });
    }

    private void marker(CommandSender sender, String id, String[] args) {
        if (args.length == 0) {
            send(sender, "<red>Uso: /party arena " + id + " marcador <nome> [limpar]");
            draftOr(sender, id).ifPresent(d -> hints(sender, d));
            return;
        }
        String key = args[0].toLowerCase(Locale.ROOT);
        if (!PartyArena.isValidKey(key)) {
            send(sender, "<red>Nome inválido (a-z, 0-9, _ ou -).");
            return;
        }
        draftOr(sender, id).ifPresent(d -> {
            if (args.length > 1 && args[1].equalsIgnoreCase("limpar")) {
                d.clearMarkers(key);
                send(sender, "<yellow>Marcadores '" + key + "' removidos." + saveHint(id));
                return;
            }
            inWorld(sender, d).ifPresent(p -> {
                Coordinate c = Coords.blockCenter(p.getLocation());
                d.addMarker(key, c);
                send(sender, "<green>Marcador '" + key + "' #" + d.markerCount(key) + " em <white>" + Coords.format(c) + saveHint(id));
            });
        });
    }

    private void corner(CommandSender sender, String id, int index) {
        draftOr(sender, id).ifPresent(d -> inWorld(sender, d).ifPresent(p -> {
            Coordinate c = Coords.block(p.getLocation().getBlock());
            Coordinate[] sel = selections.computeIfAbsent(p.getUniqueId(), k -> new Coordinate[2]);
            sel[index] = c;
            String size = sel[0] != null && sel[1] != null ? "<gray> (seleção " + box(sel).sizeX() + "×" + box(sel).sizeY() + "×"
                    + box(sel).sizeZ() + ")" : "";
            send(sender, "<green>pos" + (index + 1) + " = <white>" + Coords.format(c) + size
                    + "<gray> · use <yellow>regiao <nome><gray> ou <yellow>limites");
        }));
    }

    private Optional<Box> selection(CommandSender sender) {
        if (!(sender instanceof Player p)) return Optional.empty();
        Coordinate[] sel = selections.get(p.getUniqueId());
        if (sel == null || sel[0] == null || sel[1] == null) {
            send(sender, "<red>Marque pos1 e pos2 primeiro.");
            return Optional.empty();
        }
        return Optional.of(box(sel));
    }

    private static Box box(Coordinate[] sel) {
        return Box.of((int) Math.floor(sel[0].x()), (int) Math.floor(sel[0].y()), (int) Math.floor(sel[0].z()),
                (int) Math.floor(sel[1].x()), (int) Math.floor(sel[1].y()), (int) Math.floor(sel[1].z()));
    }

    private void region(CommandSender sender, String id, String[] args) {
        if (args.length == 0) {
            send(sender, "<red>Uso: /party arena " + id + " regiao <nome> [limpar] <gray>(caixa de pos1 a pos2)");
            draftOr(sender, id).ifPresent(d -> hints(sender, d));
            return;
        }
        String key = args[0].toLowerCase(Locale.ROOT);
        if (!PartyArena.isValidKey(key)) {
            send(sender, "<red>Nome inválido (a-z, 0-9, _ ou -).");
            return;
        }
        draftOr(sender, id).ifPresent(d -> {
            if (args.length > 1 && args[1].equalsIgnoreCase("limpar")) {
                d.clearRegions(key);
                send(sender, "<yellow>Regiões '" + key + "' removidas." + saveHint(id));
                return;
            }
            inWorld(sender, d).flatMap(p -> selection(sender)).ifPresent(b -> {
                d.addRegion(key, b);
                send(sender, "<green>Região '" + key + "' #" + d.regionCount(key) + ": <white>" + b + saveHint(id));
            });
        });
    }

    private void bounds(CommandSender sender, String id, String[] args) {
        draftOr(sender, id).ifPresent(d -> {
            if (args.length > 0 && args[0].equalsIgnoreCase("limpar")) {
                d.bounds(null);
                send(sender, "<yellow>Limites removidos." + saveHint(id));
                return;
            }
            inWorld(sender, d).flatMap(p -> selection(sender)).ifPresent(b -> {
                d.bounds(b);
                send(sender, "<green>Limites: <white>" + b + saveHint(id));
            });
        });
    }

    private void voidY(CommandSender sender, String id, String[] args) {
        if (args.length == 0) {
            send(sender, "<red>Uso: /party arena " + id + " void <y|limpar>");
            return;
        }
        draftOr(sender, id).ifPresent(d -> {
            if (args[0].equalsIgnoreCase("limpar")) {
                d.voidY(null);
                send(sender, "<yellow>Altura do void automática (" + d.effectiveVoidY() + ")." + saveHint(id));
                return;
            }
            try {
                double y = Double.parseDouble(args[0]);
                d.voidY(y);
                send(sender, "<green>Abaixo de y=" + y + " conta como queda." + saveHint(id));
            } catch (NumberFormatException e) {
                send(sender, "<red>Use um número.");
            }
        });
    }

    private void setting(CommandSender sender, String id, String[] args) {
        if (args.length == 0) {
            draftOr(sender, id).ifPresent(d -> {
                if (d.settings().isEmpty()) send(sender, "<gray>Sem configurações próprias.");
                d.settings().forEach((k, v) -> send(sender, "<gray>" + k + " = <white>" + v));
            });
            return;
        }
        String key = args[0].toLowerCase(Locale.ROOT);
        if (!PartyArena.isValidKey(key)) {
            send(sender, "<red>Chave inválida.");
            return;
        }
        String value = args.length > 1 ? String.join(" ", Arrays.copyOfRange(args, 1, args.length)) : null;
        draftOr(sender, id).ifPresent(d -> {
            if (value == null || value.equalsIgnoreCase("limpar")) {
                d.setting(key, null);
                send(sender, "<yellow>" + key + " removido." + saveHint(id));
            } else {
                d.setting(key, value);
                send(sender, "<green>" + key + " = <white>" + value + saveHint(id));
            }
        });
    }

    private void validate(CommandSender sender, String id) {
        Optional<PartyArena> arena = arenas.hasDraft(id) ? arenas.draft(id) : arenas.find(id);
        if (arena.isEmpty()) {
            send(sender, "<red>Arena não encontrada: " + id);
            return;
        }
        printReport(sender, arenas.validate(arena.get()));
    }

    private void printReport(CommandSender sender, ArenaValidator.Report report) {
        if (report.issues().isEmpty()) {
            send(sender, "<green>Arena sem problemas.");
            return;
        }
        for (ArenaValidator.Issue i : report.issues()) {
            send(sender, (i.severity() == ArenaValidator.Severity.CRITICAL ? "<red>✖ " : "<yellow>⚠ ") + i.message());
        }
        send(sender, report.publishable() ? "<green>Pode publicar." : "<red>Corrija os erros (✖) para publicar.");
    }

    private void info(CommandSender sender, String id) {
        Optional<PartyArena> found = arenas.hasDraft(id) ? arenas.draft(id) : arenas.find(id);
        if (found.isEmpty()) {
            send(sender, "<red>Arena não encontrada: " + id);
            return;
        }
        PartyArena a = found.get();
        send(sender, "<gold>" + a.id() + " <gray>(" + a.name() + ", " + a.minigame() + ") "
                + (a.published() ? "<green>publicada" : "<yellow>rascunho") + (arenas.hasDraft(id) ? " <red>* alterações não salvas" : ""));
        send(sender, "<gray>Mundo: <white>" + a.world().orElse("?") + " <gray>Mapa: <white>" + a.mapName()
                + " <gray>Void: <white>y<" + a.effectiveVoidY() + (a.voidY().isEmpty() ? " (auto)" : ""));
        send(sender, "<gray>Spawns: <white>" + a.spawnCount() + " <gray>Espectador: <white>" + a.spectator().map(Coords::format).orElse("-")
                + " <gray>Limites: <white>" + a.bounds().map(Box::toString).orElse("-"));
        a.allMarkers().forEach((k, v) -> send(sender, "<dark_gray> • <gray>marcador " + k + ": <white>" + v.size()));
        a.allRegions().forEach((k, v) -> send(sender, "<dark_gray> • <gray>região " + k + ": <white>" + v.size()));
        a.settings().forEach((k, v) -> send(sender, "<dark_gray> • <gray>" + k + " = <white>" + v));
        hints(sender, a);
    }

    /** O que o minigame da arena espera (marcadores e regiões). */
    private void hints(CommandSender sender, PartyArena a) {
        if (a.hub()) {
            send(sender, "<dark_gray>Hub: spawns da espera, <gray>espectador<dark_gray> e marcadores <gray>podio-1, podio-2, podio-3");
            return;
        }
        Optional<Minigame> m = registry.find(a.minigame());
        if (m.isEmpty()) return;
        m.get().markers().forEach((k, v) -> send(sender, "<dark_gray>marcador <gray>" + k + "<dark_gray>: " + v));
        m.get().regions().forEach((k, v) -> send(sender, "<dark_gray>região <gray>" + k + "<dark_gray>: " + v));
    }

    private Optional<PartyArena> draftOr(CommandSender sender, String id) {
        Optional<PartyArena> d = arenas.draft(id);
        if (d.isEmpty()) send(sender, "<red>Arena não encontrada: " + id + " (/party arena criar " + id + " <minigame|hub>)");
        return d;
    }

    private Optional<Player> inWorld(CommandSender sender, PartyArena arena) {
        if (!(sender instanceof Player p)) {
            send(sender, "<red>Só jogadores.");
            return Optional.empty();
        }
        if (arena.world().map(w -> !w.equals(p.getWorld().getName())).orElse(false)) {
            send(sender, "<red>Você precisa estar no mundo da arena (" + arena.world().get() + "). Use /party arena "
                    + arena.id() + " editar");
            return Optional.empty();
        }
        if (arena.world().isEmpty()) arena.world(p.getWorld().getName());
        return Optional.of(p);
    }

    private static String saveHint(String id) {
        return "<gray> (grave com /party arena " + id + " salvar)";
    }

    private void result(CommandSender sender, ArenaService.Result r) {
        send(sender, (r.ok() ? "<green>" : "<red>") + r.message());
    }

    private void help(CommandSender sender) {
        for (String line : List.of(
                "<gold>Editor de arenas do Party",
                "<yellow>/party arena lista <gray>| <yellow>criar <arena> <minigame|hub> <gray>(no mundo da arena)",
                "<yellow>/party arena <arena> editar|info|validar|salvar|publicar|despublicar|descartar|remover",
                "<yellow>/party arena <arena> spawn [limpar] <gray>| <yellow>espectador <gray>| <yellow>marcador <nome> [limpar]",
                "<yellow>/party arena <arena> pos1|pos2 <gray>| <yellow>regiao <nome> [limpar] <gray>| <yellow>limites [limpar]",
                "<yellow>/party arena <arena> void <y|limpar> <gray>| <yellow>config <chave> [valor] <gray>| <yellow>nome <texto>",
                "<gray>Minigames: <white>" + String.join(", ", registry.all().stream().map(Minigame::id).toList()) + "<gray>, hub")) {
            send(sender, line);
        }
    }

    private static void send(CommandSender sender, String mini) {
        sender.sendMessage(Text.parse(mini));
    }

    List<String> complete(String[] a) {
        if (a.length == 1) {
            List<String> out = new ArrayList<>(List.of("lista", "criar", "ajuda"));
            arenas.all().forEach(x -> out.add(x.id()));
            return out;
        }
        if (a.length == 2 && !a[0].equalsIgnoreCase("criar") && !a[0].equalsIgnoreCase("lista")) return ACTIONS;
        if (a.length == 3 && a[0].equalsIgnoreCase("criar")) {
            List<String> out = new ArrayList<>(List.of(PartyArena.HUB));
            registry.all().forEach(m -> out.add(m.id()));
            return out;
        }
        if (a.length == 3) {
            Optional<PartyArena> arena = arenas.find(a[0]);
            return switch (a[1].toLowerCase(Locale.ROOT)) {
                case "spawn", "limites" -> List.of("limpar");
                case "void" -> List.of("limpar");
                case "marcador" -> arena.map(x -> x.hub() ? List.of("podio-1", "podio-2", "podio-3")
                        : registry.find(x.minigame()).map(m -> List.copyOf(m.markers().keySet())).orElse(List.of())).orElse(List.of());
                case "regiao" -> arena.flatMap(x -> registry.find(x.minigame())).map(m -> List.copyOf(m.regions().keySet())).orElse(List.of());
                default -> List.of();
            };
        }
        if (a.length == 4 && (a[1].equalsIgnoreCase("marcador") || a[1].equalsIgnoreCase("regiao"))) return List.of("limpar");
        return List.of();
    }
}

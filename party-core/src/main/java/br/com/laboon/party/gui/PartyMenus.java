package br.com.laboon.party.gui;

import br.com.laboon.bukkit.api.gui.custom.menu.GuiService;
import br.com.laboon.bukkit.api.resourcepack.TextureResourceManager;
import br.com.laboon.party.api.Minigame;
import br.com.laboon.party.api.MinigameInfo;
import br.com.laboon.party.api.Ranking;
import br.com.laboon.party.game.PartyServices;
import br.com.laboon.party.minigame.MinigameSettings;
import br.com.laboon.party.stats.PartyLevel;
import br.com.laboon.party.stats.StatsService;
import br.com.laboon.party.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Menus do Party no layout do lobby: <b>Minigames</b> (todos os minigames por tipo de disputa, com regras, chance no
 * sorteio e os seus números em cada um) e <b>Estatísticas</b> (geral com o nível do Party, e por minigame). Sem o
 * Laboon completo, os comandos caem no texto do chat.
 */
public final class PartyMenus implements org.bukkit.event.Listener {

    /** Chaves gerais lidas para o menu (por minigame, {@code <id>_played/_wins/_points/_kills/_time}). */
    public static final List<String> GENERAL = List.of("xp", "matches", "wins", "losses", "podiums", "points", "best_points",
            "rounds", "round_wins", "kills", "deaths");
    private static final List<String> PER_GAME = List.of("played", "wins", "points", "kills", "time");

    private final PartyServices services;
    private final Map<UUID, Map<String, Long>> cache = new ConcurrentHashMap<>();
    private StyledMenu<Minigame> minigames;
    private StyledMenu<Card> stats;

    /** Um cartão do menu de estatísticas. */
    public record Card(Material icon, String name, List<String> lore, boolean glow) {
    }

    public PartyMenus(PartyServices services) {
        this.services = services;
    }

    /** Monta os menus (no onEnable, antes de o Laboon exportar o pack). */
    public boolean install(Plugin plugin, GuiService gui, TextureResourceManager textures) {
        minigames = StyledMenu.create(plugin, gui, textures, new StyledMenu.Spec<>("laboonparty:minigames", "Minigames do Party",
                p -> List.of("<gray>Cada partida sorteia minigames", "<gray>destes. Mais pontos no fim vence!"),
                List.of(new StyledMenu.Tab("all", "all", p -> tab(Material.CAKE, "<white>Todos", count(null))),
                        new StyledMenu.Tab("survival", "skull", p -> tab(Material.IRON_SWORD, "<red>Sobrevivência", count(Ranking.SURVIVAL))),
                        new StyledMenu.Tab("race", "leaf", p -> tab(Material.LEATHER_BOOTS, "<green>Corrida", count(Ranking.RACE))),
                        new StyledMenu.Tab("score", "gem", p -> tab(Material.GOLD_INGOT, "<gold>Pontos", count(Ranking.SCORE)))),
                (p, tab) -> list(tab), this::minigameIcon, (ctx, m) -> { }));
        stats = StyledMenu.create(plugin, gui, textures, new StyledMenu.Spec<>("laboonparty:stats", "Estatísticas do Party",
                p -> List.of("<gray>Seus números no Party.", "<gray>Atualizam no fim de cada partida."),
                List.of(new StyledMenu.Tab("general", "gem", p -> tab(Material.NETHER_STAR, "<aqua>Geral", "")),
                        new StyledMenu.Tab("games", "all", p -> tab(Material.CAKE, "<yellow>Por minigame", ""))),
                this::cards, (p, c) -> StyledMenu.decorate(new ItemStack(c.icon()), c.name(), c.lore(), c.glow()), (ctx, c) -> { }));
        return minigames != null && stats != null;
    }

    public boolean available() {
        return minigames != null && stats != null;
    }

    /** Lê os números do jogador e abre o menu de minigames. */
    public boolean openMinigames(Player p) {
        if (minigames == null) return false;
        refresh(p, () -> minigames.open(p));
        return true;
    }

    public boolean openStats(Player p) {
        if (stats == null) return false;
        refresh(p, () -> stats.open(p));
        return true;
    }

    public void forget(UUID player) {
        cache.remove(player);
    }

    @org.bukkit.event.EventHandler
    public void onQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        forget(event.getPlayer().getUniqueId());
        services.stats().forget(event.getPlayer().getUniqueId());
    }

    private void refresh(Player p, Runnable then) {
        List<String> keys = new ArrayList<>(GENERAL);
        for (Minigame m : services.minigames().all()) for (String k : PER_GAME) keys.add(m.id() + "_" + k);
        services.stats().bridge().read(p.getUniqueId(), StatsService.MODE, keys, s -> {
            if (!p.isOnline()) return;
            cache.put(p.getUniqueId(), s == null ? Map.of() : new HashMap<>(s));
            then.run();
        });
    }

    private long stat(Player p, String key) {
        return cache.getOrDefault(p.getUniqueId(), Map.of()).getOrDefault(key, 0L);
    }

    // ------------------------------------------------------------------ minigames

    private String count(Ranking ranking) {
        long n = services.minigames().all().stream().filter(m -> ranking == null || services.minigames().settings(m).info().ranking() == ranking).count();
        return "<gray>" + n + " minigame(s)";
    }

    private static ItemStack tab(Material icon, String name, String lore) {
        return lore.isEmpty() ? StyledMenu.item(icon, name) : StyledMenu.item(icon, name, lore);
    }

    private List<Minigame> list(String tab) {
        Ranking only = switch (tab) {
            case "survival" -> Ranking.SURVIVAL;
            case "race" -> Ranking.RACE;
            case "score" -> Ranking.SCORE;
            default -> null;
        };
        List<Minigame> out = new ArrayList<>();
        for (Minigame m : services.minigames().all()) {
            if (only == null || services.minigames().settings(m).info().ranking() == only) out.add(m);
        }
        out.sort((a, b) -> services.minigames().settings(a).info().name().compareToIgnoreCase(services.minigames().settings(b).info().name()));
        return out;
    }

    private ItemStack minigameIcon(Player p, Minigame m) {
        MinigameSettings s = services.minigames().settings(m);
        MinigameInfo info = s.info();
        boolean on = services.minigames().enabled(m);
        boolean hasArena = !services.arenas().playable(m.id()).isEmpty();
        List<String> lore = new ArrayList<>();
        lore.add("<yellow>" + info.objective());
        lore.add("");
        for (String d : info.description()) lore.add("<gray>" + d);
        lore.add("");
        lore.add("<gray>Disputa: <white>" + ranking(info.ranking()));
        lore.add("<gray>Jogadores: <white>" + info.minPlayers() + "-" + info.maxPlayers() + " <gray>| Tempo: <white>" + Text.clock(info.timeLimitSeconds()));
        lore.add("<gray>Chance no sorteio: <white>" + chance(m));
        lore.add("");
        String id = m.id();
        lore.add("<aqua>Você: <white>" + stat(p, id + "_played") + " <gray>jogadas, <green>" + stat(p, id + "_wins")
                + " <gray>vitórias, <gold>" + stat(p, id + "_points") + " <gray>pts");
        long time = stat(p, id + "_time");
        if (time > 0) lore.add("<aqua>Recorde: <white>" + Text.millis(time));
        lore.add("");
        lore.add(!on ? "<red>Desligado no momento" : !hasArena ? "<red>Sem arena publicada" : "<green>No sorteio");
        return StyledMenu.decorate(new ItemStack(info.icon().isItem() ? info.icon() : Material.PAPER),
                (on && hasArena ? "<aqua><bold>" : "<gray><bold>") + info.name(), lore, on && hasArena);
    }

    private static String ranking(Ranking r) {
        return switch (r) {
            case SURVIVAL -> "último de pé vence";
            case RACE -> "quem chega primeiro";
            case SCORE -> "mais pontos vence";
        };
    }

    private String chance(Minigame m) {
        Collection<Minigame> on = services.minigames().enabled();
        int total = 0;
        for (Minigame x : on) if (!services.arenas().playable(x.id()).isEmpty()) total += services.minigames().settings(x).weight();
        if (total <= 0 || !on.contains(m) || services.arenas().playable(m.id()).isEmpty()) return "0%";
        return Math.round(services.minigames().settings(m).weight() * 100.0 / total) + "%";
    }

    // ------------------------------------------------------------------ estatísticas

    private List<Card> cards(Player p, String tab) {
        List<Card> out = new ArrayList<>();
        if ("games".equals(tab)) {
            for (Minigame m : list("all")) {
                MinigameInfo info = services.minigames().settings(m).info();
                String id = m.id();
                long played = stat(p, id + "_played");
                List<String> lore = new ArrayList<>();
                lore.add("<gray>Jogadas: <white>" + played);
                lore.add("<gray>Vitórias: <green>" + stat(p, id + "_wins")
                        + (played > 0 ? " <dark_gray>(" + Math.round(stat(p, id + "_wins") * 100.0 / played) + "%)" : ""));
                lore.add("<gray>Pontos: <gold>" + stat(p, id + "_points"));
                long kills = stat(p, id + "_kills");
                if (kills > 0) lore.add("<gray>Abates: <white>" + kills);
                long time = stat(p, id + "_time");
                if (time > 0) lore.add("<gray>Melhor tempo: <aqua>" + Text.millis(time));
                out.add(new Card(info.icon().isItem() ? info.icon() : Material.PAPER, "<yellow><bold>" + info.name(), lore, played > 0));
            }
            return out;
        }
        long xp = stat(p, "xp");
        int level = PartyLevel.level(xp);
        out.add(new Card(Material.EXPERIENCE_BOTTLE, "<aqua><bold>Nível " + level, List.of(
                "<gray>XP no nível: <white>" + PartyLevel.into(xp) + "<gray>/" + (level >= PartyLevel.MAX ? "MAX" : PartyLevel.cost(level)),
                PartyLevel.bar(xp, 20), "", "<gray>XP total do Party: <white>" + xp), true));
        long matches = stat(p, "matches");
        long wins = stat(p, "wins");
        out.add(new Card(Material.CAKE, "<white><bold>Partidas", List.of("<gray>Jogadas: <white>" + matches,
                "<gray>Vitórias: <green>" + wins, "<gray>Derrotas: <red>" + stat(p, "losses"),
                "<gray>Taxa de vitória: <white>" + (matches == 0 ? "0" : Math.round(wins * 100.0 / matches)) + "%"), false));
        out.add(new Card(Material.GOLD_BLOCK, "<gold><bold>Pódios", List.of("<gray>Top 3: <white>" + stat(p, "podiums")), false));
        out.add(new Card(Material.SUNFLOWER, "<gold><bold>Pontos", List.of("<gray>Total: <gold>" + stat(p, "points"),
                "<gray>Melhor partida: <gold>" + stat(p, "best_points")), false));
        out.add(new Card(Material.CLOCK, "<yellow><bold>Rodadas", List.of("<gray>Jogadas: <white>" + stat(p, "rounds"),
                "<gray>Vencidas: <green>" + stat(p, "round_wins")), false));
        out.add(new Card(Material.IRON_SWORD, "<red><bold>Combate", List.of("<gray>Abates: <white>" + stat(p, "kills"),
                "<gray>Eliminações: <white>" + stat(p, "deaths")), false));
        // minigame favorito: o mais jogado
        Minigame fav = null;
        long most = 0;
        for (Minigame m : services.minigames().all()) {
            long n = stat(p, m.id() + "_played");
            if (n > most) {
                most = n;
                fav = m;
            }
        }
        if (fav != null) {
            MinigameInfo info = services.minigames().settings(fav).info();
            out.add(new Card(info.icon().isItem() ? info.icon() : Material.PAPER, "<light_purple><bold>Favorito",
                    List.of("<white>" + info.name(), "<gray>" + most + " rodada(s)"), true));
        }
        return out;
    }
}

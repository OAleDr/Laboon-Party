package br.com.laboon.party.hud;

import br.com.laboon.bukkit.api.LaboonScoreboard;
import br.com.laboon.party.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.logging.Logger;

/** Placares de UMA sala (sidebar do {@link LaboonScoreboard} do Laboon, um por jogador). */
public final class PartyScoreboards {

    private final Logger logger;
    private final Map<UUID, LaboonScoreboard> boards = new HashMap<>();
    private boolean warned;

    public PartyScoreboards(Logger logger) {
        this.logger = logger;
    }

    public void add(Player p, String title) {
        remove(p.getUniqueId());
        try {
            LaboonScoreboard board = new LaboonScoreboard(p, "");
            // imagem do Party (glifo da fonte padrão do pack do Laboon) no título, como nos outros minigames
            board.setTitle(br.com.laboon.bukkit.display.ModeLogo.PARTY.component());
            board.show();
            boards.put(p.getUniqueId(), board);
        } catch (RuntimeException | LinkageError e) {
            if (!warned) logger.warning("[Placar] indisponível: " + e);
            warned = true;
        }
    }

    public void remove(UUID id) {
        LaboonScoreboard board = boards.remove(id);
        if (board == null) return;
        try {
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.isOnline()) board.destroy();
        } catch (RuntimeException ignored) {
            // jogador saindo
        }
    }

    public void clear() {
        for (UUID id : List.copyOf(boards.keySet())) remove(id);
    }

    /** Redesenha as linhas de todos; {@code values} dá os placeholders de cada jogador. */
    public void render(List<String> lines, Function<Player, String[]> values) {
        for (Map.Entry<UUID, LaboonScoreboard> e : boards.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) continue;
            try {
                String[] v = values.apply(p);
                List<Component> parsed = new ArrayList<>(lines.size());
                for (String line : lines) parsed.add(Text.parse(line, v));
                e.getValue().setLines(parsed);
                e.getValue().update();
            } catch (RuntimeException ex) {
                if (!warned) logger.warning("[Placar] falha ao atualizar: " + ex);
                warned = true;
            }
        }
    }
}

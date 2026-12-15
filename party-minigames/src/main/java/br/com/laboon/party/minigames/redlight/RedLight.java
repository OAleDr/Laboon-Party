package br.com.laboon.party.minigames.redlight;

import br.com.laboon.party.api.ArenaSpec;
import br.com.laboon.party.api.Minigame;
import br.com.laboon.party.api.MinigameInfo;
import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.Ranking;
import br.com.laboon.party.api.RoundContext;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Batatinha Frita 1, 2, 3: corra até a chegada só enquanto a luz está verde. Quem se mexe no vermelho volta para o
 * começo (ou é eliminado, se {@code eliminate: true}). A "boneca" fica no marcador {@code boneca}.
 */
public final class RedLight implements Minigame {

    @Override
    public String id() {
        return "redlight";
    }

    @Override
    public MinigameInfo info() {
        return new MinigameInfo("Batatinha Frita 1, 2, 3", "Corra no verde, pare no vermelho!",
                List.of("Se mexeu no vermelho, volta para o começo.", "Chegue primeiro na linha final."),
                Material.REDSTONE_LAMP, 1, 16, 150, Ranking.RACE, true);
    }

    @Override
    public Map<String, String> markers() {
        return Map.of("boneca", "onde fica a boneca (virada para os jogadores)");
    }

    @Override
    public Map<String, String> regions() {
        return Map.of("chegada", "linha final");
    }

    @Override
    public List<String> validate(ArenaSpec arena) {
        List<String> problems = new ArrayList<>();
        if (arena.spawnCount() < 1) problems.add("Batatinha Frita precisa de pelo menos 1 spawn.");
        if (arena.regionCount("chegada") < 1) problems.add("Batatinha Frita precisa da região 'chegada'.");
        return problems;
    }

    @Override
    public MinigameRound createRound(RoundContext context) {
        return new RedLightRound(context);
    }
}

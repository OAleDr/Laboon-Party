package br.com.laboon.party.minigames.dropper;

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
 * Dropper: caia pelo poço desviando dos obstáculos até a água (região {@code chegada}). Bateu em algo = volta ao
 * começo do nível. Níveis extras: marcadores {@code nivel} (começo do nível 2, 3...) e uma região {@code chegada}
 * por nível, na mesma ordem.
 */
public final class Dropper implements Minigame {

    @Override
    public String id() {
        return "dropper";
    }

    @Override
    public MinigameInfo info() {
        return new MinigameInfo("Dropper", "Caia até a água sem bater em nada!",
                List.of("Desvie dos obstáculos na queda.", "Bateu? Volta para o começo do nível."),
                Material.WATER_BUCKET, 1, 16, 150, Ranking.RACE, true);
    }

    @Override
    public Map<String, String> markers() {
        return Map.of("nivel", "começo do nível 2, 3... (em ordem; opcional)");
    }

    @Override
    public Map<String, String> regions() {
        return Map.of("chegada", "água no fundo de cada nível (uma por nível, em ordem)");
    }

    @Override
    public List<String> validate(ArenaSpec arena) {
        List<String> problems = new ArrayList<>();
        if (arena.spawnCount() < 1) problems.add("Dropper precisa de pelo menos 1 spawn.");
        if (arena.regionCount("chegada") < 1) problems.add("Dropper precisa da região 'chegada'.");
        if (arena.regionCount("chegada") < arena.markerCount("nivel") + 1)
            problems.add("Dropper precisa de uma região 'chegada' por nível (marcadores 'nivel' + 1).");
        return problems;
    }

    @Override
    public MinigameRound createRound(RoundContext context) {
        return new DropperRound(context);
    }
}

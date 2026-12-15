package br.com.laboon.party.minigames.parkour;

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
 * Corrida de Parkour: checkpoints em ordem (marcadores {@code checkpoint}) até a região {@code chegada}. Caiu = volta
 * ao último checkpoint. Blocos de slime e cargas de vento (1.21) opcionais deixam o percurso mais variado.
 */
public final class ParkourRace implements Minigame {

    @Override
    public String id() {
        return "parkour";
    }

    @Override
    public MinigameInfo info() {
        return new MinigameInfo("Corrida de Parkour", "Chegue primeiro ao fim do percurso!",
                List.of("Passe pelos checkpoints em ordem.", "Caiu? Volta para o último checkpoint."),
                Material.LEATHER_BOOTS, 1, 16, 180, Ranking.RACE, true);
    }

    @Override
    public Map<String, String> markers() {
        return Map.of("checkpoint", "checkpoints do percurso, em ordem");
    }

    @Override
    public Map<String, String> regions() {
        return Map.of("chegada", "área final do percurso");
    }

    @Override
    public List<String> validate(ArenaSpec arena) {
        List<String> problems = new ArrayList<>();
        if (arena.spawnCount() < 1) problems.add("Parkour precisa de pelo menos 1 spawn.");
        if (arena.regionCount("chegada") < 1) problems.add("Parkour precisa da região 'chegada'.");
        return problems;
    }

    @Override
    public MinigameRound createRound(RoundContext context) {
        return new ParkourRound(context);
    }
}

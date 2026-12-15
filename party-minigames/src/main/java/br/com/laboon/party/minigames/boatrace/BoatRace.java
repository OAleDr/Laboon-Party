package br.com.laboon.party.minigames.boatrace;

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

/** Corrida de Barcos no gelo: checkpoints {@code checkpoint} em ordem e região {@code chegada}. */
public final class BoatRace implements Minigame {

    @Override
    public String id() {
        return "boatrace";
    }

    @Override
    public MinigameInfo info() {
        return new MinigameInfo("Corrida de Barcos", "Chegue primeiro de barco!",
                List.of("Passe pelos checkpoints em ordem.", "Gelo azul = muito mais rápido."),
                Material.OAK_BOAT, 1, 16, 180, Ranking.RACE, true);
    }

    @Override
    public Map<String, String> markers() {
        return Map.of("checkpoint", "checkpoints da pista, em ordem");
    }

    @Override
    public Map<String, String> regions() {
        return Map.of("chegada", "linha de chegada");
    }

    @Override
    public List<String> validate(ArenaSpec arena) {
        List<String> problems = new ArrayList<>();
        if (arena.spawnCount() < 1) problems.add("Corrida de Barcos precisa de pelo menos 1 spawn.");
        if (arena.regionCount("chegada") < 1) problems.add("Corrida de Barcos precisa da região 'chegada'.");
        return problems;
    }

    @Override
    public MinigameRound createRound(RoundContext context) {
        return new BoatRaceRound(context);
    }
}

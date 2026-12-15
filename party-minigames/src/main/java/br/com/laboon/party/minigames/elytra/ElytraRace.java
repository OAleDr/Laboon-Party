package br.com.laboon.party.minigames.elytra;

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
 * Corrida de Élitros (novo): voe pelos anéis (marcadores {@code anel}) em ordem até a chegada. Fogos de artifício
 * limitados; cada anel devolve um. Encostou no chão fora da largada = volta ao último anel planando.
 */
public final class ElytraRace implements Minigame {

    @Override
    public String id() {
        return "elytra";
    }

    @Override
    public MinigameInfo info() {
        return new MinigameInfo("Corrida de Élitros", "Voe pelos anéis até a chegada!",
                List.of("Pule da plataforma e abra os élitros (Espaço no ar).", "Cada anel devolve um foguete."),
                Material.ELYTRA, 1, 16, 150, Ranking.RACE, true);
    }

    @Override
    public Map<String, String> markers() {
        return Map.of("anel", "centro de cada anel, em ordem (yaw = direção do voo)");
    }

    @Override
    public Map<String, String> regions() {
        return Map.of("chegada", "pista de pouso final");
    }

    @Override
    public List<String> validate(ArenaSpec arena) {
        List<String> problems = new ArrayList<>();
        if (arena.spawnCount() < 1) problems.add("Corrida de Élitros precisa de pelo menos 1 spawn.");
        if (arena.markerCount("anel") < 2) problems.add("Corrida de Élitros precisa de pelo menos 2 marcadores 'anel'.");
        if (arena.regionCount("chegada") < 1) problems.add("Corrida de Élitros precisa da região 'chegada'.");
        return problems;
    }

    @Override
    public MinigameRound createRound(RoundContext context) {
        return new ElytraRound(context);
    }
}

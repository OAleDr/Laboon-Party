package br.com.laboon.party.minigames.archery;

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
 * Tiro ao Alvo: acerte os blocos-alvo do mapa (centro vale mais) e os alvos-bônus que se movem entre os
 * marcadores {@code bonus}. Mais pontos no fim do tempo vence.
 */
public final class Archery implements Minigame {

    @Override
    public String id() {
        return "archery";
    }

    @Override
    public MinigameInfo info() {
        return new MinigameInfo("Tiro ao Alvo", "Faça mais pontos acertando os alvos!",
                List.of("Centro do alvo: 3 pontos. Borda: 1.", "Alvos dourados se movem e valem mais."),
                Material.BOW, 1, 16, 90, Ranking.SCORE, true);
    }

    @Override
    public Map<String, String> markers() {
        return Map.of("bonus", "pares de pontos (ida e volta) dos alvos dourados móveis");
    }

    @Override
    public List<String> validate(ArenaSpec arena) {
        List<String> problems = new ArrayList<>();
        if (arena.spawnCount() < 1) problems.add("Tiro ao Alvo precisa de pelo menos 1 spawn.");
        return problems;
    }

    @Override
    public MinigameRound createRound(RoundContext context) {
        return new ArcheryRound(context);
    }
}

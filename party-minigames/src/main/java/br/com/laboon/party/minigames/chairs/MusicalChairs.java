package br.com.laboon.party.minigames.chairs;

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
 * Dança das Cadeiras: ande enquanto a música toca; quando ela para, aparecem cadeiras (uma a menos que o número
 * de jogadores) em marcadores {@code cadeira} sorteados. Quem ficar sem cadeira está fora.
 */
public final class MusicalChairs implements Minigame {

    @Override
    public String id() {
        return "chairs";
    }

    @Override
    public MinigameInfo info() {
        return new MinigameInfo("Dança das Cadeiras", "Sente quando a música parar!",
                List.of("A música para e as cadeiras aparecem.", "Encoste ou clique numa cadeira para sentar."),
                Material.OAK_STAIRS, 2, 16, 240, Ranking.SURVIVAL, false);
    }

    @Override
    public Map<String, String> markers() {
        return Map.of("cadeira", "onde as cadeiras podem aparecer (16 ou mais)");
    }

    @Override
    public List<String> validate(ArenaSpec arena) {
        List<String> problems = new ArrayList<>();
        if (arena.markerCount("cadeira") < 15) problems.add("Dança das Cadeiras precisa de pelo menos 15 marcadores 'cadeira'.");
        return problems;
    }

    @Override
    public MinigameRound createRound(RoundContext context) {
        return new ChairsRound(context);
    }
}

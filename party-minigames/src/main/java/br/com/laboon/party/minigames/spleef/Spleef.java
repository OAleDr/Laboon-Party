package br.com.laboon.party.minigames.spleef;

import br.com.laboon.party.api.ArenaSpec;
import br.com.laboon.party.api.Minigame;
import br.com.laboon.party.api.MinigameInfo;
import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.Ranking;
import br.com.laboon.party.api.RoundContext;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;

/**
 * Spleef: pá de quebra instantânea; quebre a neve embaixo dos adversários. Cada bloco quebrado vira uma bola de neve,
 * que também quebra o bloco onde acerta. Quem cai está fora.
 */
public final class Spleef implements Minigame {

    @Override
    public String id() {
        return "spleef";
    }

    @Override
    public MinigameInfo info() {
        return new MinigameInfo("Spleef", "Quebre o chão dos adversários!",
                List.of("Pá: quebra a neve na hora.", "Bolas de neve quebram o bloco que acertam."),
                Material.DIAMOND_SHOVEL, 2, 16, 180, Ranking.SURVIVAL, true);
    }

    @Override
    public List<String> validate(ArenaSpec arena) {
        List<String> problems = new ArrayList<>();
        if (arena.spawnCount() < 2) problems.add("Spleef precisa de pelo menos 2 spawns.");
        return problems;
    }

    @Override
    public MinigameRound createRound(RoundContext context) {
        return new SpleefRound(context);
    }
}

package br.com.laboon.party.minigames.mlg;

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
 * MLG: vários saltos de uma plataforma alta; em cada um o jogador recebe um item de salvamento diferente (balde de
 * água, neve em pó, teia, bloco de slime, carga de vento...) e precisa chegar ao chão sem dano de queda. Cada salvamento
 * vale 1 ponto da rodada (classificação por pontuação). Os spawns são os pontos de salto (em cima de um bloco que some
 * na largada); cada salto sobe {@code height-step} blocos.
 */
public final class Mlg implements Minigame {

    @Override
    public String id() {
        return "mlg";
    }

    @Override
    public MinigameInfo info() {
        return new MinigameInfo("MLG", "Salve-se da queda!",
                List.of("Pule e use o item na hora certa.", "Cada salto muda o item de salvamento."),
                Material.WATER_BUCKET, 1, 16, 150, Ranking.SCORE, true);
    }

    @Override
    public List<String> validate(ArenaSpec arena) {
        List<String> problems = new ArrayList<>();
        if (arena.spawnCount() < 1) problems.add("MLG precisa de pontos de salto (spawns) no alto.");
        return problems;
    }

    @Override
    public MinigameRound createRound(RoundContext context) {
        return new MlgRound(context);
    }
}

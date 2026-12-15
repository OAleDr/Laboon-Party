package br.com.laboon.party.minigames.maca;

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
 * Duelo de Maças (novo, mecânica da 1.21): todos com uma maça e cargas de vento. Pular com a carga de vento e cair em
 * cima de alguém com a maça é o golpe mais forte (quanto maior a queda, maior o golpe). Combate com dano; quem cai
 * no vazio ou fica sem vida está fora.
 */
public final class DueloMacas implements Minigame {

    @Override
    public String id() {
        return "maca";
    }

    @Override
    public MinigameInfo info() {
        return new MinigameInfo("Duelo de Maças", "Esmague todos com a maça!",
                List.of("Use a carga de vento para pular alto.", "Caia em cima de alguém com a maça!"),
                Material.MACE, 2, 16, 150, Ranking.SURVIVAL, true);
    }

    @Override
    public List<String> validate(ArenaSpec arena) {
        List<String> problems = new ArrayList<>();
        if (arena.spawnCount() < 2) problems.add("Duelo de Maças precisa de pelo menos 2 spawns.");
        return problems;
    }

    @Override
    public MinigameRound createRound(RoundContext context) {
        return new DueloMacasRound(context);
    }
}

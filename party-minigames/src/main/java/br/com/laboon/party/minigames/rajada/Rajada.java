package br.com.laboon.party.minigames.rajada;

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
 * Rajada (novo, mecânica da 1.21): cargas de vento arremessam os adversários. A plataforma encolhe de fora para
 * dentro durante a rodada (região {@code plataforma}); quem cai está fora.
 */
public final class Rajada implements Minigame {

    @Override
    public String id() {
        return "rajada";
    }

    @Override
    public MinigameInfo info() {
        return new MinigameInfo("Rajada", "Arremesse todos com cargas de vento!",
                List.of("Cargas de vento jogam longe (e você também pode pular com elas).",
                        "A plataforma encolhe com o tempo."),
                Material.WIND_CHARGE, 2, 16, 150, Ranking.SURVIVAL, true);
    }

    @Override
    public Map<String, String> regions() {
        return Map.of("plataforma", "blocos que vão sumindo de fora para dentro");
    }

    @Override
    public List<String> validate(ArenaSpec arena) {
        List<String> problems = new ArrayList<>();
        if (arena.spawnCount() < 2) problems.add("Rajada precisa de pelo menos 2 spawns.");
        return problems;
    }

    @Override
    public MinigameRound createRound(RoundContext context) {
        return new RajadaRound(context);
    }
}

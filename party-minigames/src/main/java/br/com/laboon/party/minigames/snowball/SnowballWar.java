package br.com.laboon.party.minigames.snowball;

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
 * Snowball War: bolas de neve empurram (sem dano); munição limitada que recarrega com o tempo. Quem cai da arena
 * está fora e o último em pé vence.
 */
public final class SnowballWar implements Minigame {

    @Override
    public String id() {
        return "snowball";
    }

    @Override
    public MinigameInfo info() {
        return new MinigameInfo("Snowball War", "Derrube todos com bolas de neve!",
                List.of("Cada bola de neve empurra forte.", "A munição recarrega sozinha."),
                Material.SNOWBALL, 2, 16, 150, Ranking.SURVIVAL, true);
    }

    @Override
    public List<String> validate(ArenaSpec arena) {
        List<String> problems = new ArrayList<>();
        if (arena.spawnCount() < 2) problems.add("Snowball War precisa de pelo menos 2 spawns.");
        return problems;
    }

    @Override
    public MinigameRound createRound(RoundContext context) {
        return new SnowballRound(context);
    }
}

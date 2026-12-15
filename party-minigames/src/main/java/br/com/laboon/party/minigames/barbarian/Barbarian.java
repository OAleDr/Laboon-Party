package br.com.laboon.party.minigames.barbarian;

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
 * Barbarian: todos com a classe Bárbaro (machado, armadura de malha) e duas habilidades com recarga: Fúria (força e
 * velocidade por alguns segundos) e Investida (salto para frente que derruba quem estiver perto ao aterrissar).
 * Combate com dano; o último vivo vence.
 */
public final class Barbarian implements Minigame {

    @Override
    public String id() {
        return "barbarian";
    }

    @Override
    public MinigameInfo info() {
        return new MinigameInfo("Barbarian", "Seja o último bárbaro de pé!",
                List.of("Machado na mão: botão direito ativa a Fúria.", "Pena: Investida para cima dos inimigos."),
                Material.IRON_AXE, 2, 16, 180, Ranking.SURVIVAL, true);
    }

    @Override
    public List<String> validate(ArenaSpec arena) {
        List<String> problems = new ArrayList<>();
        if (arena.spawnCount() < 2) problems.add("Barbarian precisa de pelo menos 2 spawns.");
        return problems;
    }

    @Override
    public MinigameRound createRound(RoundContext context) {
        return new BarbarianRound(context);
    }
}

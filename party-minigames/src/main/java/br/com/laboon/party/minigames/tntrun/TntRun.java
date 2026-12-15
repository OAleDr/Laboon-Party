package br.com.laboon.party.minigames.tntrun;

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
 * TNT Run: os blocos somem logo depois de pisados (areia, cascalho e o TNT embaixo). Várias camadas: quem cai de uma
 * vai para a de baixo; abaixo da última ({@code void-y}) está fora. Pulo duplo limitado (Espaço duas vezes no ar).
 */
public final class TntRun implements Minigame {

    @Override
    public String id() {
        return "tntrun";
    }

    @Override
    public MinigameInfo info() {
        return new MinigameInfo("TNT Run", "Não pare de correr!",
                List.of("O chão some depois que você pisa.", "Espaço duas vezes no ar: pulo duplo."),
                Material.TNT, 2, 16, 180, Ranking.SURVIVAL, true);
    }

    @Override
    public List<String> validate(ArenaSpec arena) {
        List<String> problems = new ArrayList<>();
        if (arena.spawnCount() < 2) problems.add("TNT Run precisa de pelo menos 2 spawns.");
        return problems;
    }

    @Override
    public MinigameRound createRound(RoundContext context) {
        return new TntRunRound(context);
    }
}

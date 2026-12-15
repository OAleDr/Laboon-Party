package br.com.laboon.party.minigames.sumo;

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
 * Sumo: todos numa plataforma pequena, só empurrões (sem dano). Quem cai (abaixo do {@code void-y} da arena) ou
 * encosta na água/lava (se {@code settings.liquid-eliminates}) está fora; o último em pé vence.
 */
public final class Sumo implements Minigame {

    public static final String ID = "sumo";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public MinigameInfo info() {
        return new MinigameInfo("Sumo", "Derrube todos da plataforma!",
                List.of("Empurre os adversários para fora.", "Quem cair está eliminado."),
                Material.SLIME_BALL, 2, 16, 120, Ranking.SURVIVAL, true);
    }

    @Override
    public Map<String, String> regions() {
        return Map.of("plataforma", "área da plataforma (opcional): sair dela por baixo elimina mesmo sem chegar ao void");
    }

    @Override
    public List<String> validate(ArenaSpec arena) {
        List<String> problems = new ArrayList<>();
        if (arena.spawnCount() < 2) problems.add("Sumo precisa de pelo menos 2 spawns na plataforma.");
        return problems;
    }

    @Override
    public MinigameRound createRound(RoundContext context) {
        return new SumoRound(context);
    }
}

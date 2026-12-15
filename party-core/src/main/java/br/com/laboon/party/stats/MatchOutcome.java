package br.com.laboon.party.stats;

import java.util.Map;
import java.util.UUID;

/**
 * O que uma partida deixou para um jogador (gravado uma vez).
 *
 * @param valid      vale estatísticas (fora de teste, jogadores e rodadas mínimos)
 * @param rewardable vale recompensas (válida e o jogador terminou a partida)
 * @param placement  colocação final (0 = saiu antes do fim)
 * @param add        estatísticas somadas, já com prefixo do minigame quando são de um minigame
 * @param max        maiores valores
 * @param min        recordes de tempo (menor é melhor)
 */
public record MatchOutcome(UUID player, String name, String matchId, boolean valid, boolean rewardable, int placement,
                           int points, int roundsPlayed, int roundWins, int kills, int eliminations,
                           Map<String, Long> add, Map<String, Long> max, Map<String, Long> min) {

    public boolean won() {
        return placement == 1;
    }
}

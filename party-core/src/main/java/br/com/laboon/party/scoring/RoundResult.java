package br.com.laboon.party.scoring;

import java.util.List;
import java.util.UUID;

/**
 * Resultado de uma rodada, já com colocação e pontos. {@code placement} 0 = saiu do servidor durante a rodada (sem
 * pontos).
 */
public record RoundResult(int round, String minigame, String arena, List<Entry> entries) {

    public record Entry(UUID player, String name, int placement, int points, int score) {
        public boolean left() {
            return placement == 0;
        }
    }

    public RoundResult {
        entries = List.copyOf(entries);
    }

    public List<Entry> winners() {
        return entries.stream().filter(e -> e.placement() == 1).toList();
    }
}

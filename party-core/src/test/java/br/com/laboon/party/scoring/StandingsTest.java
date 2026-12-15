package br.com.laboon.party.scoring;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StandingsTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();

    private static RoundResult.Entry e(UUID id, String name, int placement, int points) {
        return new RoundResult.Entry(id, name, placement, points, 0);
    }

    private Standings standings() {
        Standings s = new Standings(List.of(Tiebreaker.ROUND_WINS, Tiebreaker.BEST_PLACEMENTS, Tiebreaker.LAST_ROUND));
        s.add(a, "Ana");
        s.add(b, "Bia");
        s.add(c, "Caio");
        return s;
    }

    @Test
    void accumulatesPointsAndAppliesEachRoundOnce() {
        Standings s = standings();
        RoundResult r1 = new RoundResult(1, "sumo", "x", List.of(e(a, "Ana", 1, 10), e(b, "Bia", 2, 7), e(c, "Caio", 3, 5)));
        assertTrue(s.apply(r1));
        assertFalse(s.apply(r1), "a mesma rodada não pode contar duas vezes");
        assertEquals(10, s.points(a));
        assertEquals(7, s.points(b));
        assertTrue(s.applied(1));
        assertEquals(1, s.placementOf(a));
        assertEquals(3, s.placementOf(c));
    }

    @Test
    void playerWhoLeftGetsNothing() {
        Standings s = standings();
        s.apply(new RoundResult(1, "sumo", "x", List.of(e(a, "Ana", 1, 10), e(b, "Bia", 0, 0))));
        assertEquals(0, s.points(b));
        assertEquals(0, s.row(b).orElseThrow().roundsPlayed());
    }

    @Test
    void tieBrokenByRoundWins() {
        Standings s = standings();
        // Ana: 10 + 2 = 12 (1 vitória); Bia: 7 + 5 = 12 (0 vitórias)
        s.apply(new RoundResult(1, "sumo", "x", List.of(e(a, "Ana", 1, 10), e(b, "Bia", 2, 7))));
        s.apply(new RoundResult(2, "sumo", "x", List.of(e(b, "Bia", 3, 5), e(a, "Ana", 6, 2))));
        assertEquals(12, s.points(a));
        assertEquals(12, s.points(b));
        assertEquals(1, s.placementOf(a));
        assertEquals(2, s.placementOf(b));
    }

    @Test
    void tieBrokenByLastRoundWhenEverythingElseIsEqual() {
        Standings s = new Standings(List.of(Tiebreaker.LAST_ROUND));
        s.add(a, "Ana");
        s.add(b, "Bia");
        s.apply(new RoundResult(1, "sumo", "x", List.of(e(a, "Ana", 1, 10), e(b, "Bia", 2, 7))));
        s.apply(new RoundResult(2, "sumo", "x", List.of(e(b, "Bia", 1, 10), e(a, "Ana", 2, 7))));
        assertEquals(1, s.placementOf(b), "Bia foi melhor na última rodada");
        assertEquals(2, s.placementOf(a));
    }

    @Test
    void fullTieSharesPlacement() {
        Standings s = new Standings(List.of());
        s.add(a, "Ana");
        s.add(b, "Bia");
        s.add(c, "Caio");
        s.apply(new RoundResult(1, "sumo", "x", List.of(e(a, "Ana", 1, 10), e(b, "Bia", 1, 10), e(c, "Caio", 3, 5))));
        assertEquals(1, s.placementOf(a));
        assertEquals(1, s.placementOf(b));
        assertEquals(3, s.placementOf(c), "competição: 1, 1, 3");
    }

    @Test
    void removedPlayerLeavesTheRanking() {
        Standings s = standings();
        s.apply(new RoundResult(1, "sumo", "x", List.of(e(a, "Ana", 1, 10), e(b, "Bia", 2, 7))));
        s.remove(a);
        assertEquals(1, s.placementOf(b));
        assertEquals(0, s.placementOf(a));
    }
}

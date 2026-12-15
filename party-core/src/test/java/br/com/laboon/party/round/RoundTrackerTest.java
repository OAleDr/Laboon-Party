package br.com.laboon.party.round;

import br.com.laboon.party.api.Ranking;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoundTrackerTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();
    private final UUID d = UUID.randomUUID();

    private RoundTracker tracker(Ranking ranking) {
        RoundTracker t = new RoundTracker(ranking);
        t.add(a, "a");
        t.add(b, "b");
        t.add(c, "c");
        t.add(d, "d");
        return t;
    }

    @Test
    void survivalLastStandingWinsAndLaterEliminationIsBetter() {
        RoundTracker t = tracker(Ranking.SURVIVAL);
        t.eliminate(d, 10, 500);
        t.eliminate(c, 20, 1000);
        t.eliminate(b, 30, 1500);
        Map<UUID, Integer> p = t.placements();
        assertEquals(1, p.get(a));
        assertEquals(2, p.get(b));
        assertEquals(3, p.get(c));
        assertEquals(4, p.get(d));
    }

    @Test
    void survivalTimeUpAliveShareFirst() {
        RoundTracker t = tracker(Ranking.SURVIVAL);
        t.eliminate(d, 10, 500);
        Map<UUID, Integer> p = t.placements();
        assertEquals(1, p.get(a));
        assertEquals(1, p.get(b));
        assertEquals(1, p.get(c));
        assertEquals(4, p.get(d));
    }

    @Test
    void eliminationIsFinalAndCountedOnce() {
        RoundTracker t = tracker(Ranking.SURVIVAL);
        assertTrue(t.eliminate(a, 5, 100));
        assertFalse(t.eliminate(a, 9, 200), "evento duplicado não muda nada");
        assertFalse(t.complete(a, 9, 200));
        assertEquals(5, t.entry(a).orElseThrow().tick());
        assertEquals(3, t.aliveCount());
    }

    @Test
    void raceFinishersByArrivalThenProgress() {
        RoundTracker t = tracker(Ranking.RACE);
        t.complete(c, 100, 5000);
        t.complete(a, 120, 6000);
        t.setProgress(b, 0.8);
        t.setProgress(d, 0.3);
        Map<UUID, Integer> p = t.placements();
        assertEquals(1, p.get(c));
        assertEquals(2, p.get(a));
        assertEquals(3, p.get(b));
        assertEquals(4, p.get(d));
    }

    @Test
    void scoreRankingAndLeaver() {
        RoundTracker t = tracker(Ranking.SCORE);
        t.addScore(a, 30);
        t.addScore(b, 50);
        t.addScore(c, 30);
        t.leave(d);
        t.addScore(d, 999);
        Map<UUID, Integer> p = t.placements();
        assertEquals(1, p.get(b));
        assertEquals(2, p.get(a));
        assertEquals(2, p.get(c));
        assertEquals(0, p.get(d), "quem saiu fica sem colocação");
    }
}

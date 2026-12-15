package br.com.laboon.party.round;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MinigameSelectorTest {

    private static final List<MinigameSelector.Candidate> FOUR = List.of(new MinigameSelector.Candidate("sumo", 10),
            new MinigameSelector.Candidate("spleef", 10), new MinigameSelector.Candidate("mlg", 10),
            new MinigameSelector.Candidate("tntrun", 10));

    @Test
    void neverRepeatsInsideAMatchWhileThereAreOptions() {
        for (int seed = 0; seed < 50; seed++) {
            MinigameSelector s = new MinigameSelector(0);
            Random r = new Random(seed);
            List<String> played = new ArrayList<>();
            for (int i = 0; i < 4; i++) played.add(s.pick(FOUR, played, r).orElseThrow());
            assertEquals(4, new HashSet<>(played).size(), "4 rodadas, 4 minigames diferentes: " + played);
        }
    }

    @Test
    void afterAllPlayedAvoidsTheLastOne() {
        MinigameSelector s = new MinigameSelector(0);
        List<String> played = new ArrayList<>(List.of("sumo", "spleef", "mlg", "tntrun"));
        for (int seed = 0; seed < 50; seed++) {
            assertNotEquals("tntrun", s.pick(FOUR, played, new Random(seed)).orElseThrow());
        }
    }

    @Test
    void avoidsRecentBetweenMatches() {
        MinigameSelector s = new MinigameSelector(2);
        Random r = new Random(1);
        String first = s.pick(FOUR, List.of(), r).orElseThrow();
        String second = s.pick(FOUR, List.of(), r).orElseThrow();
        assertNotEquals(first, second);
        for (int i = 0; i < 20; i++) {
            MinigameSelector copy = new MinigameSelector(2);
            copy.pick(List.of(new MinigameSelector.Candidate(first, 1)), List.of(), r);
            copy.pick(List.of(new MinigameSelector.Candidate(second, 1)), List.of(), r);
            String next = copy.pick(FOUR, List.of(), r).orElseThrow();
            assertTrue(!next.equals(first) && !next.equals(second), "recentes evitados: " + next);
        }
    }

    @Test
    void zeroWeightNeverPickedAndEmptyGivesNothing() {
        MinigameSelector s = new MinigameSelector(0);
        List<MinigameSelector.Candidate> c = List.of(new MinigameSelector.Candidate("sumo", 0), new MinigameSelector.Candidate("mlg", 5));
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 30; i++) seen.add(s.pick(c, List.of(), new Random(i)).orElseThrow());
        assertEquals(Set.of("mlg"), seen);
        assertTrue(s.pick(List.of(), List.of(), new Random()).isEmpty());
    }
}

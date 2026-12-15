package br.com.laboon.party.game;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PartyPhaseTest {

    @Test
    void normalFlow() {
        assertTrue(PartyPhase.WAITING.canGo(PartyPhase.STARTING));
        assertTrue(PartyPhase.STARTING.canGo(PartyPhase.WAITING));
        assertTrue(PartyPhase.STARTING.canGo(PartyPhase.PREPARING));
        assertTrue(PartyPhase.PREPARING.canGo(PartyPhase.RUNNING));
        assertTrue(PartyPhase.RUNNING.canGo(PartyPhase.INTERMISSION));
        assertTrue(PartyPhase.INTERMISSION.canGo(PartyPhase.PREPARING));
        assertTrue(PartyPhase.INTERMISSION.canGo(PartyPhase.ENDING));
        assertTrue(PartyPhase.ENDING.canGo(PartyPhase.FINISHED));
    }

    @Test
    void cannotStartTwiceOrGoBack() {
        assertFalse(PartyPhase.RUNNING.canGo(PartyPhase.STARTING));
        assertFalse(PartyPhase.RUNNING.canGo(PartyPhase.WAITING));
        assertFalse(PartyPhase.ENDING.canGo(PartyPhase.PREPARING));
        assertFalse(PartyPhase.FINISHED.canGo(PartyPhase.WAITING));
        assertFalse(PartyPhase.CANCELLED.canGo(PartyPhase.PREPARING));
        assertFalse(PartyPhase.WAITING.canGo(PartyPhase.RUNNING));
    }

    @Test
    void anyLivePhaseCanBeCancelled() {
        for (PartyPhase p : PartyPhase.values()) {
            if (!p.terminal()) assertTrue(p.canGo(PartyPhase.CANCELLED), p.name());
        }
        assertTrue(PartyPhase.WAITING.lobby());
        assertTrue(PartyPhase.STARTING.lobby());
        assertTrue(PartyPhase.RUNNING.started());
        assertTrue(PartyPhase.FINISHED.terminal());
    }
}

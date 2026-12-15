package br.com.laboon.party.stats;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PartyLevelTest {

    @Test
    void comecaNoNivelUm() {
        assertEquals(1, PartyLevel.level(0));
        assertEquals(0, PartyLevel.into(0));
        assertEquals(150, PartyLevel.cost(1));
    }

    @Test
    void sobeAoCompletarOCusto() {
        assertEquals(1, PartyLevel.level(149));
        assertEquals(2, PartyLevel.level(150));
        assertEquals(0, PartyLevel.into(150));
        assertEquals(2, PartyLevel.level(150 + 199));
        assertEquals(3, PartyLevel.level(150 + 200));
    }

    @Test
    void paraNoMaximo() {
        assertEquals(PartyLevel.MAX, PartyLevel.level(Long.MAX_VALUE / 4));
        assertEquals(0, PartyLevel.into(Long.MAX_VALUE / 4));
        assertTrue(PartyLevel.bar(Long.MAX_VALUE / 4, 10).contains("||||||||||"));
    }

    @Test
    void xpNegativoContaComoZero() {
        assertEquals(1, PartyLevel.level(-50));
    }
}

package br.com.laboon.party.scoring;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ScoreTableTest {

    @Test
    void defaultTable() {
        ScoreTable t = ScoreTable.DEFAULT;
        assertEquals(10, t.points(1));
        assertEquals(7, t.points(2));
        assertEquals(5, t.points(3));
        assertEquals(4, t.points(4));
        assertEquals(3, t.points(5));
        assertEquals(2, t.points(6));
        assertEquals(1, t.points(7), "fora da tabela: participação");
        assertEquals(1, t.points(40));
        assertEquals(0, t.points(0), "saiu: nada");
    }

    @Test
    void parsesConfigAndReportsInvalidValues() {
        List<String> issues = new ArrayList<>();
        ScoreTable t = ScoreTable.of(List.of(20, "15", "x", -3), 2, issues);
        assertEquals(20, t.points(1));
        assertEquals(15, t.points(2));
        assertFalse(issues.isEmpty());
        assertEquals(2, t.points(99));
    }
}

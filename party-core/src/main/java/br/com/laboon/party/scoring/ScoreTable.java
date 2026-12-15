package br.com.laboon.party.scoring;

import java.util.ArrayList;
import java.util.List;

/**
 * Pontos por colocação numa rodada ({@code scoring.placements} do config: 10, 7, 5, 4, 3, 2) e a participação de quem
 * terminou a rodada fora da tabela. Quem saiu do servidor no meio da rodada não pontua.
 */
public record ScoreTable(List<Integer> placements, int participation) {

    public static final ScoreTable DEFAULT = new ScoreTable(List.of(10, 7, 5, 4, 3, 2), 1);

    public ScoreTable {
        placements = List.copyOf(placements);
        for (int p : placements) if (p < 0) throw new IllegalArgumentException("pontos negativos: " + placements);
        if (participation < 0) throw new IllegalArgumentException("participação negativa");
    }

    /** @param placement 1 = primeiro lugar */
    public int points(int placement) {
        if (placement < 1) return 0;
        return placement <= placements.size() ? placements.get(placement - 1) : participation;
    }

    /** Lê a lista do config; valores inválidos são ignorados e anotados em {@code issues}. */
    public static ScoreTable of(List<?> raw, int participation, List<String> issues) {
        List<Integer> out = new ArrayList<>();
        for (Object o : raw) {
            try {
                int v = Integer.parseInt(String.valueOf(o).trim());
                if (v < 0) throw new NumberFormatException();
                out.add(v);
            } catch (NumberFormatException e) {
                issues.add("scoring.placements: valor inválido " + o);
            }
        }
        if (out.isEmpty()) {
            issues.add("scoring.placements vazio: usando 10, 7, 5, 4, 3, 2");
            return new ScoreTable(DEFAULT.placements(), Math.max(0, participation));
        }
        return new ScoreTable(out, Math.max(0, participation));
    }
}

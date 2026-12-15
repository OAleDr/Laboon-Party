package br.com.laboon.party.scoring;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Pontuação acumulada da partida. Cada rodada entra uma única vez ({@link #apply}: aplicar de novo a mesma rodada não
 * muda nada), então eventos repetidos nunca duplicam pontos. A classificação final usa a soma de pontos e depois os
 * {@link Tiebreaker desempates}; quem continua empatado divide a colocação (1, 1, 3).
 */
public final class Standings {

    /** Linha da classificação. {@code placements[i]} = quantas vezes ficou em (i+1)º. */
    public static final class Row {
        private final UUID player;
        private String name;
        private int points;
        private int roundsPlayed;
        private final Map<Integer, Integer> placements = new HashMap<>();
        private final Map<Integer, Integer> byRound = new HashMap<>();

        Row(UUID player, String name) {
            this.player = player;
            this.name = name;
        }

        public UUID player() { return player; }
        public String name() { return name; }
        public int points() { return points; }
        public int roundsPlayed() { return roundsPlayed; }
        public int wins() { return placements.getOrDefault(1, 0); }
        public int timesAt(int placement) { return placements.getOrDefault(placement, 0); }
        /** Colocação na rodada (0 = não terminou a rodada). */
        public int placementIn(int round) { return byRound.getOrDefault(round, 0); }
    }

    /** Colocação final. */
    public record Ranked(int placement, Row row) {}

    private final Map<UUID, Row> rows = new LinkedHashMap<>();
    private final Set<Integer> applied = new HashSet<>();
    private final List<Tiebreaker> tiebreakers;

    public Standings(List<Tiebreaker> tiebreakers) {
        this.tiebreakers = List.copyOf(tiebreakers);
    }

    /** Entra na partida (aparece na classificação com 0 pontos). */
    public void add(UUID player, String name) {
        rows.computeIfAbsent(player, id -> new Row(id, name)).name = name;
    }

    /** Tira da classificação quem saiu da partida de vez. */
    public void remove(UUID player) {
        rows.remove(player);
    }

    public Optional<Row> row(UUID player) {
        return Optional.ofNullable(rows.get(player));
    }

    public int points(UUID player) {
        Row r = rows.get(player);
        return r == null ? 0 : r.points;
    }

    public boolean applied(int round) {
        return applied.contains(round);
    }

    /** @return {@code false} se a rodada já tinha sido aplicada (nada muda) */
    public boolean apply(RoundResult result) {
        if (!applied.add(result.round())) return false;
        for (RoundResult.Entry e : result.entries()) {
            Row row = rows.computeIfAbsent(e.player(), id -> new Row(id, e.name()));
            if (e.left()) continue;
            row.points += e.points();
            row.roundsPlayed++;
            row.placements.merge(e.placement(), 1, Integer::sum);
            row.byRound.put(result.round(), e.placement());
        }
        return true;
    }

    /** Classificação atual (parcial ou final), da melhor para a pior. */
    public List<Ranked> ranking() {
        Comparator<Row> order = comparator();
        List<Row> sorted = new ArrayList<>(rows.values());
        sorted.sort(order.thenComparing(Row::name, String.CASE_INSENSITIVE_ORDER));
        List<Ranked> out = new ArrayList<>(sorted.size());
        for (int i = 0; i < sorted.size(); i++) {
            int placement = i == 0 || order.compare(sorted.get(i - 1), sorted.get(i)) != 0 ? i + 1 : out.get(i - 1).placement();
            out.add(new Ranked(placement, sorted.get(i)));
        }
        return out;
    }

    public int placementOf(UUID player) {
        for (Ranked r : ranking()) if (r.row().player().equals(player)) return r.placement();
        return 0;
    }

    /** Menor primeiro = melhor. */
    Comparator<Row> comparator() {
        Comparator<Row> c = Comparator.comparingInt((Row r) -> r.points).reversed();
        for (Tiebreaker t : tiebreakers) {
            c = switch (t) {
                case ROUND_WINS -> c.thenComparing(Comparator.comparingInt(Row::wins).reversed());
                case BEST_PLACEMENTS -> c.thenComparing(Standings::comparePlacements);
                case LAST_ROUND -> c.thenComparing(Standings::compareLast);
            };
        }
        return c;
    }

    private static int comparePlacements(Row a, Row b) {
        int max = 0;
        for (int k : a.placements.keySet()) max = Math.max(max, k);
        for (int k : b.placements.keySet()) max = Math.max(max, k);
        for (int p = 1; p <= max; p++) {
            int diff = b.timesAt(p) - a.timesAt(p);
            if (diff != 0) return diff;
        }
        return 0;
    }

    /** Melhor colocação na última rodada que os dois terminaram; sem rodada em comum, empate. */
    private static int compareLast(Row a, Row b) {
        int round = -1;
        for (int r : a.byRound.keySet()) if (b.byRound.containsKey(r)) round = Math.max(round, r);
        if (round < 0) return 0;
        return Integer.compare(a.byRound.get(round), b.byRound.get(round));
    }

    public int size() {
        return rows.size();
    }
}

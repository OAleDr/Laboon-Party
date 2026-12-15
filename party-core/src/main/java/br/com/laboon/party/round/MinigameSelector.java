package br.com.laboon.party.round;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/**
 * Sorteio do próximo minigame: por peso, entre os que estão ligados, têm arena e aceitam a quantidade de jogadores.
 * Evita repetir na mesma partida e os últimos sorteados no servidor ({@code avoid-recent}); se não houver opção
 * assim, relaxa primeiro os recentes, depois a repetição (nunca o mesmo da rodada anterior, se houver outro).
 */
public final class MinigameSelector {

    /** Um minigame que pode ser sorteado agora. */
    public record Candidate(String id, int weight) {
        public Candidate {
            if (weight < 0) throw new IllegalArgumentException("peso negativo");
        }
    }

    private final Deque<String> recent = new ArrayDeque<>();
    private final int avoidRecent;

    public MinigameSelector(int avoidRecent) {
        this.avoidRecent = Math.max(0, avoidRecent);
    }

    /**
     * @param played   já jogados nesta partida (na ordem)
     * @param candidates os que podem ser jogados agora
     */
    public synchronized Optional<String> pick(Collection<Candidate> candidates, List<String> played, Random random) {
        List<Candidate> usable = candidates.stream().filter(c -> c.weight() > 0).toList();
        if (usable.isEmpty()) return Optional.empty();
        String last = played.isEmpty() ? null : played.getLast();
        Set<String> playedSet = Set.copyOf(played);
        List<Candidate> fresh = usable.stream().filter(c -> !playedSet.contains(c.id()) && !recent.contains(c.id())).toList();
        if (fresh.isEmpty()) fresh = usable.stream().filter(c -> !playedSet.contains(c.id())).toList();
        if (fresh.isEmpty()) fresh = usable.stream().filter(c -> !c.id().equals(last)).toList();
        if (fresh.isEmpty()) fresh = usable;
        String chosen = weighted(fresh, random);
        remember(chosen);
        return Optional.of(chosen);
    }

    private static String weighted(List<Candidate> options, Random random) {
        long total = 0;
        for (Candidate c : options) total += c.weight();
        long roll = (long) (random.nextDouble() * total);
        for (Candidate c : options) {
            roll -= c.weight();
            if (roll < 0) return c.id();
        }
        return options.getLast().id();
    }

    private void remember(String id) {
        if (avoidRecent == 0) return;
        recent.remove(id);
        recent.addLast(id);
        while (recent.size() > avoidRecent) recent.removeFirst();
    }

    public synchronized List<String> recent() {
        return new ArrayList<>(recent);
    }
}

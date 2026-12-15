package br.com.laboon.party.round;

import br.com.laboon.party.api.Ranking;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Quem está vivo, quem caiu e quando, quem concluiu e em quanto tempo, pontos e progresso de uma rodada, e a
 * colocação que sai disso ({@link #placements()}). Puro, sem Bukkit: o tempo vem de fora (tick do servidor), então
 * quem cai no mesmo tick empata.
 */
public final class RoundTracker {

    public enum Status { ALIVE, ELIMINATED, COMPLETED, LEFT }

    public static final class Entry {
        private final UUID id;
        private final String name;
        private Status status = Status.ALIVE;
        private long tick;
        private long millis;
        private int score;
        private double progress;

        Entry(UUID id, String name) {
            this.id = id;
            this.name = name;
        }

        public UUID id() { return id; }
        public String name() { return name; }
        public Status status() { return status; }
        /** Tick em que caiu ou concluiu. */
        public long tick() { return tick; }
        /** Milissegundos desde o início da rodada em que caiu ou concluiu. */
        public long millis() { return millis; }
        public int score() { return score; }
        public double progress() { return progress; }
    }

    private final Ranking ranking;
    private final Map<UUID, Entry> entries = new LinkedHashMap<>();

    public RoundTracker(Ranking ranking) {
        this.ranking = ranking;
    }

    public Ranking ranking() {
        return ranking;
    }

    public void add(UUID id, String name) {
        entries.putIfAbsent(id, new Entry(id, name));
    }

    public Optional<Entry> entry(UUID id) {
        return Optional.ofNullable(entries.get(id));
    }

    public Collection<Entry> entries() {
        return List.copyOf(entries.values());
    }

    public boolean isAlive(UUID id) {
        Entry e = entries.get(id);
        return e != null && e.status == Status.ALIVE;
    }

    public List<UUID> alive() {
        return entries.values().stream().filter(e -> e.status == Status.ALIVE).map(Entry::id).toList();
    }

    public int aliveCount() {
        int n = 0;
        for (Entry e : entries.values()) if (e.status == Status.ALIVE) n++;
        return n;
    }

    public int size() {
        return entries.size();
    }

    /** @return {@code false} se não estava vivo (eliminação repetida não conta) */
    public boolean eliminate(UUID id, long tick, long millis) {
        return finish(id, Status.ELIMINATED, tick, millis);
    }

    /** @return {@code false} se não estava vivo */
    public boolean complete(UUID id, long tick, long millis) {
        return finish(id, Status.COMPLETED, tick, millis);
    }

    /** Saiu do servidor: fica sem colocação (0 pontos), mesmo se já tinha concluído. */
    public void leave(UUID id) {
        Entry e = entries.get(id);
        if (e != null) e.status = Status.LEFT;
    }

    private boolean finish(UUID id, Status status, long tick, long millis) {
        Entry e = entries.get(id);
        if (e == null || e.status != Status.ALIVE) return false;
        e.status = status;
        e.tick = tick;
        e.millis = Math.max(0, millis);
        return true;
    }

    public void addScore(UUID id, int amount) {
        Entry e = entries.get(id);
        if (e != null && e.status != Status.LEFT) e.score += amount;
    }

    public int score(UUID id) {
        Entry e = entries.get(id);
        return e == null ? 0 : e.score;
    }

    public void setProgress(UUID id, double progress) {
        Entry e = entries.get(id);
        if (e != null && e.status == Status.ALIVE && Double.isFinite(progress)) e.progress = progress;
    }

    /**
     * Colocação de cada jogador (1 = primeiro; empates dividem a posição: 1, 1, 3). Quem saiu fica com 0.
     * <ul>
     *   <li>SURVIVAL: vivos no fim empatam em 1º; depois quem caiu por último.</li>
     *   <li>RACE: quem concluiu, pela ordem de chegada; depois quem não concluiu, pelo progresso; por último os
     *   eliminados (progresso, depois quem caiu por último).</li>
     *   <li>SCORE: mais pontos.</li>
     * </ul>
     */
    public Map<UUID, Integer> placements() {
        Comparator<Entry> order = comparator();
        List<Entry> ranked = new ArrayList<>();
        Map<UUID, Integer> out = new LinkedHashMap<>();
        for (Entry e : entries.values()) {
            if (e.status == Status.LEFT) out.put(e.id, 0);
            else ranked.add(e);
        }
        ranked.sort(order);
        int previous = 0;
        for (int i = 0; i < ranked.size(); i++) {
            int placement = i == 0 || order.compare(ranked.get(i - 1), ranked.get(i)) != 0 ? i + 1 : previous;
            out.put(ranked.get(i).id, placement);
            previous = placement;
        }
        return out;
    }

    /** Menor primeiro = melhor. */
    Comparator<Entry> comparator() {
        return switch (ranking) {
            case SURVIVAL -> Comparator.comparingInt((Entry e) -> e.status == Status.ELIMINATED ? 1 : 0)
                    .thenComparing(Comparator.comparingLong((Entry e) -> e.status == Status.ELIMINATED ? e.tick : Long.MAX_VALUE).reversed());
            case RACE -> Comparator.comparingInt((Entry e) -> switch (e.status) {
                        case COMPLETED -> 0;
                        case ALIVE -> 1;
                        default -> 2;
                    })
                    .thenComparingLong(e -> e.status == Status.COMPLETED ? e.tick : 0)
                    .thenComparing(Comparator.comparingDouble((Entry e) -> e.status == Status.COMPLETED ? 0 : e.progress).reversed())
                    .thenComparing(Comparator.comparingLong((Entry e) -> e.status == Status.ELIMINATED ? e.tick : 0).reversed());
            case SCORE -> Comparator.comparingInt((Entry e) -> e.score).reversed();
        };
    }
}

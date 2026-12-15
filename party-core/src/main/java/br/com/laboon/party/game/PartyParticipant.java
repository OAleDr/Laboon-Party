package br.com.laboon.party.game;

import br.com.laboon.game.player.GamePlayer;
import br.com.laboon.game.player.SimpleGamePlayer;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Jogador numa sala: o {@link GamePlayer} do Laboon-Game (estado, reconexão) e os números do Party acumulados nas
 * rodadas para as estatísticas (gravadas uma vez, no fim).
 */
public final class PartyParticipant {

    private final UUID id;
    private final String name;
    private final GamePlayer player;
    private final PlayerSnapshot snapshot;
    private final Map<String, Long> statsAdd = new HashMap<>();
    private final Map<String, Long> statsMax = new HashMap<>();
    private final Map<String, Long> records = new HashMap<>();
    private long joinedAtMillis = System.currentTimeMillis();
    private boolean recorded;
    private boolean spectating;
    private int kills;
    private int eliminations;
    private int roundsPlayed;

    public PartyParticipant(Player p, PlayerSnapshot snapshot) {
        this.id = p.getUniqueId();
        this.name = p.getName();
        this.player = new SimpleGamePlayer(id, name, p);
        this.snapshot = snapshot;
    }

    public UUID id() { return id; }
    public String name() { return name; }
    public GamePlayer laboon() { return player; }
    public PlayerSnapshot snapshot() { return snapshot; }
    public long joinedAtMillis() { return joinedAtMillis; }
    public void joinedAtMillis(long millis) { this.joinedAtMillis = millis; }
    public boolean recorded() { return recorded; }
    public void recorded(boolean recorded) { this.recorded = recorded; }
    /** Assistindo a rodada atual (eliminado, concluiu, voltou no meio da rodada). */
    public boolean spectating() { return spectating; }
    public void spectating(boolean spectating) { this.spectating = spectating; }
    public int kills() { return kills; }
    public int eliminations() { return eliminations; }
    public int roundsPlayed() { return roundsPlayed; }

    public void addKills(int amount) { kills += amount; }
    public void addElimination() { eliminations++; }
    public void addRound() { roundsPlayed++; }

    public void add(String key, long amount) {
        if (amount != 0) statsAdd.merge(key, amount, Long::sum);
    }

    public void max(String key, long value) {
        statsMax.merge(key, value, Math::max);
    }

    public void record(String key, long millis) {
        if (millis > 0) records.merge(key, millis, Math::min);
    }

    public Map<String, Long> statsAdd() { return Map.copyOf(statsAdd); }
    public Map<String, Long> statsMax() { return Map.copyOf(statsMax); }
    public Map<String, Long> records() { return Map.copyOf(records); }
}

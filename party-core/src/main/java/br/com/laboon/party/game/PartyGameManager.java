package br.com.laboon.party.game;

import br.com.laboon.game.Game;
import br.com.laboon.game.GameContext;
import br.com.laboon.game.GameManager;
import br.com.laboon.game.GameState;
import br.com.laboon.game.event.CountdownTickEvent;
import br.com.laboon.game.event.EventPriority;
import br.com.laboon.game.event.GameEvent;
import br.com.laboon.game.event.GameStateChangeEvent;
import br.com.laboon.game.event.PlayerLeaveGameEvent;
import br.com.laboon.game.event.Subscription;
import br.com.laboon.game.match.JoinResult;
import br.com.laboon.game.match.Match;
import br.com.laboon.game.player.GamePlayer;
import br.com.laboon.party.arena.PartyArena;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Level;

/**
 * Partidas do Party sobre o {@link GameManager} do Laboon-Game (como os outros minigames): cada sala do RoomManager
 * ganha o seu {@link PartyGame}, e os eventos do barramento (um só para todas as salas) vão para o dono da partida.
 */
public final class PartyGameManager implements AutoCloseable {

    public static final String MODE = "party";

    private final PartyServices services;
    private final GameContext context;
    private final GameManager laboon;
    private final Map<String, PartyGame> byRoom = new LinkedHashMap<>();
    private final Map<Match, PartyGame> byMatch = new IdentityHashMap<>();
    private final List<Subscription> subscriptions = new ArrayList<>();

    public PartyGameManager(PartyServices services, GameContext context) {
        this.services = services;
        this.context = context;
        this.laboon = new GameManager(context);
        subscribe(GameStateChangeEvent.class, e -> game(e.match()).ifPresent(g -> {
            g.onLaboonState(e.from(), e.to());
            if (e.to() == GameState.ENDED) remove(g);
        }));
        subscribe(CountdownTickEvent.class, e -> game(e.match()).ifPresent(g -> g.onCountdownTick(e.secondsRemaining())));
        subscribe(PlayerLeaveGameEvent.class, e -> game(e.match()).ifPresent(g -> g.onLaboonLeave(e.player().getUniqueId())));
    }

    private <E extends GameEvent> void subscribe(Class<E> type, Consumer<E> handler) {
        subscriptions.add(context.eventBus().subscribe(type, EventPriority.NORMAL, e -> {
            try {
                handler.accept(e);
            } catch (RuntimeException ex) {
                services.plugin().getLogger().log(Level.SEVERE, "Erro tratando " + type.getSimpleName(), ex);
            }
        }));
    }

    public GameManager laboon() {
        return laboon;
    }

    /** Registra o modo no Laboon-Game; o vencedor é decidido pela partida da sala. */
    public void registerMode() {
        var m = services.config().get().match();
        laboon.registerMode(MODE, PartyGameMode.settings(m), arena -> {
            var current = services.config().get().match();
            return new PartyGameMode(PartyGameMode.settings(current), current.rejoinSeconds() > 0)
                    .decideWith(match -> game(match).flatMap(PartyGame::decide));
        });
    }

    public synchronized PartyGame attach(Game game, String roomId, PartyArena hub, Function<GamePlayer, JoinResult> joiner) {
        PartyGame existing = byMatch.get(game.getMatch());
        if (existing != null) return existing;
        PartyGame created = new PartyGame(services, roomId, roomNumber(roomId), hub, game, joiner);
        byRoom.put(roomId, created);
        byMatch.put(game.getMatch(), created);
        return created;
    }

    static int roomNumber(String roomId) {
        int i = roomId.length();
        while (i > 0 && Character.isDigit(roomId.charAt(i - 1))) i--;
        try {
            return i == roomId.length() ? Math.floorMod(roomId.hashCode(), 1000) : Integer.parseInt(roomId.substring(i));
        } catch (NumberFormatException e) {
            return Math.floorMod(roomId.hashCode(), 1000);
        }
    }

    private synchronized Optional<PartyGame> game(Match match) {
        return Optional.ofNullable(byMatch.get(match));
    }

    public synchronized Optional<PartyGame> byRoom(String roomId) {
        return Optional.ofNullable(byRoom.get(roomId));
    }

    public synchronized Collection<PartyGame> games() {
        return List.copyOf(byRoom.values());
    }

    public Optional<PartyGame> gameOf(UUID player) {
        return services.index().gameOf(player);
    }

    /** Descarta a sala: jogadores restaurados; o RoomManager devolve o mundo do hub em seguida. */
    public synchronized void remove(PartyGame game) {
        try {
            game.dispose();
        } catch (RuntimeException e) {
            services.plugin().getLogger().log(Level.SEVERE, "Erro ao encerrar " + game.roomId(), e);
        } finally {
            byRoom.values().removeIf(g -> g == game);
            byMatch.values().removeIf(g -> g == game);
        }
    }

    /** Desligamento, parte 1: devolve os jogadores e para de ouvir o barramento. */
    public synchronized void disposeAll() {
        for (PartyGame g : List.copyOf(byRoom.values())) remove(g);
        subscriptions.forEach(Subscription::unsubscribe);
        subscriptions.clear();
    }

    @Override
    public synchronized void close() {
        disposeAll();
        laboon.close();
    }
}

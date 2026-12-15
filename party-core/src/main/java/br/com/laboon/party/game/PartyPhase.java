package br.com.laboon.party.game;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Fases de uma partida do Party. As transições permitidas são fixas ({@link #canGo}); qualquer outra é recusada,
 * então uma partida não começa duas vezes e uma rodada encerrada não volta a rodar.
 * <pre>
 * WAITING ⇄ STARTING → PREPARING → RUNNING → INTERMISSION → PREPARING ... → ENDING → FINISHED
 *                  (qualquer fase não terminal) → CANCELLED
 * </pre>
 * INTERMISSION é o intervalo entre rodadas (resultado da rodada e classificação parcial, no hub).
 */
public enum PartyPhase {
    WAITING, STARTING, PREPARING, RUNNING, INTERMISSION, ENDING, FINISHED, CANCELLED;

    private static final Map<PartyPhase, Set<PartyPhase>> NEXT = Map.of(
            WAITING, EnumSet.of(STARTING, PREPARING, CANCELLED),
            STARTING, EnumSet.of(WAITING, PREPARING, CANCELLED),
            PREPARING, EnumSet.of(RUNNING, INTERMISSION, ENDING, CANCELLED),
            RUNNING, EnumSet.of(INTERMISSION, ENDING, CANCELLED),
            INTERMISSION, EnumSet.of(PREPARING, ENDING, CANCELLED),
            ENDING, EnumSet.of(FINISHED, CANCELLED),
            FINISHED, EnumSet.noneOf(PartyPhase.class),
            CANCELLED, EnumSet.noneOf(PartyPhase.class));

    public boolean canGo(PartyPhase next) {
        return NEXT.get(this).contains(next);
    }

    /** Ainda aceita entradas (espera e contagem). */
    public boolean lobby() {
        return this == WAITING || this == STARTING;
    }

    /** A partida começou (do primeiro sorteio ao fim). */
    public boolean started() {
        return !lobby();
    }

    public boolean terminal() {
        return this == FINISHED || this == CANCELLED;
    }
}

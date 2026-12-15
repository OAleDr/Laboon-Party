package br.com.laboon.party.game;

public enum JoinOutcome {
    JOINED, FULL, NOT_JOINABLE, ALREADY_IN_GAME, CANCELLED, NO_ROOM;

    public boolean success() {
        return this == JOINED;
    }
}

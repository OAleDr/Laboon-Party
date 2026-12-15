package br.com.laboon.party.api;

/** Tarefa criada pelo {@link RoundContext}: cancelada sozinha no fim da rodada. */
public interface RoundTask {

    void cancel();

    boolean cancelled();
}

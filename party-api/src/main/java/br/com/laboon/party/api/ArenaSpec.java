package br.com.laboon.party.api;

import java.util.Optional;

/**
 * Os dados de uma arena sem o mundo (o que o editor grava): serve para o minigame conferir, antes de publicar, se a
 * arena tem o que ele precisa ({@link Minigame#validate}).
 */
public interface ArenaSpec {

    String id();

    String name();

    /** Id do minigame da arena. */
    String minigame();

    int spawnCount();

    /** Quantos pontos com esse nome (checkpoints, alvos, assentos...). */
    int markerCount(String name);

    /** Quantas caixas com esse nome (chegada, chão, obstáculos...). */
    int regionCount(String name);

    boolean hasBounds();

    Optional<String> setting(String key);
}

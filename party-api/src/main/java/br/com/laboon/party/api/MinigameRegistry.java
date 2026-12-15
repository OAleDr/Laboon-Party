package br.com.laboon.party.api;

import java.util.Collection;
import java.util.Optional;

/** Catálogo dos minigames. Registrar um minigame novo é uma linha: {@code registry.register(new MeuJogo())}. */
public interface MinigameRegistry {

    /** @throws IllegalArgumentException se o id já existe ou não é válido ({@code [a-z0-9_-]+}) */
    void register(Minigame minigame);

    Optional<Minigame> find(String id);

    Collection<Minigame> all();
}

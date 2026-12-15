package br.com.laboon.party.minigames;

import br.com.laboon.party.api.MinigameRegistry;
import br.com.laboon.party.minigames.sumo.Sumo;

/** Minigames que vêm com o Party. Cada um é independente; para adicionar um novo basta registrá-lo aqui. */
public final class Minigames {

    private Minigames() {
    }

    public static void registerAll(MinigameRegistry registry) {
        registry.register(new Sumo());
    }
}

package br.com.laboon.party.minigame;

import br.com.laboon.party.api.Minigame;
import br.com.laboon.party.api.MinigameRegistry;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Registro em memória, na ordem de registro. */
public final class SimpleMinigameRegistry implements MinigameRegistry {

    private final Map<String, Minigame> byId = new LinkedHashMap<>();

    @Override
    public synchronized void register(Minigame minigame) {
        String id = minigame.id();
        if (id == null || !id.matches("[a-z0-9_-]{2,32}")) throw new IllegalArgumentException("id de minigame inválido: " + id);
        if (id.equals("hub")) throw new IllegalArgumentException("'hub' é reservado para o hub de espera");
        if (byId.containsKey(id)) throw new IllegalArgumentException("minigame já registrado: " + id);
        byId.put(id, minigame);
    }

    @Override
    public synchronized Optional<Minigame> find(String id) {
        return id == null ? Optional.empty() : Optional.ofNullable(byId.get(id.toLowerCase(Locale.ROOT)));
    }

    @Override
    public synchronized Collection<Minigame> all() {
        return List.copyOf(byId.values());
    }
}

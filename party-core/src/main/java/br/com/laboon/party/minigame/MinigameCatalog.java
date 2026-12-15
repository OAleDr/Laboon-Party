package br.com.laboon.party.minigame;

import br.com.laboon.party.api.Minigame;
import br.com.laboon.party.api.MinigameRegistry;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Minigames registrados e as configurações atuais de cada um (trocadas no /party reload). */
public final class MinigameCatalog {

    private final MinigameRegistry registry;
    private volatile Map<String, MinigameSettings> settings = Map.of();
    private final Map<String, Boolean> runtimeDisabled = new ConcurrentHashMap<>();

    public MinigameCatalog(MinigameRegistry registry) {
        this.registry = registry;
    }

    public MinigameRegistry registry() {
        return registry;
    }

    public void settings(Map<String, MinigameSettings> settings) {
        this.settings = Map.copyOf(settings);
    }

    public Optional<Minigame> find(String id) {
        return registry.find(id);
    }

    public Collection<Minigame> all() {
        return registry.all();
    }

    public MinigameSettings settings(Minigame minigame) {
        MinigameSettings s = settings.get(minigame.id());
        return s != null ? s : MinigameSettings.load(minigame, null, new java.util.ArrayList<>());
    }

    /** Ligado no yml e não desligado por comando ({@code /party jogo desligar}, até o próximo reinício). */
    public boolean enabled(Minigame minigame) {
        return settings(minigame).enabled() && !runtimeDisabled.getOrDefault(minigame.id(), false);
    }

    public void setRuntimeEnabled(String id, boolean enabled) {
        if (enabled) runtimeDisabled.remove(id);
        else runtimeDisabled.put(id, true);
    }

    public List<Minigame> enabled() {
        return registry.all().stream().filter(this::enabled).toList();
    }
}

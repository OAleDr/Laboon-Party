package br.com.laboon.party.minigame;

import br.com.laboon.party.api.Minigame;
import br.com.laboon.party.api.MinigameInfo;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

import java.util.List;

/**
 * {@code minigames/<id>.yml}: ligado, peso no sorteio, textos e limites (sobrescrevem os do minigame), a seção
 * {@code settings} (regras próprias, lidas pelo minigame) e {@code messages}.
 */
public record MinigameSettings(boolean enabled, int weight, MinigameInfo info, ConfigurationSection settings,
                               ConfigurationSection messages) {

    public static MinigameSettings load(Minigame minigame, ConfigurationSection y, List<String> issues) {
        MinigameInfo base = minigame.info();
        if (y == null) return new MinigameSettings(true, 10, base, new MemoryConfiguration(), new MemoryConfiguration());
        String id = minigame.id();
        int weight = y.getInt("weight", 10);
        if (weight < 0) {
            issues.add(id + ".yml: weight negativo (usando 0)");
            weight = 0;
        }
        MinigameInfo info = base;
        try {
            info = base.withTexts(y.getString("name", base.name()), y.getString("objective", base.objective()),
                    y.isList("description") ? y.getStringList("description") : base.description());
            info = info.withLimits(y.getInt("players.min", base.minPlayers()), y.getInt("players.max", base.maxPlayers()),
                    y.getInt("time-limit", base.timeLimitSeconds()));
        } catch (IllegalArgumentException e) {
            issues.add(id + ".yml: " + e.getMessage() + " (usando os padrões do minigame)");
            info = base;
        }
        ConfigurationSection settings = y.getConfigurationSection("settings");
        ConfigurationSection messages = y.getConfigurationSection("messages");
        return new MinigameSettings(y.getBoolean("enabled", true), weight, info,
                settings == null ? new MemoryConfiguration() : settings, messages == null ? new MemoryConfiguration() : messages);
    }
}

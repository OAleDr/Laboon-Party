package br.com.laboon.party.hud;

import org.bukkit.configuration.ConfigurationSection;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** scoreboard.yml: título e linhas por etapa (MiniMessage com placeholders). */
public record ScoreboardConfig(String title, Map<Stage, List<String>> lines) {

    public enum Stage { WAITING, STARTING, ROUND, RESULTS }

    public static ScoreboardConfig load(ConfigurationSection s, List<String> issues) {
        Map<Stage, List<String>> lines = new EnumMap<>(Stage.class);
        for (Stage stage : Stage.values()) {
            List<String> l = s == null ? List.of() : s.getStringList("lines." + stage.name().toLowerCase(Locale.ROOT));
            if (l.size() > 15) {
                issues.add("scoreboard.yml: " + stage + " com mais de 15 linhas (cortado)");
                l = l.subList(0, 15);
            }
            if (l.isEmpty()) issues.add("scoreboard.yml: etapa " + stage.name().toLowerCase(Locale.ROOT) + " sem linhas");
            lines.put(stage, List.copyOf(l));
        }
        return new ScoreboardConfig(s == null ? "<aqua><bold>LABOON PARTY" : s.getString("title", "<aqua><bold>LABOON PARTY"), lines);
    }
}

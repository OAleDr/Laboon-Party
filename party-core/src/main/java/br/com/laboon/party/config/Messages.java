package br.com.laboon.party.config;

import br.com.laboon.party.util.Text;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.time.Duration;
import java.util.Collection;
import java.util.List;

/**
 * messages.yml: todas as mensagens em MiniMessage com placeholders {@code <chave>}. Chave ausente aparece como a
 * própria chave (fácil de achar e corrigir).
 */
public final class Messages {

    private final ConfigurationSection yaml;
    private final String prefix;

    public Messages(ConfigurationSection yaml) {
        this(yaml, yaml == null ? "" : yaml.getString("prefix", ""));
    }

    /** Mensagens de um minigame ({@code messages} do yml dele) com o prefixo do Party. */
    public Messages(ConfigurationSection yaml, String prefix) {
        this.yaml = yaml == null ? new YamlConfiguration() : yaml;
        this.prefix = prefix == null ? "" : prefix;
    }

    public String prefix() {
        return prefix;
    }

    /**
     * Texto da chave; sem a chave no arquivo usa o padrão do jar (os {@code defaults} do yaml) e, sem padrão, a própria
     * chave. Não passar o padrão em {@code getString(key, def)}: ele substituiria o do jar.
     */
    public String raw(String key) {
        String text = yaml.getString(key);
        return text == null ? key : text;
    }

    private String rawOrEmpty(String key) {
        String text = yaml.getString(key);
        return text == null ? "" : text;
    }

    public List<String> list(String key) {
        return yaml.getStringList(key);
    }

    public boolean has(String key) {
        return yaml.contains(key);
    }

    public Component get(String key, String... placeholders) {
        return Text.parse(raw(key), placeholders);
    }

    public void send(Audience to, String key, String... placeholders) {
        String text = raw(key);
        if (text.isEmpty()) return;
        to.sendMessage(Text.parse(prefix + text, placeholders));
    }

    public void broadcast(Collection<? extends Audience> to, String key, String... placeholders) {
        String text = raw(key);
        if (text.isEmpty()) return;
        Component c = Text.parse(prefix + text, placeholders);
        to.forEach(a -> a.sendMessage(c));
    }

    /** Título {@code <key>.title} / {@code <key>.subtitle}. */
    public void title(Audience to, String key, int fadeIn, int stay, int fadeOut, String... placeholders) {
        Title t = Title.title(Text.parse(rawOrEmpty(key + ".title"), placeholders),
                Text.parse(rawOrEmpty(key + ".subtitle"), placeholders),
                Title.Times.times(Duration.ofMillis(fadeIn * 50L), Duration.ofMillis(stay * 50L), Duration.ofMillis(fadeOut * 50L)));
        to.showTitle(t);
    }

    public void actionBar(Audience to, String key, String... placeholders) {
        to.sendActionBar(get(key, placeholders));
    }
}

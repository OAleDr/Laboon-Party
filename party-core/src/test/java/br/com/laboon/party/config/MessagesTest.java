package br.com.laboon.party.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Arquivo antigo no servidor (sem as chaves novas) usa o texto padrão do jar. */
class MessagesTest {

    @Test
    void missingKeyFallsBackToJarDefault() throws Exception {
        YamlConfiguration file = new YamlConfiguration();
        file.loadFromString("messages:\n  old: \"velha\"\n");
        YamlConfiguration jar = new YamlConfiguration();
        jar.loadFromString("messages:\n  old: \"padrão\"\n  new: \"nova\"\n  t:\n    title: \"T\"\n");
        file.setDefaults(jar);
        Messages m = new Messages(file.getConfigurationSection("messages"), "");
        assertEquals("velha", m.raw("old"));
        assertEquals("nova", m.raw("new"));
        assertEquals("sem.chave", m.raw("sem.chave"));
    }
}

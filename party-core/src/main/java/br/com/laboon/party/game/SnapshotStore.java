package br.com.laboon.party.game;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Cópia em disco do estado de quem está numa sala ({@code snapshots/<uuid>.yml}): gravada ao entrar, apagada ao
 * devolver. Sobrou arquivo no login = o servidor caiu com o jogador numa partida, e o estado é devolvido.
 */
public final class SnapshotStore {

    private final Path folder;
    private final Logger logger;

    public SnapshotStore(Path folder, Logger logger) {
        this.folder = folder;
        this.logger = logger;
    }

    private Path file(UUID player) {
        return folder.resolve(player + ".yml");
    }

    public void save(UUID player, PlayerSnapshot snapshot) {
        try {
            YamlConfiguration y = new YamlConfiguration();
            snapshot.write(y);
            Files.createDirectories(folder);
            Path tmp = folder.resolve(player + ".yml.tmp");
            Files.writeString(tmp, y.saveToString(), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file(player), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file(player), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException e) {
            logger.log(Level.WARNING, "Não foi possível guardar o estado de " + player, e);
        }
    }

    public void delete(UUID player) {
        try {
            Files.deleteIfExists(file(player));
        } catch (IOException e) {
            logger.warning("Não foi possível apagar o estado guardado de " + player + ": " + e.getMessage());
        }
    }

    /** Lê e apaga o estado que sobrou de um crash. */
    public Optional<PlayerSnapshot> take(UUID player) {
        Path f = file(player);
        if (!Files.isRegularFile(f)) return Optional.empty();
        try {
            YamlConfiguration y = new YamlConfiguration();
            y.loadFromString(Files.readString(f, StandardCharsets.UTF_8));
            return Optional.of(PlayerSnapshot.read(y));
        } catch (IOException | InvalidConfigurationException | RuntimeException e) {
            logger.log(Level.WARNING, "Estado guardado de " + player + " ilegível (ignorado)", e);
            return Optional.empty();
        } finally {
            delete(player);
        }
    }
}

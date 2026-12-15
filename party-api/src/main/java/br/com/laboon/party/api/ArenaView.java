package br.com.laboon.party.api;

import org.bukkit.Location;
import org.bukkit.World;

import java.util.List;
import java.util.Optional;

/**
 * A arena de uma rodada, já no mundo da rodada (uma cópia nova do mapa, descartada no fim: o que o minigame quebrar
 * ou colocar não volta para a próxima partida). Pontos e caixas vêm do editor ({@code /party arena}).
 */
public interface ArenaView extends ArenaSpec {

    World world();

    /** Spawns dos jogadores, na ordem do editor. */
    List<Location> spawns();

    /** Spawn {@code index} (dá a volta quando há mais jogadores que spawns). */
    default Location spawn(int index) {
        List<Location> s = spawns();
        if (s.isEmpty()) return spectator();
        return s.get(Math.floorMod(index, s.size())).clone();
    }

    /** Onde os eliminados assistem. */
    Location spectator();

    List<Location> markers(String name);

    List<Box> regions(String name);

    Optional<Box> bounds();

    /** Abaixo desta altura o jogador "caiu" ({@link MinigameRound#onVoid}). */
    double voidY();

    default int intSetting(String key, int fallback) {
        try {
            return setting(key).map(String::trim).map(Integer::parseInt).orElse(fallback);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    default double doubleSetting(String key, double fallback) {
        try {
            return setting(key).map(String::trim).map(Double::parseDouble).orElse(fallback);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}

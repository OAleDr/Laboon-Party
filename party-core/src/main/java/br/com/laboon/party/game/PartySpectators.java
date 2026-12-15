package br.com.laboon.party.game;

import br.com.laboon.bukkit.game.spectator.SpectatorHost;
import br.com.laboon.bukkit.game.spectator.SpectatorKit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.function.BiConsumer;

/**
 * Espectador do Party ({@link SpectatorKit} do Laboon): quem cai ou conclui uma rodada assiste voando, segue quem
 * ainda está na rodada e pode voltar ao lobby; na próxima rodada volta a jogar. Sem o kit (testes), modo SPECTATOR.
 */
public final class PartySpectators {

    private static SpectatorKit kit;
    private static BiConsumer<Player, String> playAgain = (p, m) -> { };

    private PartySpectators() {
    }

    /** @param again "jogar novamente": sair desta sala e entrar em outra */
    public static void install(Plugin plugin, BiConsumer<Player, String> again) {
        kit = SpectatorKit.install(plugin);
        playAgain = again;
    }

    static void enter(Player player, PartyGame game) {
        if (kit == null) {
            player.setGameMode(GameMode.SPECTATOR);
            return;
        }
        kit.enter(player, new Host(game));
    }

    public static void leave(Player player) {
        if (kit != null) kit.leave(player);
        else if (player.getGameMode() == GameMode.SPECTATOR) player.setGameMode(GameMode.ADVENTURE);
    }

    public static boolean isSpectator(Player player) {
        return kit != null ? kit.isSpectator(player) : player.getGameMode() == GameMode.SPECTATOR;
    }

    private record Host(PartyGame game) implements SpectatorHost {

        @Override
        public String gameName() {
            return game.displayName();
        }

        @Override
        public Material gameIcon() {
            return Material.CAKE;
        }

        @Override
        public List<Player> targets(Player viewer) {
            return game.roundAlivePlayers();
        }

        @Override
        public List<MapOption> maps(Player viewer) {
            return List.of(new MapOption("party", game.displayName(), Material.CAKE, 0, 0));
        }

        @Override
        public String currentMap(Player viewer) {
            return "party";
        }

        /** Eliminado numa rodada continua na partida (joga as próximas): sem o papel de "jogar novamente". */
        @Override
        public boolean offersPlayAgain(Player viewer) {
            return game.participant(viewer.getUniqueId()).isEmpty();
        }

        @Override
        public void playAgain(Player player, String mapId) {
            game.leave(player.getUniqueId(), false);
            leave(player);
            playAgain.accept(player, mapId);
        }

        @Override
        public void toLobby(Player player) {
            game.leave(player.getUniqueId(), true);
            leave(player);
        }

        @Override
        public Location respawn(Player player) {
            return game.spectatorLocation();
        }
    }
}

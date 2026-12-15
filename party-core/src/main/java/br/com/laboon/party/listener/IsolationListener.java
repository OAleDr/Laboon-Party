package br.com.laboon.party.listener;

import br.com.laboon.party.game.GameObserver;
import br.com.laboon.party.game.PartyGame;
import br.com.laboon.party.game.PartyServices;
import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Isolamento entre salas da mesma instância (como nos outros minigames): cada jogador só vê (mundo e tab) e só lê no
 * chat quem está na mesma sala. Dentro da sala, quem já saiu da rodada (espectador) só é visto por outros
 * espectadores e conversa só com eles enquanto a rodada corre.
 */
public final class IsolationListener implements Listener, GameObserver {

    private final Plugin plugin;
    private final PartyServices.Index index;

    public IsolationListener(Plugin plugin, PartyServices.Index index) {
        this.plugin = plugin;
        this.index = index;
    }

    private Optional<PartyGame> roomOf(UUID player) {
        return index.gameOf(player);
    }

    private static boolean spectating(Optional<PartyGame> game, UUID id) {
        return game.flatMap(g -> g.participant(id)).map(p -> p.spectating()).orElse(false);
    }

    /** {@code viewer} vê {@code target}? */
    private boolean sees(Player viewer, Player target) {
        Optional<PartyGame> a = roomOf(viewer.getUniqueId());
        if (!Objects.equals(a, roomOf(target.getUniqueId()))) return false;
        return !spectating(a, target.getUniqueId()) || spectating(a, viewer.getUniqueId());
    }

    public void refresh(Player player) {
        if (!plugin.isEnabled()) return;
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other == player) continue;
            if (sees(player, other)) player.showPlayer(plugin, other);
            else player.hidePlayer(plugin, other);
            if (sees(other, player)) other.showPlayer(plugin, player);
            else other.hidePlayer(plugin, player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        refresh(event.getPlayer());
    }

    @Override
    public void onPlayerJoined(PartyGame game, UUID player) {
        refresh(player);
    }

    @Override
    public void onPlayerLeft(PartyGame game, UUID player, boolean toLobby) {
        refresh(player);
    }

    @Override
    public void onVisibilityChanged(PartyGame game, UUID player) {
        refresh(player);
    }

    @Override
    public void onRoomFinished(PartyGame game, List<UUID> players) {
        players.forEach(this::refresh);
    }

    private void refresh(UUID id) {
        Player p = Bukkit.getPlayer(id);
        if (p != null) refresh(p);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        UUID sender = event.getPlayer().getUniqueId();
        Optional<PartyGame> room = roomOf(sender);
        event.viewers().removeIf(v -> v instanceof Player p && !Objects.equals(room, roomOf(p.getUniqueId())));
        if (room.isPresent() && room.get().currentRound().isPresent() && spectating(room, sender)) {
            event.viewers().removeIf(v -> v instanceof Player p && !spectating(room, p.getUniqueId()));
        }
    }
}

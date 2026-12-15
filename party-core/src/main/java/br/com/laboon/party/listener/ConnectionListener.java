package br.com.laboon.party.listener;

import br.com.laboon.bukkit.game.VanishEntry;
import br.com.laboon.party.config.Messages;
import br.com.laboon.party.game.PlayerSnapshot;
import br.com.laboon.party.game.SnapshotStore;
import br.com.laboon.party.room.LobbyService;
import br.com.laboon.party.room.PartyRooms;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Entrada pela rede (como no CTF e no Hide and Seek): a reserva do proxy é lida no pré-login (Redis) e o jogador
 * entra na sala no join; sem sala, volta ao lobby. Quem cai durante a partida fica aguardando reconexão pelo prazo
 * de {@code match.rejoin-seconds}. Quem ficou com o estado salvo em disco (servidor caiu no meio de uma partida)
 * é restaurado ao entrar.
 */
public final class ConnectionListener implements Listener {

    private final Plugin plugin;
    private final Guard guard;
    private final PartyRooms rooms;
    private final LobbyService lobby;
    private final Supplier<Messages> messages;
    private final BooleanSupplier joinOnConnect;
    private final Map<UUID, String> assigned = new ConcurrentHashMap<>();

    public ConnectionListener(Plugin plugin, Guard guard, PartyRooms rooms, LobbyService lobby,
                              Supplier<Messages> messages, BooleanSupplier joinOnConnect) {
        this.plugin = plugin;
        this.guard = guard;
        this.rooms = rooms;
        this.lobby = lobby;
        this.messages = messages;
        this.joinOnConnect = joinOnConnect;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        try {
            rooms.network().flatMap(n -> n.rooms().claimAssignment(event.getUniqueId()))
                    .ifPresent(room -> assigned.put(event.getUniqueId(), room));
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Sala reservada de " + event.getName() + " ilegível: " + e.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        String room = assigned.remove(p.getUniqueId());
        restorePending(p);
        if (guard.game(p).map(g -> g.rejoin(p)).orElse(false)) return;
        if (room == null && !joinOnConnect.getAsBoolean()) return;
        // staff em /vanish: entra sem ir para sala (editar arenas, abrir partida de teste)
        if (VanishEntry.skipRoom(p)) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline()) VanishEntry.place(p, "§7Editor: §e/party arena editar <arena>§7 · partida de teste: §e/party test");
            });
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || guard.services().index().inGame(p.getUniqueId())) return;
            rooms.join(p, room).whenComplete((outcome, error) -> {
                if (error == null && outcome != null && outcome.success()) return;
                if (!p.isOnline()) return;
                messages.get().send(p, "join.no-room");
                if (rooms.network().isPresent()) lobby.sendToLobby(p);
            });
        });
    }

    /** Estado que ficou para trás: saída com o jogador offline (memória) ou queda do servidor (disco). */
    private void restorePending(Player p) {
        UUID id = p.getUniqueId();
        SnapshotStore store = guard.services().snapshots();
        Optional<PlayerSnapshot> pending = guard.services().index().takePendingRestore(id);
        if (pending.isPresent()) {
            pending.get().restore(p);
            store.delete(id);
            return;
        }
        if (guard.services().index().inGame(id)) return;
        store.take(id).ifPresent(s -> {
            s.restore(p);
            plugin.getLogger().info("[Party] estado de " + p.getName() + " restaurado após partida interrompida.");
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        quit(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKick(PlayerKickEvent event) {
        quit(event.getPlayer());
    }

    private void quit(Player p) {
        assigned.remove(p.getUniqueId());
        guard.game(p).ifPresent(g -> g.disconnect(p.getUniqueId()));
    }
}

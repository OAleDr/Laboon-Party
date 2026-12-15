package br.com.laboon.party.listener;

import br.com.laboon.party.game.HubItems;
import br.com.laboon.party.game.PartyGame;
import br.com.laboon.party.game.PartySpectators;
import br.com.laboon.party.round.RoundRuntime;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.Optional;

/**
 * Regras comuns a todas as salas do Party: dano só dentro da rodada (e passando pela rodada, que nunca deixa a morte
 * real acontecer), queda no vazio, jogadores parados na contagem, hub protegido e item de sair.
 * <p>
 * Quebrar/colocar blocos, largar e pegar itens começam <b>cancelados</b> (prioridade LOW); o minigame que precisa
 * libera no seu {@code listen(...)} (prioridade NORMAL) com {@code setCancelled(false)}.
 */
public final class GameplayListener implements Listener {

    private final Guard guard;

    private final br.com.laboon.party.gui.PartyMenus menus;

    public GameplayListener(Guard guard, br.com.laboon.party.gui.PartyMenus menus) {
        this.guard = guard;
        this.menus = menus;
    }

    // ------------------------------------------------------------------ movimento

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location to = event.getTo();
        Location from = event.getFrom();
        if (from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY() && from.getBlockZ() == to.getBlockZ()
                && from.getX() == to.getX() && from.getZ() == to.getZ()) return;
        Player p = event.getPlayer();
        Optional<PartyGame> game = guard.game(p);
        if (game.isEmpty()) return;
        PartyGame g = game.get();
        if (g.frozen(p.getUniqueId()) && (from.getX() != to.getX() || from.getZ() != to.getZ() || to.getY() > from.getY())) {
            Location back = from.clone();
            back.setYaw(to.getYaw());
            back.setPitch(to.getPitch());
            event.setTo(back);
            return;
        }
        Optional<RoundRuntime> round = guard.round(p);
        if (round.isPresent()) {
            if (to.getY() < round.get().view().voidY()) round.get().handleVoid(p);
            return;
        }
        if (g.hubWorld() != null && p.getWorld().equals(g.hubWorld()) && to.getY() < g.hubVoidY()) {
            p.setFallDistance(0);
            p.teleport(g.hubSpawn());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent event) {
        if (guard.game(event.getPlayer()).isPresent()) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        PlayerTeleportEvent.TeleportCause c = event.getCause();
        if ((c == PlayerTeleportEvent.TeleportCause.NETHER_PORTAL || c == PlayerTeleportEvent.TeleportCause.END_PORTAL
                || c == PlayerTeleportEvent.TeleportCause.END_GATEWAY) && guard.game(event.getPlayer()).isPresent()) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------ dano

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Player attacker = event instanceof EntityDamageByEntityEvent by ? Guard.attacker(by.getDamager()) : null;
        if (!(event.getEntity() instanceof Player victim)) {
            // espectador ou jogador no hub não mexe em entidades
            if (attacker != null && guard.game(attacker).isPresent() && (PartySpectators.isSpectator(attacker) || guard.round(attacker).isEmpty())) {
                event.setCancelled(true);
            }
            return;
        }
        Optional<PartyGame> game = guard.game(victim);
        if (game.isEmpty()) {
            if (attacker != null && guard.game(attacker).isPresent()) event.setCancelled(true);
            return;
        }
        if (attacker != null && !game.equals(guard.game(attacker))) {
            event.setCancelled(true);
            return;
        }
        Optional<RoundRuntime> round = guard.round(victim);
        if (round.isEmpty() || PartySpectators.isSpectator(victim) || (attacker != null && PartySpectators.isSpectator(attacker))) {
            event.setCancelled(true);
            if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
                victim.setFallDistance(0);
                victim.teleport(game.get().spectatorLocation());
            }
            return;
        }
        if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
            event.setCancelled(true);
            round.get().handleVoid(victim);
            return;
        }
        round.get().handleDamage(victim, attacker, event);
    }

    /** Morte que escapou (comando /kill, plugin externo): nunca derruba itens nem mostra a tela de morte. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getPlayer();
        Optional<PartyGame> game = guard.game(p);
        if (game.isEmpty()) return;
        event.setCancelled(true);
        event.getDrops().clear();
        event.setKeepInventory(true);
        p.setHealth(p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH) != null
                ? p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue() : 20.0);
        Optional<RoundRuntime> round = guard.round(p);
        if (round.isPresent() && round.get().isAlive(p.getUniqueId())) round.get().eliminate(p, null);
        else p.teleport(game.get().spectatorLocation());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player p && guard.game(p).isPresent()) {
            event.setCancelled(true);
            p.setFoodLevel(20);
            p.setSaturation(20f);
        }
    }

    // ------------------------------------------------------------------ mundo (cancelado por padrão; o minigame libera)

    @EventHandler(priority = EventPriority.LOW)
    public void onBreak(BlockBreakEvent event) {
        if (guard.game(event.getPlayer()).isPresent()) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlace(BlockPlaceEvent event) {
        if (guard.game(event.getPlayer()).isPresent()) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDrop(PlayerDropItemEvent event) {
        if (guard.game(event.getPlayer()).isPresent()) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player p && guard.game(p).isPresent()) event.setCancelled(true);
    }

    /** Espectador e jogador fora da rodada nunca mexem no mundo, mesmo que o minigame libere. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBreakFinal(BlockBreakEvent event) {
        if (outsideRound(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlaceFinal(BlockPlaceEvent event) {
        if (outsideRound(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPickupFinal(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player p && outsideRound(p)) event.setCancelled(true);
    }

    private boolean outsideRound(Player p) {
        Optional<PartyGame> game = guard.game(p);
        if (game.isEmpty()) return false;
        Optional<RoundRuntime> round = guard.round(p);
        return round.isEmpty() || !round.get().started() || !round.get().isAlive(p.getUniqueId()) || PartySpectators.isSpectator(p);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        for (PartyGame g : guard.services().index().games()) {
            if (g.hubWorld() != null && event.getLocation().getWorld().equals(g.hubWorld())) {
                event.blockList().clear();
                return;
            }
        }
    }

    // ------------------------------------------------------------------ hub

    @EventHandler(priority = EventPriority.LOW)
    public void onInventory(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player p && guard.game(p).isPresent() && guard.round(p).isEmpty()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (guard.game(event.getPlayer()).isPresent() && guard.round(event.getPlayer()).isEmpty()) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() == Action.PHYSICAL) return;
        Player p = event.getPlayer();
        Optional<PartyGame> game = guard.game(p);
        if (game.isEmpty()) return;
        String hubItem = HubItems.of(event.getItem());
        if (HubItems.LEAVE.equals(hubItem)) {
            event.setCancelled(true);
            game.get().leave(p.getUniqueId(), true);
            return;
        }
        if (HubItems.MINIGAMES.equals(hubItem) || HubItems.STATS.equals(hubItem)) {
            event.setCancelled(true);
            boolean opened = HubItems.MINIGAMES.equals(hubItem) ? menus.openMinigames(p) : menus.openStats(p);
            if (!opened) p.performCommand(HubItems.MINIGAMES.equals(hubItem) ? "party minigames" : "party stats");
            return;
        }
        // no hub não se usa nada (baús, portas, botões, itens)
        if (guard.round(p).isEmpty()) event.setCancelled(true);
    }
}

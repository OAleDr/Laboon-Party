package br.com.laboon.party.minigames.boatrace;

import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.RoundContext;
import br.com.laboon.party.minigames.common.Cfg;
import br.com.laboon.party.minigames.common.Course;
import br.com.laboon.party.minigames.common.Items;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.boat.OakBoat;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.bukkit.event.vehicle.VehicleDestroyEvent;
import org.bukkit.event.vehicle.VehicleEntityCollisionEvent;
import org.bukkit.event.vehicle.VehicleExitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.EquipmentSlot;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Rodada da corrida de barcos. Os barcos aparecem no começo (na contagem os jogadores ficam a pé, parados); sair do
 * barco é bloqueado; quem cai na água fora da pista ou no vazio volta ao último checkpoint com um barco novo.
 * Configuração: {@code checkpoint-radius} (padrão 5), {@code collisions} (barcos se empurram).
 */
final class BoatRaceRound implements MinigameRound {

    private final RoundContext ctx;
    private final Course course;
    private final boolean collisions;
    private final Map<UUID, Location> spawn = new HashMap<>();
    private final Map<UUID, Boat> boats = new HashMap<>();
    private final Map<UUID, Long> lastReset = new HashMap<>();

    BoatRaceRound(RoundContext ctx) {
        this.ctx = ctx;
        Cfg cfg = new Cfg(ctx);
        this.course = new Course(ctx, "checkpoint", cfg.d("checkpoint-radius", 5));
        this.collisions = cfg.b("collisions", true);
    }

    @Override
    public void prepare(Player p) {
        Items.fresh(p);
        spawn.put(p.getUniqueId(), p.getLocation().clone());
        p.getInventory().setItem(8, Items.named(Material.RED_DYE, 1, "<red><bold>Voltar ao checkpoint", "<gray>Botão direito."));
    }

    @Override
    public void start() {
        for (Player p : ctx.alive()) mount(p, spawn.get(p.getUniqueId()));
        ctx.listen(VehicleExitEvent.class, e -> {
            if (e.getExited() instanceof Player p && ctx.isAlive(p.getUniqueId()) && boats.get(p.getUniqueId()) == e.getVehicle()) {
                e.setCancelled(true);
            }
        });
        ctx.listen(VehicleDamageEvent.class, e -> {
            if (boats.containsValue(e.getVehicle())) e.setCancelled(true);
        });
        ctx.listen(VehicleDestroyEvent.class, e -> {
            if (boats.containsValue(e.getVehicle())) e.setCancelled(true);
        });
        ctx.listen(VehicleEntityCollisionEvent.class, e -> {
            if (!collisions && boats.containsValue(e.getVehicle())) {
                e.setCancelled(true);
                e.setCollisionCancelled(true);
            }
        });
        ctx.listen(PlayerInteractEvent.class, e -> {
            if (e.getHand() != EquipmentSlot.HAND || e.getItem() == null || e.getItem().getType() != Material.RED_DYE) return;
            if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
            e.setCancelled(true);
            reset(e.getPlayer());
        });
        ctx.every(2, 2, this::tick);
        ctx.broadcast("start", Map.of("checkpoints", String.valueOf(course.total())));
    }

    private void mount(Player p, Location at) {
        Boat old = boats.remove(p.getUniqueId());
        if (old != null) {
            old.eject();
            old.remove();
        }
        Location loc = at.clone().add(0, 0.2, 0);
        p.teleport(loc);
        Boat boat = loc.getWorld().spawn(loc, OakBoat.class, b -> {
            b.setPersistent(false);
            b.setInvulnerable(true);
        });
        boat.addPassenger(p);
        boats.put(p.getUniqueId(), boat);
    }

    private void tick() {
        for (Player p : ctx.alive()) {
            Boat boat = boats.get(p.getUniqueId());
            if (boat == null || !boat.isValid()) {
                reset(p);
                continue;
            }
            Entity vehicle = p.getVehicle();
            if (vehicle != boat) boat.addPassenger(p);
            if (course.check(p, boat.getLocation())) {
                ctx.record(p, "boatrace_time", ctx.elapsedMillis());
                boat.eject();
                boat.remove();
                boats.remove(p.getUniqueId());
            }
        }
    }

    private void reset(Player p) {
        long now = System.currentTimeMillis();
        if (now - lastReset.getOrDefault(p.getUniqueId(), 0L) < 1500) return;
        lastReset.put(p.getUniqueId(), now);
        mount(p, course.respawn(p, spawn.get(p.getUniqueId())));
        p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5f, 1.3f);
        ctx.stat(p, "resets", 1);
    }

    @Override
    public void onDamage(Player player, EntityDamageEvent event) {
        event.setCancelled(true);
    }

    @Override
    public boolean onVoid(Player player) {
        lastReset.remove(player.getUniqueId());
        reset(player);
        return false;
    }

    @Override
    public void onEliminated(Player player) {
        Boat b = boats.remove(player.getUniqueId());
        if (b != null) {
            b.eject();
            b.remove();
        }
    }

    @Override
    public void cleanup() {
        for (Boat b : boats.values()) {
            b.eject();
            b.remove();
        }
        boats.clear();
    }
}

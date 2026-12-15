package br.com.laboon.party.minigames.parkour;

import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.RoundContext;
import br.com.laboon.party.minigames.common.Cfg;
import br.com.laboon.party.minigames.common.Course;
import br.com.laboon.party.minigames.common.Items;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Rodada de parkour. Números flutuantes (TextDisplay) marcam cada checkpoint; o item "Voltar" leva ao último
 * checkpoint. Configuração: {@code checkpoint-radius}, {@code wind-charges} (0 = nenhuma).
 */
final class ParkourRound implements MinigameRound {

    private final RoundContext ctx;
    private final Course course;
    private final int windCharges;
    private final Map<UUID, Location> spawn = new HashMap<>();
    private final Map<UUID, Long> lastBack = new HashMap<>();
    private final List<TextDisplay> labels = new ArrayList<>();

    ParkourRound(RoundContext ctx) {
        this.ctx = ctx;
        Cfg cfg = new Cfg(ctx);
        this.course = new Course(ctx, "checkpoint", cfg.d("checkpoint-radius", 1.6));
        this.windCharges = Math.max(0, cfg.i("wind-charges", 0));
    }

    @Override
    public void prepare(Player p) {
        Items.fresh(p);
        spawn.put(p.getUniqueId(), p.getLocation().clone());
        p.getInventory().setItem(8, Items.named(Material.RED_DYE, 1, "<red><bold>Voltar ao checkpoint", "<gray>Botão direito."));
        if (windCharges > 0) p.getInventory().setItem(0, Items.named(Material.WIND_CHARGE, windCharges, "<aqua><bold>Carga de vento",
                "<gray>Arremesse no chão para pular alto."));
    }

    @Override
    public void start() {
        List<Location> cps = ctx.arena().markers("checkpoint");
        MiniMessage mm = MiniMessage.miniMessage();
        for (int i = 0; i < cps.size(); i++) {
            int n = i + 1;
            labels.add(ctx.arena().world().spawn(cps.get(i).clone().add(0, 1.6, 0), TextDisplay.class, t -> {
                t.text(mm.deserialize("<gold><bold>" + n + "</bold></gold><gray>/" + cps.size()));
                t.setBillboard(Display.Billboard.CENTER);
                t.setPersistent(false);
                t.setSeeThrough(false);
            }));
        }
        ctx.listen(PlayerMoveEvent.class, e -> {
            Player p = e.getPlayer();
            if (!ctx.isAlive(p.getUniqueId()) || !e.hasChangedBlock()) return;
            if (course.check(p, e.getTo())) ctx.record(p, "parkour_time", ctx.elapsedMillis());
        });
        ctx.listen(PlayerInteractEvent.class, e -> {
            if (e.getHand() != EquipmentSlot.HAND || e.getItem() == null || e.getItem().getType() != Material.RED_DYE) return;
            if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
            e.setCancelled(true);
            Player p = e.getPlayer();
            long now = System.currentTimeMillis();
            if (now - lastBack.getOrDefault(p.getUniqueId(), 0L) < 1000) return;
            lastBack.put(p.getUniqueId(), now);
            back(p);
        });
        ctx.broadcast("start", Map.of("checkpoints", String.valueOf(course.total())));
    }

    private void back(Player p) {
        p.teleport(course.respawn(p, spawn.get(p.getUniqueId())));
        p.setFallDistance(0);
        p.setVelocity(p.getVelocity().zero());
        p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5f, 1.4f);
        ctx.stat(p, "falls", 1);
    }

    @Override
    public void onDamage(Player player, EntityDamageEvent event) {
        event.setCancelled(true);
    }

    @Override
    public boolean onVoid(Player player) {
        back(player);
        return false;
    }

    @Override
    public void cleanup() {
        labels.forEach(TextDisplay::remove);
        labels.clear();
    }
}

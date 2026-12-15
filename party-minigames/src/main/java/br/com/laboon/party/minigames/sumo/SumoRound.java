package br.com.laboon.party.minigames.sumo;

import br.com.laboon.party.api.Box;
import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.RoundContext;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.List;
import java.util.Map;

/**
 * Uma rodada de Sumo. Configuração ({@code minigames/sumo.yml → settings}):
 * <ul>
 *     <li>{@code knockback-stick}: graveto com Repulsão (nível em {@code knockback-level}).</li>
 *     <li>{@code liquid-eliminates}: tocar água ou lava elimina.</li>
 *     <li>{@code sudden-death-at}: segundos restantes em que todos ficam mais leves (empurrão maior); 0 desliga.</li>
 * </ul>
 */
final class SumoRound implements MinigameRound {

    private final RoundContext ctx;
    private final boolean stick;
    private final int stickLevel;
    private final boolean liquid;
    private final int suddenDeathAt;
    private final List<Box> platform;
    private boolean suddenDeath;

    SumoRound(RoundContext ctx) {
        this.ctx = ctx;
        this.stick = ctx.settings() != null && ctx.settings().getBoolean("knockback-stick", false);
        this.stickLevel = ctx.settings() == null ? 1 : Math.max(1, ctx.settings().getInt("knockback-level", 1));
        this.liquid = ctx.settings() == null || ctx.settings().getBoolean("liquid-eliminates", true);
        this.suddenDeathAt = ctx.settings() == null ? 30 : Math.max(0, ctx.settings().getInt("sudden-death-at", 30));
        this.platform = ctx.arena().regions("plataforma");
    }

    @Override
    public void prepare(Player player) {
        player.getInventory().clear();
        var max = player.getAttribute(Attribute.MAX_HEALTH);
        player.setHealth(max != null ? max.getValue() : 20.0);
        if (stick) {
            ItemStack item = new ItemStack(Material.STICK);
            ItemMeta meta = item.getItemMeta();
            meta.addEnchant(Enchantment.KNOCKBACK, stickLevel, true);
            item.setItemMeta(meta);
            player.getInventory().setItem(0, item);
        }
    }

    @Override
    public void start() {
        ctx.listen(PlayerMoveEvent.class, this::onMove);
        for (Player p : ctx.alive()) ctx.send(p, "start", Map.of());
    }

    private void onMove(PlayerMoveEvent event) {
        Player p = event.getPlayer();
        if (!ctx.isAlive(p.getUniqueId())) return;
        Location to = event.getTo();
        if (liquid) {
            Block feet = to.getBlock();
            Material m = feet.getType();
            if (m == Material.WATER || m == Material.LAVA || feet.isLiquid()) {
                ctx.eliminate(p, null);
                return;
            }
        }
        if (!platform.isEmpty()) {
            boolean above = false;
            for (Box b : platform) {
                if (b.containsColumn(to.getBlockX(), to.getBlockZ()) && to.getY() >= b.minY() - 1) {
                    above = true;
                    break;
                }
            }
            double lowest = platform.stream().mapToInt(Box::minY).min().orElse(to.getBlockY());
            if (!above && to.getY() < lowest - 1) ctx.eliminate(p, null);
        }
    }

    @Override
    public void onDamage(Player player, EntityDamageEvent event) {
        if (!(event instanceof EntityDamageByEntityEvent)) {
            event.setCancelled(true); // queda, sufocamento etc.: nada
            return;
        }
        event.setDamage(0);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 0.6f, 1.2f);
        if (event instanceof EntityDamageByEntityEvent by && by.getDamager() instanceof Player attacker) {
            ctx.stat(attacker, "hits", 1);
        }
    }

    @Override
    public void second(int secondsLeft) {
        if (suddenDeath || suddenDeathAt <= 0 || secondsLeft > suddenDeathAt) return;
        suddenDeath = true;
        for (Player p : ctx.alive()) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, secondsLeft * 20 + 40, 1, false, false));
            ctx.title(p, "sudden-death.title", "sudden-death.subtitle", Map.of());
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.5f);
        }
    }

    @Override
    public void onEliminated(Player player) {
        player.removePotionEffect(PotionEffectType.SPEED);
    }

    @Override
    public void cleanup() {
        for (Player p : ctx.players()) p.removePotionEffect(PotionEffectType.SPEED);
    }
}

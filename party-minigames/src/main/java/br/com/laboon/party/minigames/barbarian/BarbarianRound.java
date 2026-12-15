package br.com.laboon.party.minigames.barbarian;

import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.RoundContext;
import br.com.laboon.party.minigames.common.Cfg;
import br.com.laboon.party.minigames.common.Items;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Rodada de Barbarian. Configuração: {@code damage-multiplier}, {@code rage-seconds}, {@code rage-cooldown},
 * {@code leap-cooldown}, {@code leap-power}, {@code leap-radius}, {@code golden-apples}.
 */
final class BarbarianRound implements MinigameRound {

    private final RoundContext ctx;
    private final double damageMultiplier;
    private final int rageSeconds;
    private final int rageCooldown;
    private final int leapCooldown;
    private final double leapPower;
    private final double leapRadius;
    private final int apples;
    private final Map<UUID, Long> rageReady = new HashMap<>();
    private final Map<UUID, Long> leapReady = new HashMap<>();
    private final Set<UUID> leaping = new HashSet<>();

    BarbarianRound(RoundContext ctx) {
        this.ctx = ctx;
        Cfg cfg = new Cfg(ctx);
        this.damageMultiplier = Math.max(0.1, cfg.d("damage-multiplier", 1.0));
        this.rageSeconds = Math.max(1, cfg.i("rage-seconds", 6));
        this.rageCooldown = Math.max(1, cfg.i("rage-cooldown", 22));
        this.leapCooldown = Math.max(1, cfg.i("leap-cooldown", 9));
        this.leapPower = cfg.d("leap-power", 1.35);
        this.leapRadius = cfg.d("leap-radius", 3.5);
        this.apples = Math.max(0, cfg.i("golden-apples", 1));
    }

    @Override
    public void prepare(Player p) {
        Items.fresh(p);
        p.getInventory().setItem(0, Items.enchanted(Items.named(Material.IRON_AXE, 1, "<red><bold>Machado Bárbaro",
                "<gray>Botão direito: <yellow>Fúria"), Enchantment.SHARPNESS, 1));
        p.getInventory().setItem(1, Items.named(Material.FEATHER, 1, "<gold><bold>Investida",
                "<gray>Botão direito: salta para frente", "<gray>e derruba quem estiver perto."));
        if (apples > 0) p.getInventory().setItem(2, Items.named(Material.GOLDEN_APPLE, apples, null));
        p.getInventory().setHelmet(Items.named(Material.CHAINMAIL_HELMET, 1, null));
        p.getInventory().setChestplate(Items.named(Material.CHAINMAIL_CHESTPLATE, 1, null));
        p.getInventory().setLeggings(Items.named(Material.LEATHER_LEGGINGS, 1, null));
        p.getInventory().setBoots(Items.named(Material.CHAINMAIL_BOOTS, 1, null));
    }

    @Override
    public void start() {
        ctx.listen(PlayerInteractEvent.class, this::onInteract);
        ctx.listen(PlayerItemConsumeEvent.class, e -> {
            if (ctx.isAlive(e.getPlayer().getUniqueId())) ctx.stat(e.getPlayer(), "apples", 1);
        });
        ctx.every(2, 2, this::tickLeaps);
        ctx.broadcast("start", Map.of());
    }

    private void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        if (!ctx.isAlive(p.getUniqueId())) return;
        ItemStack item = e.getItem();
        if (item == null) return;
        long now = System.currentTimeMillis();
        if (item.getType() == Material.IRON_AXE) {
            e.setCancelled(true);
            if (!ready(p, rageReady, now)) return;
            rageReady.put(p.getUniqueId(), now + rageCooldown * 1000L);
            p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, rageSeconds * 20, 0, false, true));
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, rageSeconds * 20, 1, false, true));
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 0.8f, 1.2f);
            p.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, p.getLocation().add(0, 2, 0), 6, 0.4, 0.3, 0.4);
            ctx.stat(p, "rages", 1);
        } else if (item.getType() == Material.FEATHER) {
            e.setCancelled(true);
            if (!ready(p, leapReady, now)) return;
            leapReady.put(p.getUniqueId(), now + leapCooldown * 1000L);
            Vector v = p.getLocation().getDirection().setY(0).normalize().multiply(leapPower).setY(0.75);
            p.setVelocity(v);
            p.setFallDistance(0);
            ctx.later(5, () -> leaping.add(p.getUniqueId()));
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_GOAT_LONG_JUMP, 1f, 0.9f);
            ctx.stat(p, "leaps", 1);
        }
    }

    private boolean ready(Player p, Map<UUID, Long> map, long now) {
        long at = map.getOrDefault(p.getUniqueId(), 0L);
        if (at <= now) return true;
        ctx.actionBar(p, "cooldown", Map.of("seconds", String.valueOf((at - now + 999) / 1000)));
        return false;
    }

    /** Aterrissagem da Investida: empurra e fere levemente quem estiver em volta. */
    private void tickLeaps() {
        for (UUID id : Set.copyOf(leaping)) {
            Player p = org.bukkit.Bukkit.getPlayer(id);
            if (p == null || !ctx.isAlive(id)) {
                leaping.remove(id);
                continue;
            }
            if (!p.isOnGround()) continue;
            leaping.remove(id);
            p.getWorld().spawnParticle(Particle.EXPLOSION, p.getLocation(), 1);
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.6f, 1.4f);
            for (Entity near : p.getNearbyEntities(leapRadius, 2, leapRadius)) {
                if (!(near instanceof Player other) || !ctx.isAlive(other.getUniqueId())) continue;
                Vector away = other.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
                if (away.lengthSquared() < 0.01) away = new Vector(1, 0, 0);
                other.setVelocity(away.normalize().multiply(0.9).setY(0.45));
                other.damage(3.0, p);
            }
        }
        // barra de recarga
        long now = System.currentTimeMillis();
        for (Player p : ctx.alive()) {
            long rage = Math.max(0, rageReady.getOrDefault(p.getUniqueId(), 0L) - now);
            long leap = Math.max(0, leapReady.getOrDefault(p.getUniqueId(), 0L) - now);
            if (rage == 0 && leap == 0) continue;
            ctx.actionBar(p, "cooldowns", Map.of(
                    "rage", rage == 0 ? "pronta" : (rage + 999) / 1000 + "s",
                    "leap", leap == 0 ? "pronta" : (leap + 999) / 1000 + "s"));
        }
    }

    @Override
    public void onDamage(Player player, EntityDamageEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
            event.setDamage(event.getDamage() * 0.5);
            return;
        }
        event.setDamage(event.getDamage() * damageMultiplier);
        if (event instanceof EntityDamageByEntityEvent by && by.getDamager() instanceof Player attacker) {
            ctx.stat(attacker, "damage", Math.round(event.getFinalDamage()));
        }
    }

    @Override
    public void onEliminated(Player player) {
        leaping.remove(player.getUniqueId());
    }
}

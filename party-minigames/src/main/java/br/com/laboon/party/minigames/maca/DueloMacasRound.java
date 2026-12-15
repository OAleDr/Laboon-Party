package br.com.laboon.party.minigames.maca;

import br.com.laboon.party.api.MinigameRound;
import br.com.laboon.party.api.RoundContext;
import br.com.laboon.party.minigames.common.Cfg;
import br.com.laboon.party.minigames.common.Items;
import br.com.laboon.party.minigames.common.Pushers;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityKnockbackByEntityEvent;

import java.util.Map;

/**
 * Rodada do Duelo de Maças. Configuração: {@code charges}, {@code max-charges}, {@code regen-seconds},
 * {@code mace-multiplier} (dano da maça; a queda multiplica muito), {@code max-hit} (teto de dano por golpe, em
 * meios corações) e {@code wind-burst} (nível do encantamento Explosão de Vento: o golpe joga quem bateu para cima).
 */
final class DueloMacasRound implements MinigameRound {

    private final RoundContext ctx;
    private final int charges;
    private final int maxCharges;
    private final int regen;
    private final double maceMultiplier;
    private final double maxHit;
    private final int windBurst;
    private final Pushers pushers = new Pushers(240);
    private int elapsed;

    DueloMacasRound(RoundContext ctx) {
        this.ctx = ctx;
        Cfg cfg = new Cfg(ctx);
        this.charges = Math.max(1, cfg.i("charges", 4));
        this.maxCharges = Math.max(charges, cfg.i("max-charges", 6));
        this.regen = Math.max(1, cfg.i("regen-seconds", 4));
        this.maceMultiplier = Math.max(0.05, cfg.d("mace-multiplier", 0.6));
        this.maxHit = Math.max(1, cfg.d("max-hit", 14));
        this.windBurst = Math.max(0, cfg.i("wind-burst", 1));
    }

    @Override
    public void prepare(Player p) {
        Items.fresh(p);
        var mace = Items.named(Material.MACE, 1, "<gold><bold>Maça", "<gray>Golpe mais forte quanto maior a queda.");
        if (windBurst > 0) Items.enchanted(mace, Enchantment.WIND_BURST, windBurst);
        p.getInventory().setItem(0, mace);
        p.getInventory().setItem(1, Items.named(Material.WIND_CHARGE, charges, "<aqua><bold>Carga de vento"));
        p.getInventory().setChestplate(Items.named(Material.IRON_CHESTPLATE, 1, null));
    }

    @Override
    public void start() {
        ctx.listen(EntityKnockbackByEntityEvent.class, e -> {
            if (!(e.getEntity() instanceof Player victim) || !ctx.isAlive(victim.getUniqueId())) return;
            Player by = Pushers.owner(e.getSourceEntity());
            if (by != null && ctx.isAlive(by.getUniqueId())) pushers.record(victim, by);
        });
        ctx.broadcast("start", Map.of());
    }

    @Override
    public void second(int secondsLeft) {
        if (++elapsed % regen != 0) return;
        for (Player p : ctx.alive()) {
            if (Items.count(p, Material.WIND_CHARGE) < maxCharges) {
                p.getInventory().addItem(Items.named(Material.WIND_CHARGE, 1, "<aqua><bold>Carga de vento"));
            }
        }
    }

    @Override
    public void onDamage(Player player, EntityDamageEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
            event.setCancelled(true); // o jogo é pular: queda não machuca
            return;
        }
        if (!(event instanceof EntityDamageByEntityEvent by)) return;
        Player attacker = Pushers.owner(by.getDamager());
        if (attacker == null) {
            event.setDamage(0);
            return;
        }
        pushers.record(player, attacker);
        if (by.getDamager() instanceof Player && attacker.getInventory().getItemInMainHand().getType() == Material.MACE) {
            double dmg = Math.min(maxHit, event.getDamage() * maceMultiplier);
            event.setDamage(dmg);
            if (attacker.getFallDistance() > 2.5f) {
                ctx.stat(attacker, "smashes", 1);
                ctx.statMax(attacker, "best_smash", Math.round(dmg));
                player.getWorld().spawnParticle(Particle.EXPLOSION, player.getLocation().add(0, 1, 0), 1);
                player.getWorld().playSound(player.getLocation(), Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1f, 1f);
            }
        } else {
            event.setDamage(Math.min(event.getDamage(), 2.0)); // carga de vento direta, soco: quase nada
        }
    }

    @Override
    public boolean onVoid(Player player) {
        ctx.eliminate(player, pushers.last(player));
        return false;
    }
}

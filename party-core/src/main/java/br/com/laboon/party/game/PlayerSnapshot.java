package br.com.laboon.party.game;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Estado do jogador antes de entrar na sala (inventário, posição, vida...), devolvido ao sair. Também vai para o
 * disco ({@link SnapshotStore}): se o servidor cair no meio da partida, o jogador recebe o estado de volta no próximo
 * login em vez de ficar com itens de rodada. Uma posição num mundo que já não existe volta ao spawn principal.
 */
public record PlayerSnapshot(ItemStack[] contents, ItemStack[] armor, Location location, GameMode gameMode,
                             double health, int food, float saturation, int level, float exp,
                             Collection<PotionEffect> effects, boolean allowFlight) {

    public static PlayerSnapshot capture(Player p) {
        return new PlayerSnapshot(clone(p.getInventory().getContents()), clone(p.getInventory().getArmorContents()),
                p.getLocation().clone(), p.getGameMode(), p.getHealth(), p.getFoodLevel(), p.getSaturation(),
                p.getLevel(), p.getExp(), new ArrayList<>(p.getActivePotionEffects()), p.getAllowFlight());
    }

    public void restore(Player p) {
        reset(p);
        p.getInventory().setContents(clone(contents));
        p.getInventory().setArmorContents(clone(armor));
        p.setGameMode(gameMode == null ? GameMode.ADVENTURE : gameMode);
        double max = maxHealth(p);
        p.setHealth(Math.max(1, Math.min(max, health)));
        p.setFoodLevel(food);
        p.setSaturation(saturation);
        p.setLevel(level);
        p.setExp(exp);
        effects.forEach(p::addPotionEffect);
        p.setAllowFlight(allowFlight);
        Location target = location;
        if (target == null || target.getWorld() == null || Bukkit.getWorld(target.getWorld().getUID()) == null
                || target.getWorld().getName().startsWith("room_")) {
            target = Bukkit.getWorlds().getFirst().getSpawnLocation();
        }
        p.teleport(target);
    }

    /** Limpa o jogador (inventário, efeitos, fogo, vida, fome, experiência, voo, invulnerabilidade). */
    public static void reset(Player p) {
        p.closeInventory();
        p.getInventory().clear();
        p.getInventory().setArmorContents(new ItemStack[4]);
        p.setItemOnCursor(null);
        for (PotionEffect e : List.copyOf(p.getActivePotionEffects())) p.removePotionEffect(e.getType());
        p.setFireTicks(0);
        p.setFreezeTicks(0);
        p.setFallDistance(0);
        p.setHealth(maxHealth(p));
        p.setFoodLevel(20);
        p.setSaturation(5);
        p.setLevel(0);
        p.setExp(0);
        p.setAllowFlight(false);
        p.setFlying(false);
        p.setInvulnerable(false);
        p.setCollidable(true);
        if (p.isInsideVehicle()) p.leaveVehicle();
    }

    private static double maxHealth(Player p) {
        var a = p.getAttribute(Attribute.MAX_HEALTH);
        return a == null ? 20 : a.getValue();
    }

    private static ItemStack[] clone(ItemStack[] items) {
        ItemStack[] out = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) out[i] = items[i] == null ? null : items[i].clone();
        return out;
    }

    // ------------------------------------------------------------------ disco

    void write(YamlConfiguration y) {
        y.set("contents", java.util.Arrays.asList(clone(contents)));
        y.set("armor", java.util.Arrays.asList(clone(armor)));
        y.set("game-mode", gameMode == null ? null : gameMode.name());
        y.set("health", health);
        y.set("food", food);
        y.set("saturation", (double) saturation);
        y.set("level", level);
        y.set("exp", (double) exp);
        y.set("effects", new ArrayList<>(effects));
        y.set("allow-flight", allowFlight);
        // a posição fica de fora de propósito: depois de um crash o mundo da sala não existe mais
    }

    static PlayerSnapshot read(YamlConfiguration y) {
        GameMode mode;
        try {
            mode = GameMode.valueOf(y.getString("game-mode", "ADVENTURE").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            mode = GameMode.ADVENTURE;
        }
        List<PotionEffect> effects = new ArrayList<>();
        for (Object o : y.getList("effects", List.of())) if (o instanceof PotionEffect pe) effects.add(pe);
        return new PlayerSnapshot(items(y.getList("contents"), 41), items(y.getList("armor"), 4), null, mode,
                y.getDouble("health", 20), y.getInt("food", 20), (float) y.getDouble("saturation", 5),
                y.getInt("level", 0), (float) y.getDouble("exp", 0), effects, y.getBoolean("allow-flight", false));
    }

    private static ItemStack[] items(List<?> raw, int size) {
        if (raw == null) return new ItemStack[size];
        ItemStack[] out = new ItemStack[raw.size()];
        for (int i = 0; i < raw.size(); i++) out[i] = raw.get(i) instanceof ItemStack s ? s : null;
        return out;
    }
}

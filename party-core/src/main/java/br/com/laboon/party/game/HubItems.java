package br.com.laboon.party.game;

import br.com.laboon.party.config.Messages;
import br.com.laboon.party.util.Text;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Itens do hub (espera e intervalos): minigames, estatísticas e a cama de sair. Marcados por PDC. */
public final class HubItems {

    public static final String LEAVE = "leave";
    public static final String MINIGAMES = "minigames";
    public static final String STATS = "stats";
    private static NamespacedKey key;

    private HubItems() {
    }

    public static void init(Plugin plugin) {
        key = new NamespacedKey(plugin, "hub_item");
    }

    public static void give(Player p, Messages messages) {
        if (key == null) return;
        p.getInventory().setItem(0, item(Material.CAKE, "items.minigames", MINIGAMES, messages));
        p.getInventory().setItem(1, item(Material.SUNFLOWER, "items.stats", STATS, messages));
        p.getInventory().setItem(8, item(Material.RED_BED, "items.leave", LEAVE, messages));
    }

    private static ItemStack item(Material material, String path, String id, Messages messages) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Text.item(messages.raw(path + ".name")));
        meta.lore(Text.items(messages.list(path + ".lore")));
        meta.addItemFlags(ItemFlag.values());
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, id);
        stack.setItemMeta(meta);
        return stack;
    }

    /** Qual item do hub é este (ou null). */
    public static String of(ItemStack item) {
        if (key == null || item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }
}

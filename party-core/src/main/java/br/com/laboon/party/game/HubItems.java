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

/** Itens do hub (espera e intervalos): por enquanto, a cama de sair. Marcados por PDC. */
public final class HubItems {

    public static final String LEAVE = "leave";
    private static NamespacedKey key;

    private HubItems() {
    }

    public static void init(Plugin plugin) {
        key = new NamespacedKey(plugin, "hub_item");
    }

    public static void give(Player p, Messages messages) {
        if (key == null) return;
        ItemStack bed = new ItemStack(Material.RED_BED);
        ItemMeta meta = bed.getItemMeta();
        meta.displayName(Text.item(messages.raw("items.leave.name")));
        meta.lore(Text.items(messages.list("items.leave.lore")));
        meta.addItemFlags(ItemFlag.values());
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, LEAVE);
        bed.setItemMeta(meta);
        p.getInventory().setItem(8, bed);
    }

    /** Qual item do hub é este (ou null). */
    public static String of(ItemStack item) {
        if (key == null || item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }
}

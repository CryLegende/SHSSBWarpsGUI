package org.Cry_Legende.sHSSBWarpsGUI.utils;

import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.hooks.SkinHeads;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

/**
 * Objet de menu construit en une seule passe : toutes les données vont sur la même {@link ItemMeta}, copiée une fois à la
 * création et posée une fois par {@link #build()}.
 */
public class ItemStackBuilder {

    private final ItemStack itemStack;
    private ItemMeta itemMeta;

    public ItemStackBuilder(Material material) {
        this.itemStack = new ItemStack(material != null ? material : Material.STONE);
        this.itemMeta = this.itemStack.getItemMeta();
        if (this.itemMeta == null && material != Material.AIR) {
            SHSSBWarpsGUI.getInstance().getLogger().warning("ItemMeta est null pour le material: " + material.name() + ". L'item pourrait ne pas être correctement construit.");
            this.itemMeta = SHSSBWarpsGUI.getInstance().getServer().getItemFactory().getItemMeta(material);
        }
    }

    public ItemStackBuilder setName(String name) {
        if (itemMeta != null && name != null) {
            itemMeta.displayName(ChatUtils.component(name));
        }
        return this;
    }

    public ItemStackBuilder setLore(List<String> lore) {
        if (itemMeta != null) {
            itemMeta.lore(lore == null || lore.isEmpty() ? null : ChatUtils.components(lore));
        }
        return this;
    }

    /** Modèle personnalisé de l'objet ; sans effet pour une valeur nulle ou négative. */
    public ItemStackBuilder setCustomModelData(int data) {
        if (itemMeta != null && data > 0) {
            CustomModelDataComponent component = itemMeta.getCustomModelDataComponent();
            component.setFloats(List.of((float) data));
            itemMeta.setCustomModelDataComponent(component);
        }
        return this;
    }

    /** Objet qui brille : un enchantement caché. */
    public ItemStackBuilder glow() {
        if (itemMeta != null) {
            itemMeta.addEnchant(Enchantment.LUCK_OF_THE_SEA, 1, true);
            itemMeta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
        return this;
    }

    /** Tête d'un joueur avec son skin (SHSkins, voir {@link SkinHeads}) ; sans effet sur un objet qui n'est pas une tête. */
    public ItemStackBuilder skin(OfflinePlayer owner) {
        if (itemMeta instanceof SkullMeta skull && owner != null) {
            SkinHeads.apply(skull, owner);
        }
        return this;
    }

    /** Donnée du plugin écrite sur l'objet (action du bouton, commande, warp visé...). */
    public ItemStackBuilder setData(NamespacedKey key, String value) {
        if (itemMeta != null && key != null && value != null) {
            itemMeta.getPersistentDataContainer().set(key, PersistentDataType.STRING, value);
        }
        return this;
    }

    public ItemStack build() {
        if (itemMeta != null) {
            itemStack.setItemMeta(itemMeta);
        }
        return itemStack;
    }
}

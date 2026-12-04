package org.Cry_Legende.sHSSBWarpsGUI.utils;

import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;

import java.util.List;
import java.util.Set;

/**
 * Icône d'un warp telle qu'elle est enregistrée et montrée à chaque visiteur : l'objet garde son aspect (modèle,
 * couleurs, motifs, tête, brillance, description) mais perd son contenu (objets d'une boîte de shulker ou d'un sac,
 * pages d'un livre, projectiles chargés, décorations d'une carte, données des plugins). Sans cela, un objet chargé de
 * données mis en icône partirait dans le menu de chaque joueur qui ouvre les warps de l'île.
 */
public final class WarpIcons {

    private static final List<DataComponentType> CONTENTS = List.of(
        DataComponentTypes.CONTAINER,
        DataComponentTypes.BUNDLE_CONTENTS,
        DataComponentTypes.CHARGED_PROJECTILES,
        DataComponentTypes.WRITABLE_BOOK_CONTENT,
        DataComponentTypes.WRITTEN_BOOK_CONTENT,
        DataComponentTypes.CONTAINER_LOOT,
        DataComponentTypes.MAP_DECORATIONS,
        DataComponentTypes.RECIPES);

    private WarpIcons() {
    }

    /** Copie de l'icône sans son contenu ; l'objet d'origine n'est pas touché. */
    public static ItemStack clean(ItemStack icon) {
        if (icon == null || icon.getType().isAir()) {
            return icon;
        }
        ItemStack copy = icon.clone();
        for (DataComponentType type : CONTENTS) {
            if (copy.isDataOverridden(type)) {
                copy.resetData(type);
            }
        }
        copy.editMeta(meta -> {
            PersistentDataContainer data = meta.getPersistentDataContainer();
            for (NamespacedKey key : Set.copyOf(data.getKeys())) {
                data.remove(key);
            }
        });
        return copy;
    }
}

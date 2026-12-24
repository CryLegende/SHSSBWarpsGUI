package org.Cry_Legende.sHSSBWarpsGUI.gui;

import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfigManager;
import org.Cry_Legende.sHSSBWarpsGUI.config.ItemConfig;
import org.Cry_Legende.sHSSBWarpsGUI.config.WarpCategory;
import org.Cry_Legende.sHSSBWarpsGUI.managers.WarpManager;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ChatUtils;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpRules;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Choix d'une catégorie de warps. Ouvert par la liste, il la filtre ; ouvert par le menu de gestion d'un warp, il range ce warp.
 */
public class CategoriesGUI extends BaseGUI {

    private final MainWarpsGUI list;
    // warp à ranger, ou null pour filtrer la liste
    private final IslandWarp warp;

    /** Pour filtrer la liste. */
    public CategoriesGUI(SHSSBWarpsGUI plugin, Player viewer, MainWarpsGUI list) {
        super(plugin, viewer, plugin.getConfigManager().categoriesGuiConfig, plugin.getConfigManager().warpCategories, list);
        this.list = list;
        this.warp = null;
    }

    /** Pour ranger un warp. */
    public CategoriesGUI(SHSSBWarpsGUI plugin, Player viewer, IslandWarp warp, ManageWarpGUI manage) {
        super(plugin, viewer, plugin.getConfigManager().categoriesGuiConfig, plugin.getConfigManager().warpCategories, manage);
        this.list = null;
        this.warp = warp;
    }

    @Override
    protected String title() {
        return warp == null ? super.title() : plugin.getConfigManager().setting("categories-gui.title-assign");
    }

    @Override
    protected Map<String, String> menuPlaceholders() {
        return warp == null ? null : Map.of("%warp_name%", ChatUtils.plain(warp.getName(), 16));
    }

    @Override
    protected ItemStack createDynamicItem(Object data, OfflinePlayer placeholderContext, ItemConfig filterTemplate) {
        ConfigManager cfg = plugin.getConfigManager();
        WarpCategory category = (WarpCategory) data;
        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("%category_name%", category.name());
        ItemConfig template = filterTemplate;
        if (warp == null) {
            int count = 0;
            for (WarpManager.PlayerWarpData owner : list.everything()) {
                count += owner.count(category);
            }
            placeholders.put("%category_count%", cfg.text(count == 0 ? "placeholders.warps-none" : count == 1 ? "placeholders.warps-one" : "placeholders.warps-many")
                .replace("%count%", ConfigManager.money(count)));
        } else {
            Island island = warp.getIsland();
            UUID owner = island == null ? null : WarpRules.ownerOf(island);
            boolean current = owner != null && category.equals(plugin.getWarpCategories().of(owner, warp));
            template = current ? cfg.assignCurrentTemplate : cfg.assignCategoryTemplate;
        }

        List<String> lore = new ArrayList<>();
        for (String line : template.loreTemplate) {
            if ("%category_lore%".equals(line.strip())) {
                lore.addAll(category.lore());
            } else {
                lore.add(line);
            }
        }
        ItemConfig item = new ItemConfig("%category_icon%".equalsIgnoreCase(template.materialString) ? category.icon() : template.materialString,
            template.nameTemplate, lore, template.action, template.command, template.customModelData, template.glow, template.nbt, template.clickSound);
        return buildItemFromConfig(item, viewer, placeholders, Map.of(CATEGORY_KEY, category.id()), null);
    }

    /** Clic sur une catégorie : la liste ne montre plus qu'elle. */
    public void filter(String categoryId) {
        WarpCategory category = plugin.getWarpCategories().find(categoryId);
        if (list == null || category == null) return;
        list.showCategory(category);
        if (list.data().isEmpty()) {
            // une liste vide ne montrerait qu'un cadre : le joueur reste sur le choix
            list.showEverything();
            ChatUtils.sendMessage(viewer, plugin.getConfigManager().text("messages.category-empty").replace("%category%", category.name()));
            plugin.getConfigManager().play(viewer, "refus");
            return;
        }
        plugin.getConfigManager().play(viewer, "clic");
        list.open();
    }

    /** Clic sur une catégorie : le warp y est rangé, si le joueur peut toujours le modifier. */
    public void assign(Player player, String categoryId) {
        WarpCategory category = plugin.getWarpCategories().find(categoryId);
        if (warp == null || category == null) return;
        IslandWarp current = WarpRules.resolveForEdit(plugin, player, warp, WarpRules.Right.EDIT);
        if (current == null) {
            player.closeInventory();
            return;
        }
        WarpRules.setCategory(plugin, player, current, category);
        refreshList(WarpRules.ownerOf(current.getIsland()));
        goBack();
    }
}

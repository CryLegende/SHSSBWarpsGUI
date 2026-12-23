package org.Cry_Legende.sHSSBWarpsGUI.gui;

import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;
import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfigManager;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfiguredItem;
import org.Cry_Legende.sHSSBWarpsGUI.config.ItemConfig;
import org.Cry_Legende.sHSSBWarpsGUI.managers.FeaturedWarpsManager;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ChatUtils;
import org.Cry_Legende.sHSSBWarpsGUI.utils.PlayerNames;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpIcons;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpRules;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Warps d'une île : ceux que le joueur peut voir (les warps privés seulement pour les membres de l'île). Le menu est
 * toujours ouvert au nom du chef de l'île, même par un membre : visites et mises en avant sont rangées à son nom.
 */
public class PlayerSpecificWarpsGUI extends BaseGUI {

    private final OfflinePlayer warpOwnerOffline;

    /**
     * @param warpOwner   chef de l'île
     * @param previousGui menu de retour, ou null (menu ouvert par une commande : retour à la liste des warps)
     */
    public PlayerSpecificWarpsGUI(SHSSBWarpsGUI plugin, Player viewer, OfflinePlayer warpOwner, List<IslandWarp> warps, BaseGUI previousGui) {
        super(plugin, viewer, plugin.getConfigManager().playerWarpsGuiConfig, warps, previousGui);
        this.warpOwnerOffline = warpOwner;
    }

    public OfflinePlayer getWarpOwnerOffline() {
        return warpOwnerOffline;
    }

    @Override
    protected void createAndFillInventory() {
        if (guiConfig == null) {
            plugin.getLogger().severe("GuiConfig est null pour " + this.getClass().getSimpleName() + ". GUI non ouvert.");
            ChatUtils.sendMessage(viewer, plugin.getConfigManager().text("messages.player-warps-config-missing"));
            return;
        }

        Island island = WarpRules.islandOf(warpOwnerOffline.getUniqueId());

        Map<String, String> customPlaceholders = new HashMap<>();
        customPlaceholders.put("%target_player_name%", PlayerNames.of(warpOwnerOffline, plugin.getConfigManager().text("placeholders.unknown-player")));

        if (island != null) {
            customPlaceholders.put("%island_rating_formatted%", String.format(Locale.FRANCE, "%.1f ★", island.getTotalRating()));
            customPlaceholders.put("%island_level_formatted%", ConfigManager.money(island.getIslandLevel().longValue()));

            List<SuperiorPlayer> members = island.getIslandMembers(true);
            long onlineMembers = members.stream().filter(member -> {
                Player memberPlayer = member.asPlayer();
                if (memberPlayer != null) {
                    return viewer.canSee(memberPlayer);
                }
                return false;
            }).count();

            customPlaceholders.put("%island_members_online%", String.valueOf(onlineMembers));
            customPlaceholders.put("%island_members_max%", String.valueOf(members.size()));

        } else {
            customPlaceholders.put("%island_rating_formatted%", plugin.getConfigManager().text("placeholders.island-not-available"));
            customPlaceholders.put("%island_level_formatted%", plugin.getConfigManager().text("placeholders.island-not-available"));
            customPlaceholders.put("%island_members_online%", "0");
            customPlaceholders.put("%island_members_max%", "0");
        }

        String title = parsePlaceholders(guiConfig.title, warpOwnerOffline, customPlaceholders);
        inventory = Bukkit.createInventory(this, guiConfig.size, ChatUtils.component(title));

        if (guiConfig.staticItems != null) {
            for (ConfiguredItem configuredItem : guiConfig.staticItems) {
                if (configuredItem.itemConfig == null) continue;

                boolean ownerHead = "PLAYER_INFO_HEAD".equalsIgnoreCase(configuredItem.itemConfig.action);
                ItemStack itemStack = buildItemFromConfig(configuredItem.itemConfig, warpOwnerOffline, customPlaceholders, null,
                    ownerHead ? warpOwnerOffline : null);
                if (itemStack == null || itemStack.getType() == Material.AIR) continue;

                for (int slot : configuredItem.slots) {
                    if (slot >= 0 && slot < guiConfig.size) {
                        inventory.setItem(slot, itemStack.clone());
                    }
                }
            }
        }

        fillDynamicItems();
        updateNavigationButtonsState();
    }

    @Override
    protected ItemStack createDynamicItem(Object itemData, OfflinePlayer placeholderContext, ItemConfig baseItemConfig) {
        IslandWarp warp = (IslandWarp) itemData;
        ConfigManager cfgMgr = plugin.getConfigManager();
        boolean isThisWarpFeatured = plugin.getFeaturedWarpsManager().isFeatured(warpOwnerOffline.getUniqueId(), warp.getName());

        ItemConfig itemConfigToUse = isThisWarpFeatured && guiConfig.featuredDynamicItemTemplate != null ?
            guiConfig.featuredDynamicItemTemplate : baseItemConfig;

        Map<String, String> customPlaceholders = new HashMap<>();
        customPlaceholders.put("%warp_name%", warp.getName());
        customPlaceholders.put("%owner_name%", PlayerNames.of(warpOwnerOffline, cfgMgr.text("placeholders.unknown-player")));
        Location loc = warp.getLocation();
        customPlaceholders.put("%warp_x%", String.valueOf(loc.getBlockX()));
        customPlaceholders.put("%warp_y%", String.valueOf(loc.getBlockY()));
        customPlaceholders.put("%warp_z%", String.valueOf(loc.getBlockZ()));
        customPlaceholders.put("%world%", loc.getWorld() != null ? loc.getWorld().getName() : cfgMgr.text("placeholders.not-available"));

        int visitCount = plugin.getWarpVisitManager().getVisitCount(warpOwnerOffline.getUniqueId(), warp.getName());
        customPlaceholders.put("%warp_visit_count%", String.valueOf(visitCount));
        customPlaceholders.put("%warp_category%", WarpRules.categoryName(plugin, warpOwnerOffline.getUniqueId(), warp));

        List<String> warpDescriptionLines = new ArrayList<>();
        ItemStack ssbIcon = warp.getRawIcon();
        if (ssbIcon != null && ssbIcon.hasItemMeta()) {
            ItemMeta iconMeta = ssbIcon.getItemMeta();
            List<Component> iconLore = iconMeta == null ? null : iconMeta.lore();
            if (iconLore != null) {
                for (Component line : iconLore) {
                    warpDescriptionLines.add(ChatUtils.legacy(line));
                }
            }
        }
        for (int i = 0; i < 5; i++) {
            // Note: warpDescriptionLines contient déjà les couleurs car extrait de l'itemMeta existant ou coloré à la saisie
            customPlaceholders.put("%warp_description_line_" + (i + 1) + "%",
                i < warpDescriptionLines.size() ? ChatUtils.color(warpDescriptionLines.get(i)) : "");
        }
        if (warpDescriptionLines.isEmpty()) {
            customPlaceholders.put("%warp_description_line_1%", ChatUtils.color(cfgMgr.text("placeholders.no-description")));
        }

        if (isThisWarpFeatured) {
            FeaturedWarpsManager.FeaturedWarpEntry featuredEntry = plugin.getFeaturedWarpsManager().getFeaturedEntry(warpOwnerOffline.getUniqueId(), warp.getName());
            if (featuredEntry != null) {
                customPlaceholders.put("%feature_expiry_date%", cfgMgr.date(featuredEntry.expiryTimestamp));
                customPlaceholders.put("%feature_duration_formatted%", ConfigManager.formatDuration(featuredEntry.expiryTimestamp - System.currentTimeMillis(), cfgMgr.featuredDurationFormat));
            }
        }

        SuperiorPlayer ssbViewer = WarpRules.known(viewer.getUniqueId());
        ItemStack iconFromWarpSSB = ssbViewer != null ? warp.getIcon(ssbViewer) : warp.getRawIcon();

        // warp visé (et action du bouton), écrits sur l'objet en même temps que son nom et sa description
        Map<NamespacedKey, String> data = new HashMap<>(4);
        data.put(WARP_OWNER_KEY, warpOwnerOffline.getUniqueId().toString());
        data.put(WARP_NAME_KEY, warp.getName());
        if (itemConfigToUse.action != null && !itemConfigToUse.action.equals("NONE")) {
            data.put(ITEM_ACTION_KEY, itemConfigToUse.action);
        }

        ItemStack displayItem;

        if (iconFromWarpSSB != null && iconFromWarpSSB.getType() != Material.AIR) {
            // l'icône du warp garde son aspect (potion, bannière, tête...) sans son contenu ; nom et description du menu par-dessus
            displayItem = WarpIcons.clean(iconFromWarpSSB);

            String displayName = parsePlaceholders(itemConfigToUse.nameTemplate, placeholderContext, customPlaceholders);
            List<String> displayLore = parseLorePlaceholders(itemConfigToUse.loreTemplate, placeholderContext, customPlaceholders);

            ItemMeta meta = displayItem.getItemMeta();
            if (meta != null) {
                meta.displayName(ChatUtils.name(displayName));
                meta.lore(ChatUtils.components(displayLore));
                if (itemConfigToUse.glow) {
                    meta.addEnchant(org.bukkit.enchantments.Enchantment.UNBREAKING, 1, true);
                    meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                }
                PersistentDataContainer container = meta.getPersistentDataContainer();
                data.forEach((key, value) -> container.set(key, PersistentDataType.STRING, value));

                displayItem.setItemMeta(meta);
            }
        } else {
            // warp sans icône : objet du modèle de config.yml, complété une seule fois (le nom du warp et sa description ne
            // passent pas par PlaceholderAPI : placeholders du menu masqués, voir parsePlaceholders)
            displayItem = buildItemFromConfig(itemConfigToUse, placeholderContext, customPlaceholders, data, null);
        }

        return displayItem == null ? new ItemStack(Material.BARRIER) : displayItem;
    }

    /** Après une suppression : la liste des warps est relue, ou le joueur revient en arrière s'il n'en reste aucun. */
    public void refreshWarpsAndReopen() {
        // le menu principal (bouton « Retour ») garderait sinon le nombre de warps d'avant la suppression
        if (previousGui instanceof MainWarpsGUI mainGui) {
            mainGui.refreshOwner(warpOwnerOffline.getUniqueId());
        }
        Island island = WarpRules.islandOf(warpOwnerOffline.getUniqueId());
        if (island == null) {
            ChatUtils.sendMessage(viewer, plugin.getConfigManager().text("messages.island-no-longer-accessible"));
            goBack();
            return;
        }
        this.itemsToDisplay = WarpRules.visibleWarps(viewer, island);
        if (this.itemsToDisplay.isEmpty()) {
            ChatUtils.sendMessage(viewer, plugin.getConfigManager().text("messages.no-more-accessible-warps"));
            goBack();
        } else {
            int perPage = guiConfig.dynamicItemSlots == null ? 0 : guiConfig.dynamicItemSlots.size();
            if (perPage > 0 && currentPage * perPage >= this.itemsToDisplay.size()) {
                currentPage = Math.max(0, (this.itemsToDisplay.size() - 1) / perPage);
            }
            this.open();
        }
    }
}

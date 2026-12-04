package org.Cry_Legende.sHSSBWarpsGUI.gui;

import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfigManager;
import org.Cry_Legende.sHSSBWarpsGUI.config.ItemConfig;
import org.Cry_Legende.sHSSBWarpsGUI.hooks.SkinHeads;
import org.Cry_Legende.sHSSBWarpsGUI.managers.FavoritesManager;
import org.Cry_Legende.sHSSBWarpsGUI.managers.WarpManager;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ChatUtils;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpRules;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Liste des warps de tous les joueurs : une tête par chef d'île qui a au moins un warp public, et en haut la ligne des
 * favoris du joueur. Un shift-clic sur une tête ajoute ou retire le favori dans le menu ouvert, sans changer de page.
 */
public class MainWarpsGUI extends BaseGUI {

    public MainWarpsGUI(SHSSBWarpsGUI plugin, Player viewer, List<WarpManager.PlayerWarpData> warpsData) {
        super(plugin, viewer, plugin.getConfigManager().mainGuiConfig, warpsData, null);
    }

    @SuppressWarnings("unchecked")
    private List<WarpManager.PlayerWarpData> data() {
        return itemsToDisplay == null ? List.of() : (List<WarpManager.PlayerWarpData>) itemsToDisplay;
    }

    /** Chefs d'île de la liste, tels que le menu les montre. */
    public Set<UUID> shownOwners() {
        Set<UUID> owners = new HashSet<>();
        for (WarpManager.PlayerWarpData data : data()) {
            owners.add(data.getOwner().getUniqueId());
        }
        return owners;
    }

    /**
     * Met à jour la ligne d'un joueur après un changement de ses warps (suppression) : sans cela, le menu rouvert par
     * « Retour » garderait le nombre de warps d'avant. Le joueur disparaît de la liste s'il n'a plus de warp public.
     */
    public void refreshOwner(UUID ownerId) {
        if (itemsToDisplay == null) return;
        List<WarpManager.PlayerWarpData> data = new ArrayList<>(data());
        int index = -1;
        for (int i = 0; i < data.size(); i++) {
            if (data.get(i).getOwner().getUniqueId().equals(ownerId)) {
                index = i;
                break;
            }
        }
        if (index < 0) return;

        Island island = WarpRules.ownedIsland(ownerId);
        List<IslandWarp> publicWarps = island == null ? new ArrayList<>() : island.getIslandWarps().values().stream()
            .filter(warp -> !warp.hasPrivateFlag())
            .collect(Collectors.toList());

        if (publicWarps.isEmpty()) {
            data.remove(index);
        } else {
            WarpManager.PlayerWarpData old = data.get(index);
            boolean featured = publicWarps.stream().anyMatch(warp -> plugin.getFeaturedWarpsManager().isFeatured(ownerId, warp.getName()));
            data.set(index, new WarpManager.PlayerWarpData(old.getOwner(), old.getOwnerName(), publicWarps, old.isOnline(), featured));
        }
        itemsToDisplay = data;

        // la dernière page peut ne plus exister
        int perPage = guiConfig.dynamicItemSlots == null ? 0 : guiConfig.dynamicItemSlots.size();
        if (perPage > 0 && currentPage > 0 && currentPage * perPage >= data.size()) {
            currentPage = Math.max(0, (data.size() - 1) / perPage);
        }
    }

    @Override
    protected void createAndFillInventory() {
        super.createAndFillInventory();
        fillFavoritesRow();
    }

    /** Redessine le menu ouvert sans le rouvrir : même page, même titre. */
    public void redraw() {
        if (inventory == null) return;
        inventory.clear();
        fillStaticItems();
        fillDynamicItems();
        updateNavigationButtonsState();
        fillFavoritesRow();
    }

    /**
     * Ligne des favoris : les favoris du joueur que la liste montre (dans l'ordre de la liste), une tête par case. Rien
     * ne change dans la ligne tant qu'aucun favori n'est montré.
     */
    private void fillFavoritesRow() {
        List<UUID> favorites = plugin.getFavoritesManager().getFavorites(viewer.getUniqueId());
        if (favorites.isEmpty()) return;

        List<Integer> favSlots = plugin.getConfigManager().favoriteSlots;
        List<WarpManager.PlayerWarpData> shown = data().stream()
            .filter(d -> favorites.contains(d.getOwner().getUniqueId()))
            .limit(favSlots.size())
            .collect(Collectors.toList());
        if (shown.isEmpty()) return;

        ItemStack separator = buildItemFromConfig(plugin.getConfigManager().favoriteSeparatorConfig, viewer, null);
        for (int slot : plugin.getConfigManager().favoriteSeparatorSlots) {
            if (slot >= 0 && slot < inventory.getSize()) inventory.setItem(slot, separator);
        }

        for (int i = 0; i < shown.size(); i++) {
            int slot = favSlots.get(i);
            if (slot < 0 || slot >= inventory.getSize()) continue;
            WarpManager.PlayerWarpData data = shown.get(i);
            ItemConfig template = data.hasFeaturedWarp() && guiConfig.featuredDynamicItemTemplate != null
                ? guiConfig.featuredDynamicItemTemplate : guiConfig.dynamicItemTemplate;
            inventory.setItem(slot, createDynamicItem(data, data.getOwner(), template));
        }
    }

    /**
     * Shift-clic sur une tête : ajoute ou retire le favori, puis redessine le menu ouvert. Seuls les favoris que la
     * liste montre comptent dans la limite.
     */
    public void toggleFavorite(Player player, UUID target) {
        ConfigManager cfg = plugin.getConfigManager();
        if (player.getUniqueId().equals(target)) {
            ChatUtils.sendMessage(player, cfg.text("messages.favorite-self"));
            cfg.play(player, "refus");
            return;
        }
        Set<UUID> shown = shownOwners();
        FavoritesManager.Toggle result = plugin.getFavoritesManager().toggle(player.getUniqueId(), target, shown::contains);
        switch (result) {
            case ADDED -> {
                ChatUtils.sendMessage(player, cfg.msgFavoriteAdded);
                cfg.play(player, "clic");
            }
            case REMOVED -> {
                ChatUtils.sendMessage(player, cfg.msgFavoriteRemoved);
                cfg.play(player, "clic-off");
            }
            case FULL -> {
                ChatUtils.sendMessage(player, cfg.msgFavoriteFull.replace("%max%", String.valueOf(cfg.favoritesMaxCount)));
                cfg.play(player, "refus");
                return;
            }
        }
        redraw();
    }

    @Override
    protected ItemStack createDynamicItem(Object itemData, OfflinePlayer placeholderContext, ItemConfig baseItemConfig) {
        if (baseItemConfig == null) return new ItemStack(Material.BARRIER);

        WarpManager.PlayerWarpData playerData = (WarpManager.PlayerWarpData) itemData;

        Map<String, String> customPlaceholders = new HashMap<>();
        String ownerName = playerData.getOwnerName();
        customPlaceholders.put("%player_name%", ownerName != null ? ownerName : placeholderContext.getUniqueId().toString().substring(0, 8));
        customPlaceholders.put("%warp_count%", String.valueOf(playerData.getWarps().size()));

        String onlineStatus = plugin.getConfigManager().text("placeholders.offline");
        if (playerData.isOnline() && plugin.isVisibleOnline(viewer, playerData.getOwner().getUniqueId())) {
            onlineStatus = plugin.getConfigManager().text("placeholders.online");
        }
        customPlaceholders.put("%online_status%", onlineStatus);

        List<String> loreToUse = new ArrayList<>(baseItemConfig.loreTemplate);
        boolean isFavorite = plugin.getFavoritesManager().isFavorite(viewer.getUniqueId(), placeholderContext.getUniqueId());

        // « Dans vos favoris », puis l'instruction du shift-clic : mettre en favori, ou retirer
        if (isFavorite) {
            List<String> favIndicator = plugin.getConfigManager().loreLineFavorite;
            if (favIndicator != null && !favIndicator.isEmpty()) {
                loreToUse.addAll(favIndicator);
            }
            String msgRemove = plugin.getConfigManager().msgLoreShiftClickUnfavorite;
            if (msgRemove != null && !msgRemove.isEmpty()) {
                loreToUse.add(msgRemove);
            }
        } else {
            String msgAdd = plugin.getConfigManager().msgLoreShiftClickFavorite;
            if (msgAdd != null && !msgAdd.isEmpty()) {
                loreToUse.add(msgAdd);
            }
        }

        ItemConfig displayConfig = new ItemConfig(
            baseItemConfig.materialString,
            baseItemConfig.nameTemplate,
            loreToUse,
            baseItemConfig.action,
            baseItemConfig.command,
            baseItemConfig.customModelData,
            baseItemConfig.glow,
            baseItemConfig.nbt,
            baseItemConfig.clickSound
        ).generateDisplayInstance(
            parsePlaceholders(baseItemConfig.nameTemplate, placeholderContext, customPlaceholders),
            parseLorePlaceholders(loreToUse, placeholderContext, customPlaceholders)
        );

        ItemStack displayItem = buildItemFromConfig(displayConfig, placeholderContext, null);

        if (displayItem == null) return new ItemStack(Material.BARRIER);

        setItemPersistentData(displayItem, ITEM_ACTION_KEY, displayConfig.action);
        setItemPersistentData(displayItem, TARGET_PLAYER_UUID_KEY, placeholderContext.getUniqueId().toString());

        if (displayItem.getType() == Material.PLAYER_HEAD) {
            SkinHeads.apply(displayItem, placeholderContext);
        }

        return displayItem;
    }
}

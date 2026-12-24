package org.Cry_Legende.sHSSBWarpsGUI.gui;

import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfigManager;
import org.Cry_Legende.sHSSBWarpsGUI.config.ItemConfig;
import org.Cry_Legende.sHSSBWarpsGUI.config.WarpCategory;
import org.Cry_Legende.sHSSBWarpsGUI.managers.FavoritesManager;
import org.Cry_Legende.sHSSBWarpsGUI.managers.WarpManager;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ChatUtils;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpRules;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpSearch;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Liste des warps de tous les joueurs : une tête par chef d'île qui a au moins un warp public, et en haut la ligne des
 * favoris du joueur. Un shift-clic sur une tête ajoute ou retire le favori dans le menu ouvert, sans changer de page.
 * <p>
 * La même liste se filtre : une catégorie de warps, ou une recherche. Les favoris et leur limite portent toujours sur la liste
 * entière.
 */
public class MainWarpsGUI extends BaseGUI {

    /** Ligne de la description d'une tête remplacée par les noms des warps. */
    private static final String WARP_NAMES = "%warp_names%";

    private List<WarpManager.PlayerWarpData> everything;
    // au plus un filtre à la fois : une catégorie, ou une recherche et ce qu'elle a trouvé, par chef d'île
    private WarpCategory category;
    private String query;
    private Map<UUID, WarpSearch.Hit<UUID>> hits;

    public MainWarpsGUI(SHSSBWarpsGUI plugin, Player viewer, List<WarpManager.PlayerWarpData> warpsData) {
        super(plugin, viewer, plugin.getConfigManager().mainGuiConfig, warpsData, null);
        this.everything = warpsData == null ? List.of() : warpsData;
    }

    /** La liste entière, quel que soit le filtre. */
    public List<WarpManager.PlayerWarpData> everything() {
        return everything;
    }

    /** Ce que la liste montre en ce moment. */
    @SuppressWarnings("unchecked")
    public List<WarpManager.PlayerWarpData> data() {
        return itemsToDisplay == null ? List.of() : (List<WarpManager.PlayerWarpData>) itemsToDisplay;
    }

    /** Chefs d'île de la liste entière. */
    public Set<UUID> shownOwners() {
        Set<UUID> owners = new HashSet<>();
        for (WarpManager.PlayerWarpData data : everything) {
            owners.add(data.getOwner().getUniqueId());
        }
        return owners;
    }

    // ------------------------------------------------------------------ filtres

    public boolean isFiltered() {
        return category != null || query != null;
    }

    /** Toute la liste, sans filtre. */
    public void showEverything() {
        show(null, null, null);
    }

    /** Seulement les warps de cette catégorie. */
    public void showCategory(WarpCategory chosen) {
        show(chosen, null, null);
    }

    /** Les îles trouvées par une recherche, dans l'ordre où elle les donne. */
    public void showSearch(String typed, List<WarpSearch.Hit<UUID>> found) {
        Map<UUID, WarpSearch.Hit<UUID>> byOwner = new LinkedHashMap<>();
        found.forEach(hit -> byOwner.put(hit.value(), hit));
        show(null, typed, byOwner);
    }

    private void show(WarpCategory category, String query, Map<UUID, WarpSearch.Hit<UUID>> hits) {
        this.category = category;
        this.query = query;
        this.hits = hits;
        this.currentPage = 0;
        applyFilter();
    }

    private void applyFilter() {
        if (category != null) {
            List<WarpManager.PlayerWarpData> kept = new ArrayList<>();
            for (WarpManager.PlayerWarpData data : everything) {
                WarpManager.PlayerWarpData only = data.only(category, plugin.getFeaturedWarpsManager());
                if (only != null) kept.add(only);
            }
            // un warp mis en avant passe devant dans sa catégorie seulement ; le reste garde l'ordre de la liste
            kept.sort(Comparator.comparing((WarpManager.PlayerWarpData data) -> !data.hasFeaturedWarp()));
            itemsToDisplay = kept;
        } else if (hits != null) {
            Map<UUID, WarpManager.PlayerWarpData> byOwner = new HashMap<>();
            everything.forEach(data -> byOwner.put(data.getOwner().getUniqueId(), data));
            List<WarpManager.PlayerWarpData> found = new ArrayList<>();
            for (UUID owner : hits.keySet()) {
                WarpManager.PlayerWarpData data = byOwner.get(owner);
                if (data != null) found.add(data);
            }
            itemsToDisplay = found;
        } else {
            itemsToDisplay = everything;
        }
    }

    @Override
    protected String title() {
        ConfigManager cfg = plugin.getConfigManager();
        return category != null ? cfg.setting("main-gui.title-category") : query != null ? cfg.setting("main-gui.title-search") : super.title();
    }

    @Override
    protected Map<String, String> menuPlaceholders() {
        if (!isFiltered()) return null;
        ConfigManager cfg = plugin.getConfigManager();
        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("%category%", category == null ? "" : ChatUtils.plain(category.name()));
        placeholders.put("%query%", query == null ? "" : ChatUtils.plain(query, 16));
        placeholders.put("%filter%", category != null
            ? cfg.text("placeholders.filter-category").replace("%category%", category.name())
            : cfg.text("placeholders.filter-search").replace("%query%", ChatUtils.plain(query, 24)));
        return placeholders;
    }

    /** « Revoir tous les warps » n'est là que sur une liste filtrée. */
    @Override
    protected boolean shows(ItemConfig staticItem) {
        return isFiltered() || !"CLEAR_FILTER".equals(staticItem.action);
    }

    // ------------------------------------------------------------------ mise à jour

    /**
     * Met à jour la ligne d'un joueur après un changement de ses warps (suppression, catégorie, visibilité) : sans cela, le
     * menu rouvert par « Retour » garderait les warps d'avant. Le joueur disparaît de la liste s'il n'a plus de warp public.
     */
    public void refreshOwner(UUID ownerId) {
        List<WarpManager.PlayerWarpData> data = new ArrayList<>(everything);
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
            data.set(index, new WarpManager.PlayerWarpData(old.getOwner(), old.getOwnerName(), publicWarps,
                plugin.getWarpManager().categoriesOf(ownerId, publicWarps), old.isOnline(), featured));
        }
        everything = data;
        applyFilter();

        // la dernière page peut ne plus exister
        int perPage = guiConfig.dynamicItemSlots == null ? 0 : guiConfig.dynamicItemSlots.size();
        if (perPage > 0 && currentPage > 0 && currentPage * perPage >= data().size()) {
            currentPage = Math.max(0, (data().size() - 1) / perPage);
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
        List<WarpManager.PlayerWarpData> shown = everything.stream()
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

    // ------------------------------------------------------------------ têtes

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

        List<String> loreToUse = new ArrayList<>(baseItemConfig.loreTemplate.size() + 10);
        for (String line : baseItemConfig.loreTemplate) {
            if (WARP_NAMES.equals(line.strip())) {
                addWarpNames(loreToUse, playerData, customPlaceholders);
            } else {
                loreToUse.add(line);
            }
        }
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

        // modèle complété une seule fois (placeholders du menu masqués pendant PlaceholderAPI, voir parsePlaceholders)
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
        );

        ItemStack displayItem = buildItemFromConfig(displayConfig, placeholderContext, customPlaceholders,
            Map.of(ITEM_ACTION_KEY, displayConfig.action, TARGET_PLAYER_UUID_KEY, placeholderContext.getUniqueId().toString()),
            placeholderContext);

        return displayItem == null ? new ItemStack(Material.BARRIER) : displayItem;
    }

    /**
     * Noms des warps d'un chef d'île (main-gui.warp-names) : les trouvés par la recherche, puis les mis en avant, puis les plus
     * visités, et combien d'autres. Chaque nom reçoit son propre placeholder : tapé par un joueur, il n'est jamais lu par
     * PlaceholderAPI.
     */
    private void addWarpNames(List<String> lore, WarpManager.PlayerWarpData data, Map<String, String> placeholders) {
        ConfigManager.WarpNames names = plugin.getConfigManager().warpNames;
        UUID owner = data.getOwner().getUniqueId();
        WarpSearch.Hit<UUID> hit = hits == null ? null : hits.get(owner);
        if (hit != null && (hit.field() == WarpSearch.Field.MEMBER || hit.field() == WarpSearch.Field.ISLAND)) {
            lore.add((hit.field() == WarpSearch.Field.MEMBER ? names.matchMember() : names.matchIsland()).replace("%name%", "%match_name%"));
            placeholders.put("%match_name%", ChatUtils.plain(hit.text(), names.maxLength()));
        }
        Island island = data.getIsland();
        SuperiorPlayer visitor = WarpRules.known(viewer.getUniqueId());
        if (island != null && island.isLocked() && !WarpRules.seesPrivate(viewer, island)
            && (visitor == null || !WarpRules.entersLocked(visitor, island))) {
            lore.add(names.locked());
            return;
        }

        List<String> warps = new ArrayList<>(data.getWarps().size());
        for (IslandWarp warp : data.getWarps()) warps.add(warp.getName());
        warps.sort(Comparator.<String>comparingInt(name -> isMatch(hit, name) ? 0 : 1)
            .thenComparingInt(name -> plugin.getFeaturedWarpsManager().isFeatured(owner, name) ? 0 : 1)
            .thenComparingInt(name -> -plugin.getWarpVisitManager().getVisitCount(owner, name))
            .thenComparing(String.CASE_INSENSITIVE_ORDER));

        int shown = Math.min(warps.size(), names.max());
        for (int rank = 0; rank < shown; rank++) {
            String name = warps.get(rank);
            String line = isMatch(hit, name) ? names.matchLine()
                : plugin.getFeaturedWarpsManager().isFeatured(owner, name) ? names.featuredLine() : names.line();
            String key = "%warp_name_" + rank + "%";
            lore.add(line.replace("%warp_name%", key));
            placeholders.put(key, ChatUtils.plain(name, names.maxLength()));
        }
        int others = warps.size() - shown;
        if (others > 0) {
            lore.add((others == 1 ? names.moreOne() : names.more()).replace("%count%", String.valueOf(others)));
        }
    }

    /** Ce warp est trouvé par la recherche. */
    private static boolean isMatch(WarpSearch.Hit<UUID> hit, String warpName) {
        return hit != null && hit.warps().contains(warpName);
    }
}

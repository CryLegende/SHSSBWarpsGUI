package org.Cry_Legende.sHSSBWarpsGUI.gui;

import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.config.*;
import org.Cry_Legende.sHSSBWarpsGUI.managers.FeaturedWarpsManager;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ChatUtils;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ItemStackBuilder;
import org.Cry_Legende.sHSSBWarpsGUI.utils.PlayerChatInput;
import org.Cry_Legende.sHSSBWarpsGUI.utils.PlayerNames;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpRules;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

public class GuiListener implements Listener {

    private final SHSSBWarpsGUI plugin;

    public GuiListener(SHSSBWarpsGUI plugin) {
        this.plugin = plugin;
    }

    /**
     * Empêche le glisser-déposer (Drag) dans les menus personnalisés.
     * Cela évite que des items soient déposés dans les slots vides.
     */
    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        // getHolder(false) : pas d'instantané du bloc pour les coffres, cet événement passe pour tous les inventaires du serveur
        InventoryHolder holder = event.getInventory().getHolder(false);
        if (holder instanceof BaseGUI || holder instanceof ConfirmationGUICallbackHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        Player player = (Player) event.getWhoClicked();

        // Vérification de sécurité : Est-ce que l'inventaire ouvert (Top) est un de nos menus ?
        Inventory topInventory = event.getView().getTopInventory();
        // getHolder(false) : pas d'instantané du bloc pour les coffres, cet événement passe pour tous les clics du serveur
        InventoryHolder topHolder = topInventory.getHolder(false);
        boolean isOurGui = topHolder instanceof BaseGUI || topHolder instanceof ConfirmationGUICallbackHolder;

        if (isOurGui) {
            // On annule TOUT clic par défaut dès qu'un de nos menus est ouvert.
            // Cela protège contre le Shift-Clic depuis l'inventaire du bas vers le haut.
            event.setCancelled(true);
        } else {
            // Ce n'est pas notre menu, on laisse faire.
            return;
        }

        Inventory clickedInventory = event.getClickedInventory();
        // Si le joueur clique en dehors ou dans son propre inventaire (en bas), on s'arrête là (l'event est déjà annulé).
        if (clickedInventory == null || clickedInventory != topInventory) {
            return;
        }

        // --- Logique du clic dans le menu ---

        InventoryHolder holder = topHolder; // clickedInventory == topInventory à ce stade
        ItemStack clickedItem = event.getCurrentItem();

        if (clickedItem == null || clickedItem.getType() == Material.AIR) return;

        BaseGUI baseGuiInstance = null;
        ItemConfig itemFullConfig = null;
        GuiConfig currentGuiConfigFromBase = null;

        if (holder instanceof BaseGUI) {
            baseGuiInstance = (BaseGUI) holder;
            currentGuiConfigFromBase = baseGuiInstance.guiConfig;

            // shift-clic sur une tête de la liste : favori ajouté ou retiré dans le menu ouvert
            if (baseGuiInstance instanceof MainWarpsGUI mainGui && event.isShiftClick()) {
                String targetUUIDStr = baseGuiInstance.getItemPersistentData(clickedItem, BaseGUI.TARGET_PLAYER_UUID_KEY);
                if (targetUUIDStr != null) {
                    try {
                        mainGui.toggleFavorite(player, UUID.fromString(targetUUIDStr));
                    } catch (IllegalArgumentException ignored) {
                        // objet d'un autre plugin : rien à faire
                    }
                    return;
                }
            }

            if (currentGuiConfigFromBase != null && currentGuiConfigFromBase.staticItems != null) {
                for (ConfiguredItem ci : currentGuiConfigFromBase.staticItems) {
                    if (ci.slots.contains(event.getRawSlot())) {
                        itemFullConfig = ci.itemConfig;
                        break;
                    }
                }
            }
            if (itemFullConfig == null && currentGuiConfigFromBase != null && currentGuiConfigFromBase.dynamicItemSlots != null && currentGuiConfigFromBase.dynamicItemSlots.contains(event.getRawSlot())) {
                Object itemData = findDataForDynamicSlot(baseGuiInstance, event.getRawSlot());
                if (itemData != null) {
                    boolean isFeatured = baseGuiInstance.isDynamicItemFeatured(itemData);
                    itemFullConfig = isFeatured && currentGuiConfigFromBase.featuredDynamicItemTemplate != null ?
                        currentGuiConfigFromBase.featuredDynamicItemTemplate :
                        currentGuiConfigFromBase.dynamicItemTemplate;
                } else if (currentGuiConfigFromBase.dynamicItemTemplate != null) {
                    itemFullConfig = currentGuiConfigFromBase.dynamicItemTemplate;
                }
            }
        } else if (holder instanceof ConfirmationGUICallbackHolder) {
            baseGuiInstance = ((ConfirmationGUICallbackHolder) holder).previousGuiToList;
            if (baseGuiInstance != null) currentGuiConfigFromBase = baseGuiInstance.guiConfig;

            ConfigManager cfgMgr = plugin.getConfigManager();
            String actionPDC = baseGuiInstance != null ? baseGuiInstance.getItemPersistentData(clickedItem, BaseGUI.ITEM_ACTION_KEY) : null;

            if (actionPDC != null) {
                switch (actionPDC) {
                    case "CONFIRM_FEATURE_THIS_WARP":
                        itemFullConfig = cfgMgr.featureWarpButtonConfig;
                        break;
                    case "CONFIRM_UNFEATURE_THIS_WARP":
                        itemFullConfig = cfgMgr.unfeatureWarpButtonConfig;
                        break;
                    case "DO_DELETE_WARP":
                        itemFullConfig = new ItemConfig("RED_WOOL", "Suppr", Collections.emptyList(), "DO_DELETE_WARP", null, 0, false, null, null);
                        break;
                    case "BACK_FROM_CONFIRM_TO_PREVIOUS":
                    case "BACK":
                        List<String> cancelLore = cfgMgr.itemCancelLoreFeatureConfirmGui;
                        String cancelName = cfgMgr.itemCancelNameFeatureConfirmGui;
                        itemFullConfig = new ItemConfig("BARRIER", cancelName, cancelLore, actionPDC, null, 0, false, null, null);
                        break;
                }
            }
        }

        if (baseGuiInstance == null && !(holder instanceof ConfirmationGUICallbackHolder)) {
            return;
        }

        String action = null;
        BaseGUI pdcContext = baseGuiInstance;
        if (holder instanceof ConfirmationGUICallbackHolder) {
            pdcContext = ((ConfirmationGUICallbackHolder) holder).previousGuiToList;
        }

        if (pdcContext != null) {
            action = pdcContext.getItemPersistentData(clickedItem, BaseGUI.ITEM_ACTION_KEY);
        }

        // Son du clic : celui de l'objet (click-sound), sinon celui du menu (default-click-sound), sinon celui de la charte
        // pour cette action (sons.navigation). Un décor (action NONE) ne fait aucun bruit ; les actions dont le résultat
        // peut échouer (téléportation, achat, suppression) jouent le leur une fois le résultat connu.
        SoundConfig soundToPlay = null;
        if (itemFullConfig != null && itemFullConfig.clickSound != null) {
            soundToPlay = itemFullConfig.clickSound;
        } else if (currentGuiConfigFromBase != null && currentGuiConfigFromBase.defaultClickSound != null) {
            soundToPlay = currentGuiConfigFromBase.defaultClickSound;
        }
        if (action != null && !action.equalsIgnoreCase("NONE")) {
            if (soundToPlay != null) {
                if (soundToPlay.sound != null) {
                    player.playSound(player.getLocation(), soundToPlay.sound, soundToPlay.volume, soundToPlay.pitch);
                }
            } else if (clickSoundCategory(action, event.getClick()) != null) {
                plugin.getConfigManager().play(player, clickSoundCategory(action, event.getClick()));
            }
        }

        if (action == null || action.equalsIgnoreCase("NONE")) {
            return;
        }

        BaseGUI guiContextForActionHandler = (holder instanceof BaseGUI) ? (BaseGUI) holder :
            ((holder instanceof ConfirmationGUICallbackHolder) ? ((ConfirmationGUICallbackHolder) holder).previousGuiToList : null);


        if (guiContextForActionHandler == null &&
            !action.toUpperCase(Locale.ROOT).startsWith("CONFIRM_") &&
            !action.equalsIgnoreCase("BACK_FROM_CONFIRM_TO_PREVIOUS") &&
            !action.equalsIgnoreCase("CLOSE_GUI") &&
            !action.equalsIgnoreCase("DO_DELETE_WARP")
        ) {
            plugin.getLogger().severe("Impossible d'exécuter l'action '" + action + "' car le contexte du GUI (guiContextForActionHandler) est perdu.");
            return;
        }

        if (!action.toUpperCase(Locale.ROOT).startsWith("CONFIRM_") && !action.equalsIgnoreCase("DO_DELETE_WARP")) {
            if (PlayerChatInput.hasPendingAction(player)) {
                PlayerChatInput.clearPendingAction(player);
                ChatUtils.sendMessage(player, plugin.getConfigManager().msgPendingInputActionCancelled);
            }
            if (plugin.getWarpDialogs() != null) {
                plugin.getWarpDialogs().cancel(player);
            }
        }

        switch (action.toUpperCase(Locale.ROOT)) {
            case "PREVIOUS_PAGE":
                if (guiContextForActionHandler != null) guiContextForActionHandler.previousPage();
                break;
            case "NEXT_PAGE":
                if (guiContextForActionHandler != null) guiContextForActionHandler.nextPage();
                break;
            case "BACK":
            case "BACK_TO_MAIN_WARPS_GUI":
                if (guiContextForActionHandler != null) guiContextForActionHandler.goBack();
                break;
            case "CLOSE_GUI":
                player.closeInventory();
                break;
            case "OPEN_PLAYER_WARPS":
                if (guiContextForActionHandler != null)
                    handleOpenPlayerWarps(player, clickedItem, guiContextForActionHandler);
                break;
            case "PLAYER_INFO_HEAD":
                break;
            case "TELEPORT_TO_WARP":
                if (guiContextForActionHandler != null) {
                    if (event.getClick() == ClickType.LEFT) {
                        handleTeleportWarp(player, clickedItem, guiContextForActionHandler);
                    } else if (event.getClick() == ClickType.RIGHT && guiContextForActionHandler instanceof PlayerSpecificWarpsGUI) {
                        handleOpenManageWarpGUI(player, clickedItem, (PlayerSpecificWarpsGUI) guiContextForActionHandler);
                    }
                }
                break;
            case "COMMAND":
                String command = guiContextForActionHandler != null ? guiContextForActionHandler.getItemPersistentData(clickedItem, BaseGUI.ITEM_COMMAND_KEY) : null;
                if (command == null && itemFullConfig != null) command = itemFullConfig.command;

                if (command != null && !command.isEmpty()) {
                    final String finalCommand = plugin.getPapiHook().setPlaceholders(player, command);
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (finalCommand.startsWith("console:"))
                            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), finalCommand.substring(8).trim());
                        else player.performCommand(finalCommand.trim());
                    });
                }
                break;
            case "OPEN_CATEGORIES":
                if (guiContextForActionHandler instanceof MainWarpsGUI list) {
                    new CategoriesGUI(plugin, player, list).open();
                }
                break;
            case "FILTER_CATEGORY":
                if (guiContextForActionHandler instanceof CategoriesGUI categories) {
                    categories.filter(categories.getItemPersistentData(clickedItem, BaseGUI.CATEGORY_KEY));
                }
                break;
            case "SET_WARP_CATEGORY":
                if (guiContextForActionHandler instanceof CategoriesGUI categories) {
                    categories.assign(player, categories.getItemPersistentData(clickedItem, BaseGUI.CATEGORY_KEY));
                }
                break;
            case "SEARCH_WARPS":
                if (guiContextForActionHandler instanceof MainWarpsGUI list) {
                    plugin.getWarpSearches().ask(player, list);
                }
                break;
            case "CLEAR_FILTER":
                if (guiContextForActionHandler instanceof MainWarpsGUI list) {
                    list.showEverything();
                    list.open();
                }
                break;
            case "RANDOM_WARP":
                if (guiContextForActionHandler instanceof MainWarpsGUI list) {
                    plugin.getRandomWarps().go(player, list.data());
                }
                break;
            case "EDIT_WARP_ICON":
            case "EDIT_WARP_NAME":
            case "EDIT_WARP_DESCRIPTION":
            case "EDIT_WARP_LOCATION":
            case "EDIT_WARP_CATEGORY":
            case "TOGGLE_WARP_PRIVACY":
            case "DELETE_WARP_CONFIRM":
                if (guiContextForActionHandler instanceof ManageWarpGUI) {
                    ((ManageWarpGUI) guiContextForActionHandler).handleManageAction(player, action, clickedItem);
                }
                break;
            case "MANAGE_WARP_FEATURE":
                if (guiContextForActionHandler instanceof ManageWarpGUI) {
                    handleManageFeatureClick(player, clickedItem, guiContextForActionHandler);
                }
                break;
            case "CONFIRM_FEATURE_THIS_WARP":
            case "CONFIRM_UNFEATURE_THIS_WARP":
                if (holder instanceof ConfirmationGUICallbackHolder && guiContextForActionHandler != null) {
                    handleFeatureWarpAction(player, clickedItem, guiContextForActionHandler, action.equalsIgnoreCase("CONFIRM_FEATURE_THIS_WARP"));
                }
                break;
            case "DO_DELETE_WARP":
                if (holder instanceof ConfirmationGUICallbackHolder && guiContextForActionHandler instanceof ManageWarpGUI) {
                    ((ManageWarpGUI) guiContextForActionHandler).handleManageAction(player, action, clickedItem);
                }
                break;
            case "BACK_FROM_CONFIRM_TO_PREVIOUS":
                if (holder instanceof ConfirmationGUICallbackHolder && guiContextForActionHandler != null) {
                    guiContextForActionHandler.open();
                } else {
                    player.closeInventory();
                }
                break;
            default:
                break;
        }
    }

    /**
     * Catégorie de la charte jouée au clic d'une action, ou null quand le résultat joue son propre son (ouverture des
     * warps d'un joueur ou du menu de gestion, téléportation : son de navigation, d'arrivée ou de refus selon le cas).
     */
    private static String clickSoundCategory(String action, ClickType click) {
        switch (action.toUpperCase(Locale.ROOT)) {
            case "PREVIOUS_PAGE":
            case "NEXT_PAGE":
            case "BACK":
            case "BACK_TO_MAIN_WARPS_GUI":
            case "BACK_FROM_CONFIRM_TO_PREVIOUS":
            case "CLOSE_GUI":
            case "COMMAND":
            case "DELETE_WARP_CONFIRM":
            case "MANAGE_WARP_FEATURE":
            case "EDIT_WARP_NAME":
            case "EDIT_WARP_DESCRIPTION":
            case "EDIT_WARP_CATEGORY":
            case "OPEN_CATEGORIES":
            case "SEARCH_WARPS":
                return "navigation";
            case "CLEAR_FILTER":
                return "clic-off";
            default:
                return null;
        }
    }

    private Object findDataForDynamicSlot(BaseGUI gui, int rawSlot) {
        if (gui == null || gui.itemsToDisplay == null || gui.guiConfig == null || gui.guiConfig.dynamicItemSlots == null)
            return null;
        int itemsPerPage = gui.guiConfig.dynamicItemSlots.size();
        if (itemsPerPage == 0) return null;

        int dynamicSlotListIndex = -1;
        for (int i = 0; i < gui.guiConfig.dynamicItemSlots.size(); i++) {
            if (gui.guiConfig.dynamicItemSlots.get(i) == rawSlot) {
                dynamicSlotListIndex = i;
                break;
            }
        }
        if (dynamicSlotListIndex != -1) {
            int dataIndex = gui.currentPage * itemsPerPage + dynamicSlotListIndex;
            if (dataIndex >= 0 && dataIndex < gui.itemsToDisplay.size()) {
                return gui.itemsToDisplay.get(dataIndex);
            }
        }
        return null;
    }

    private void handleOpenManageWarpGUI(Player player, ItemStack clickedWarpItem, PlayerSpecificWarpsGUI previousWarpListGui) {
        ConfigManager cfgMgr = plugin.getConfigManager();
        UUID ownerUUID = uuid(previousWarpListGui.getItemPersistentData(clickedWarpItem, BaseGUI.WARP_OWNER_KEY));
        String warpNameStr = previousWarpListGui.getItemPersistentData(clickedWarpItem, BaseGUI.WARP_NAME_KEY);
        if (ownerUUID == null || warpNameStr == null) {
            ChatUtils.sendMessage(player, cfgMgr.msgGenericError);
            cfgMgr.play(player, "refus");
            return;
        }
        Island island = WarpRules.islandOf(ownerUUID);
        if (island == null) {
            ChatUtils.sendMessage(player, cfgMgr.msgIslandNotFound);
            cfgMgr.play(player, "refus");
            return;
        }
        if (!WarpRules.belongs(player, island)) {
            ChatUtils.sendMessage(player, cfgMgr.msgNotYourWarp.replace("%warp_name%", warpNameStr));
            cfgMgr.play(player, "refus");
            return;
        }
        IslandWarp warpToManage = island.getWarp(warpNameStr);
        if (warpToManage == null) {
            ChatUtils.sendMessage(player, cfgMgr.msgWarpNotFound.replace("%warp_name%", warpNameStr));
            cfgMgr.play(player, "refus");
            return;
        }
        // un rang qui ne peut ni modifier ni supprimer n'a rien à faire dans ce menu
        if (!WarpRules.canManage(player, island, WarpRules.Right.DELETE)
            && !WarpRules.checkRight(plugin, player, island, WarpRules.Right.EDIT)) {
            cfgMgr.play(player, "refus");
            return;
        }
        cfgMgr.play(player, "navigation");
        new ManageWarpGUI(plugin, player, warpToManage, previousWarpListGui).open();
    }

    private void handleOpenPlayerWarps(Player player, ItemStack clickedItem, BaseGUI currentGui) {
        UUID ownerUUID = uuid(currentGui.getItemPersistentData(clickedItem, BaseGUI.TARGET_PLAYER_UUID_KEY));
        if (ownerUUID != null) {
            openPlayerWarps(player, ownerUUID, currentGui);
        }
    }

    /**
     * Ouvre les warps de l'île de ce chef, avec {@code currentGui} comme menu de retour.
     *
     * @return false si l'île ou ses warps ne sont plus là : le joueur sait pourquoi
     */
    public boolean openPlayerWarps(Player player, UUID ownerUUID, BaseGUI currentGui) {
        ConfigManager cfgMgr = plugin.getConfigManager();
        Island island = WarpRules.ownedIsland(ownerUUID);
        if (island == null) {
            ChatUtils.sendMessage(player, cfgMgr.text("messages.island-no-longer-accessible"));
            cfgMgr.play(player, "refus");
            return false;
        }
        List<IslandWarp> warps = WarpRules.visibleWarps(player, island);
        if (warps.isEmpty()) {
            ChatUtils.sendMessage(player, cfgMgr.text("messages.no-accessible-warps"));
            cfgMgr.play(player, "refus");
            return false;
        }
        cfgMgr.play(player, "navigation");
        new PlayerSpecificWarpsGUI(plugin, player, Bukkit.getOfflinePlayer(ownerUUID), warps, currentGui).open();
        return true;
    }

    private void handleTeleportWarp(Player player, ItemStack clickedItem, BaseGUI guiContext) {
        UUID ownerUUID = uuid(guiContext.getItemPersistentData(clickedItem, BaseGUI.WARP_OWNER_KEY));
        String warpName = guiContext.getItemPersistentData(clickedItem, BaseGUI.WARP_NAME_KEY);
        handleTeleportWarpLogic(player, ownerUUID, warpName);
    }

    /**
     * Clic gauche sur un warp : warp privé (réservé aux membres de l'île), île fermée ou joueur banni sont refusés ; sinon
     * la téléportation de SuperiorSkyblock2 part, avec son délai annulé si le joueur bouge. La visite est comptée et le
     * son d'arrivée joué quand le joueur arrive au warp.
     */
    private void handleTeleportWarpLogic(Player player, UUID ownerUUID, String warpName) {
        ConfigManager cfgMgr = plugin.getConfigManager();
        if (ownerUUID == null || warpName == null) {
            ChatUtils.sendMessage(player, cfgMgr.msgGenericError);
            cfgMgr.play(player, "refus");
            return;
        }
        Island island = WarpRules.islandOf(ownerUUID);
        if (island == null) {
            ChatUtils.sendMessage(player, cfgMgr.msgIslandNotFound);
            cfgMgr.play(player, "refus");
            return;
        }
        IslandWarp targetWarp = island.getWarp(warpName);
        if (targetWarp == null) {
            ChatUtils.sendMessage(player, cfgMgr.msgWarpNotFound.replace("%warp_name%", warpName));
            cfgMgr.play(player, "refus");
            return;
        }
        SuperiorPlayer sPlayer = WarpRules.known(player.getUniqueId());
        if (sPlayer == null) {
            ChatUtils.sendMessage(player, cfgMgr.msgGenericError);
            cfgMgr.play(player, "refus");
            return;
        }
        boolean bypass = player.hasPermission("superior.admin.bypass");
        boolean member = island.isMember(sPlayer);
        if (targetWarp.hasPrivateFlag() && !member && !bypass) {
            ChatUtils.sendMessage(player, cfgMgr.text("messages.warp-private"));
            cfgMgr.play(player, "refus");
            return;
        }
        if (island.isLocked() && !bypass && !WarpRules.entersLocked(sPlayer, island)) {
            ChatUtils.sendMessage(player, cfgMgr.text("messages.island-locked"));
            cfgMgr.play(player, "refus");
            return;
        }
        if (island.isBanned(sPlayer) && !bypass) {
            ChatUtils.sendMessage(player, cfgMgr.text("messages.island-banned"));
            cfgMgr.play(player, "refus");
            return;
        }

        player.closeInventory();
        plugin.warpHere(sPlayer, island, targetWarp, () -> {
            plugin.getWarpVisitManager().incrementVisitCount(player, targetWarp);
            cfgMgr.play(player, "teleportation");
        });
    }

    /** Seul le chef de l'île met ses warps en avant, ou le staff pour lui. */
    private static boolean mayFeature(Player player, UUID owner) {
        return player.getUniqueId().equals(owner) || player.hasPermission("shssbwarpsgui.admin.featureothers");
    }

    /** UUID écrit sur un objet du menu, ou null. */
    private static UUID uuid(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public void handleManageFeatureClick(Player player, ItemStack clickedWarpItem, BaseGUI currentWarpListOrManageGui) {
        ConfigManager cfgMgr = plugin.getConfigManager();
        if (!cfgMgr.featuredEnabled) {
            ChatUtils.sendMessage(player, cfgMgr.text("messages.featured-disabled"));
            cfgMgr.play(player, "refus");
            return;
        }

        String ownerUUIDString = currentWarpListOrManageGui.getItemPersistentData(clickedWarpItem, BaseGUI.WARP_OWNER_KEY);
        String warpName = currentWarpListOrManageGui.getItemPersistentData(clickedWarpItem, BaseGUI.WARP_NAME_KEY);
        UUID ownerUUID = uuid(ownerUUIDString);

        if (ownerUUID == null || warpName == null) {
            ChatUtils.sendMessage(player, cfgMgr.msgGenericError);
            cfgMgr.play(player, "refus");
            return;
        }

        if (!mayFeature(player, ownerUUID)) {
            ChatUtils.sendMessage(player, cfgMgr.msgNoPermissionFeature);
            cfgMgr.play(player, "refus");
            return;
        }

        OfflinePlayer warpOwner = Bukkit.getOfflinePlayer(ownerUUID);
        FeaturedWarpsManager fwm = plugin.getFeaturedWarpsManager();
        FeaturedWarpsManager.FeaturedWarpEntry currentFeatureEntry = fwm.getFeaturedEntry(ownerUUID, warpName);
        boolean isCurrentlyFeatured = currentFeatureEntry != null && !currentFeatureEntry.isExpired();

        String confirmGuiTitle = isCurrentlyFeatured ? cfgMgr.titleUnfeatureConfirmGui : cfgMgr.titleFeatureConfirmGui;
        Inventory confirmInv = Bukkit.createInventory(new ConfirmationGUICallbackHolder(currentWarpListOrManageGui), cfgMgr.confirmGuiSize, ChatUtils.component(confirmGuiTitle));

        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("%warp_name%", warpName);
        placeholders.put("%owner_name%", PlayerNames.of(warpOwner, cfgMgr.text("placeholders.unknown-player")));
        placeholders.put("%cost%", ConfigManager.money(cfgMgr.featuredCost));
        placeholders.put("%feature_duration_formatted%", ConfigManager.formatDuration(cfgMgr.featuredDurationMillis, cfgMgr.featuredDurationFormat));
        String currency = plugin.getVaultHook().getEconomy() != null ? plugin.getVaultHook().getEconomy().currencyNamePlural() : "";
        placeholders.put("%vault_currency_name_plural%", currency != null ? currency : "");

        if (isCurrentlyFeatured && currentFeatureEntry != null) {
            placeholders.put("%feature_expiry_date%", cfgMgr.date(currentFeatureEntry.expiryTimestamp));
        } else {
            placeholders.put("%feature_expiry_date%", cfgMgr.text("placeholders.never"));
        }

        ItemConfig buttonConfigSrc = isCurrentlyFeatured ? cfgMgr.unfeatureWarpButtonConfig : cfgMgr.featureWarpButtonConfig;
        if (buttonConfigSrc == null) {
            ChatUtils.sendMessage(player, cfgMgr.text("messages.feature-button-error"));
            return;
        }

        // modèle complété une seule fois : le nom du warp ne passe jamais par PlaceholderAPI (voir parsePlaceholders)
        ItemStack confirmButton = currentWarpListOrManageGui.buildItemFromConfig(buttonConfigSrc, player, placeholders,
            Map.of(BaseGUI.WARP_OWNER_KEY, ownerUUIDString, BaseGUI.WARP_NAME_KEY, warpName), null);

        ItemStack cancelButton = new ItemStackBuilder(cfgMgr.material(cfgMgr.confirmGuiFeatureCancelMaterial, Material.BARRIER))
            .setName(currentWarpListOrManageGui.parsePlaceholders(cfgMgr.itemCancelNameFeatureConfirmGui, player, placeholders))
            .setLore(currentWarpListOrManageGui.parseLorePlaceholders(cfgMgr.itemCancelLoreFeatureConfirmGui, player, placeholders))
            .setData(BaseGUI.ITEM_ACTION_KEY, "BACK_FROM_CONFIRM_TO_PREVIOUS")
            .build();

        confirmInv.setItem(cfgMgr.confirmGuiConfirmSlot, confirmButton);
        confirmInv.setItem(cfgMgr.confirmGuiCancelSlot, cancelButton);

        ItemStack filler = new ItemStack(cfgMgr.material(cfgMgr.confirmGuiFillerMaterial, Material.GRAY_STAINED_GLASS_PANE));
        ItemMeta fillerMeta = filler.getItemMeta();
        if (fillerMeta != null) {
            fillerMeta.displayName(ChatUtils.component(" "));
            filler.setItemMeta(fillerMeta);
        }
        for (int i = 0; i < confirmInv.getSize(); i++) {
            if (confirmInv.getItem(i) == null) confirmInv.setItem(i, filler);
        }
        player.openInventory(confirmInv);
    }

    static class ConfirmationGUICallbackHolder implements InventoryHolder {
        public final BaseGUI previousGuiToList;

        public ConfirmationGUICallbackHolder(BaseGUI previousGuiToList) {
            this.previousGuiToList = previousGuiToList;
        }

        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    private void handleFeatureWarpAction(Player player, ItemStack clickedItem, BaseGUI previousGuiToList, boolean isFeaturing) {
        ConfigManager cfgMgr = plugin.getConfigManager();
        FeaturedWarpsManager fwm = plugin.getFeaturedWarpsManager();

        String warpName = previousGuiToList.getItemPersistentData(clickedItem, BaseGUI.WARP_NAME_KEY);
        UUID ownerUUID = uuid(previousGuiToList.getItemPersistentData(clickedItem, BaseGUI.WARP_OWNER_KEY));

        if (ownerUUID == null || warpName == null) {
            ChatUtils.sendMessage(player, cfgMgr.msgGenericError);
            cfgMgr.play(player, "refus");
            previousGuiToList.open();
            return;
        }
        // fermée, ou permission retirée, pendant que la confirmation était ouverte
        String refusal = isFeaturing && !cfgMgr.featuredEnabled ? cfgMgr.text("messages.featured-disabled")
            : !mayFeature(player, ownerUUID) ? cfgMgr.msgNoPermissionFeature : null;
        if (refusal != null) {
            ChatUtils.sendMessage(player, refusal);
            cfgMgr.play(player, "refus");
            previousGuiToList.open();
            return;
        }
        OfflinePlayer warpOwner = Bukkit.getOfflinePlayer(ownerUUID);

        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("%warp_name%", warpName);
        placeholders.put("%owner_name%", PlayerNames.of(warpOwner, cfgMgr.text("placeholders.unknown-player")));
        placeholders.put("%cost%", ConfigManager.money(cfgMgr.featuredCost));
        placeholders.put("%duration%", ConfigManager.formatDuration(cfgMgr.featuredDurationMillis, cfgMgr.featuredDurationFormat));
        String currency = plugin.getVaultHook().getEconomy() != null ? plugin.getVaultHook().getEconomy().currencyNamePlural() : "";
        placeholders.put("%vault_currency_name_plural%", currency != null ? currency : "");
        FeaturedWarpsManager.FeaturedWarpEntry currentEntry = fwm.getFeaturedEntry(ownerUUID, warpName);
        if (currentEntry != null && !currentEntry.isExpired()) {
            placeholders.put("%feature_expiry_date%", cfgMgr.date(currentEntry.expiryTimestamp));
        } else {
            placeholders.put("%feature_expiry_date%", cfgMgr.text("placeholders.not-available"));
        }

        if (isFeaturing) {
            // le warp a pu disparaître ou devenir privé, ou l'île changer de chef, depuis l'ouverture du menu : un warp absent
            // de la liste ne se paie pas, et une mise en avant au nom d'un ancien chef ne se verrait nulle part
            Island island = WarpRules.ownedIsland(ownerUUID);
            IslandWarp warp = island == null ? null : island.getWarp(warpName);
            if (warp == null) {
                ChatUtils.sendMessage(player, cfgMgr.msgWarpNotFound.replace("%warp_name%", warpName));
                cfgMgr.play(player, "refus");
                previousGuiToList.open();
                return;
            }
            if (warp.hasPrivateFlag()) {
                ChatUtils.sendMessage(player, parsePlaceholdersForPlayer(cfgMgr.msgFeaturePrivateWarp, player, placeholders));
                cfgMgr.play(player, "refus");
                previousGuiToList.open();
                return;
            }
            if (currentEntry != null && !currentEntry.isExpired()) {
                ChatUtils.sendMessage(player, parsePlaceholdersForPlayer(cfgMgr.msgAlreadyFeatured, player, placeholders));
                cfgMgr.play(player, "refus");
                if (previousGuiToList != null) previousGuiToList.open();
                else player.closeInventory();
                return;
            }
            if (cfgMgr.featuredCost > 0) {
                if (!plugin.getVaultHook().hasEnough(player, cfgMgr.featuredCost)) {
                    ChatUtils.sendMessage(player, parsePlaceholdersForPlayer(cfgMgr.msgNotEnoughMoney, player, placeholders));
                    cfgMgr.play(player, "refus");
                    if (previousGuiToList != null) previousGuiToList.open();
                    else player.closeInventory();
                    return;
                }
                if (!plugin.getVaultHook().withdraw(player, cfgMgr.featuredCost)) {
                    ChatUtils.sendMessage(player, cfgMgr.text("messages.withdraw-error"));
                    cfgMgr.play(player, "refus");
                    if (previousGuiToList != null) previousGuiToList.open();
                    else player.closeInventory();
                    return;
                }
            }
            fwm.addFeaturedWarp(ownerUUID, warpName);
            ChatUtils.sendMessage(player, parsePlaceholdersForPlayer(cfgMgr.msgFeaturedSuccess, player, placeholders));
            cfgMgr.play(player, "validation");
        } else { // Unfeaturing
            if (currentEntry == null || currentEntry.isExpired()) {
                ChatUtils.sendMessage(player, parsePlaceholdersForPlayer(cfgMgr.msgNotFeatured, player, placeholders));
                cfgMgr.play(player, "refus");
                if (previousGuiToList != null) previousGuiToList.open();
                else player.closeInventory();
                return;
            }
            fwm.removeFeaturedWarp(ownerUUID, warpName);
            ChatUtils.sendMessage(player, parsePlaceholdersForPlayer(cfgMgr.msgFeaturedRemoved, player, placeholders));
            cfgMgr.play(player, "validation");
        }

        if (previousGuiToList != null) {
            previousGuiToList.open();
        } else {
            player.closeInventory();
        }
    }

    /**
     * PlaceholderAPI sur le modèle du message, ses placeholders du plugin masqués, puis ces placeholders : un nom de warp
     * saisi par un joueur ne passe jamais par PlaceholderAPI.
     */
    private String parsePlaceholdersForPlayer(String text, Player p, Map<String, String> customPlaceholders) {
        if (text == null) return "";
        List<String> values = new ArrayList<>();
        String result = text;
        if (customPlaceholders != null) {
            for (Map.Entry<String, String> entry : customPlaceholders.entrySet()) {
                if (result.contains(entry.getKey())) {
                    result = result.replace(entry.getKey(), "\u0000" + values.size() + "\u0000");
                    values.add(entry.getValue() != null ? entry.getValue() : "");
                }
            }
        }
        if (plugin.getPapiHook() != null && result.indexOf('%') >= 0) {
            result = plugin.getPapiHook().setPlaceholders(p, result);
        }
        for (int i = 0; i < values.size(); i++) {
            result = result.replace("\u0000" + i + "\u0000", values.get(i));
        }
        return result;
    }
}

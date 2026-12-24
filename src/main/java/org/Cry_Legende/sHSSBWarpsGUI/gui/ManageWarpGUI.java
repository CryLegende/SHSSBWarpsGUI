package org.Cry_Legende.sHSSBWarpsGUI.gui;

import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfigManager;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfiguredItem;
import org.Cry_Legende.sHSSBWarpsGUI.config.ItemConfig;
import org.Cry_Legende.sHSSBWarpsGUI.managers.FeaturedWarpsManager;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ChatUtils;
import org.Cry_Legende.sHSSBWarpsGUI.dialog.WarpDialogs;
import org.Cry_Legende.sHSSBWarpsGUI.utils.PlayerChatInput;
import org.Cry_Legende.sHSSBWarpsGUI.utils.PlayerNames;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpRules;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class ManageWarpGUI extends BaseGUI {

    private final IslandWarp warpToManage;
    private final OfflinePlayer warpOwner;
    private final Island island;

    public ManageWarpGUI(SHSSBWarpsGUI plugin, Player viewer, IslandWarp warpToManage, PlayerSpecificWarpsGUI previousGui) {
        // pas de liste paginée dans ce menu
        super(plugin, viewer, plugin.getConfigManager().getManageWarpGuiConfig(), null, previousGui);
        this.warpToManage = warpToManage;
        this.island = warpToManage.getIsland();
        this.warpOwner = (this.island != null && this.island.getOwner() != null) ?
            Bukkit.getOfflinePlayer(this.island.getOwner().getUniqueId()) : viewer;
    }

    @Override
    protected void createAndFillInventory() {
        if (guiConfig == null) {
            plugin.getLogger().severe("GuiConfig est null pour ManageWarpGUI. Impossible de créer l'inventaire.");
            ChatUtils.sendMessage(viewer, plugin.getConfigManager().text("manage-warp-messages.open-error"));
            inventory = Bukkit.createInventory(this, 27, ChatUtils.component(plugin.getConfigManager().text("manage-warp-messages.open-error-title"))); // Fallback inventory
            return;
        }
        Map<String, String> titlePlaceholders = new HashMap<>();
        titlePlaceholders.put("%warp_name%", warpToManage.getName());
        titlePlaceholders.put("%owner_name%", PlayerNames.of(warpOwner, plugin.getConfigManager().text("placeholders.unknown-player")));

        String title = parsePlaceholders(guiConfig.title, warpOwner, titlePlaceholders);
        inventory = Bukkit.createInventory(this, guiConfig.size, ChatUtils.component(title));

        if (guiConfig.staticItems != null) {
            for (ConfiguredItem configuredItemEntry : guiConfig.staticItems) {
                ItemConfig itemCfg = configuredItemEntry.itemConfig;
                if (itemCfg == null) continue;

                Map<String, String> itemPlaceholders = new HashMap<>(titlePlaceholders); // Copier les placeholders du titre
                String materialString = itemCfg.materialString; // Matériau par défaut

                // Logique spécifique pour les items dynamiques dans ManageWarpGUI
                if ("TOGGLE_WARP_PRIVACY".equals(itemCfg.action)) {
                    ConfigManager cfg = plugin.getConfigManager();
                    itemPlaceholders.put("%warp_status_text%", warpToManage.hasPrivateFlag() ? cfg.text("placeholders.make-public") : cfg.text("placeholders.make-private"));
                    itemPlaceholders.put("%warp_current_status%", warpToManage.hasPrivateFlag() ? cfg.text("placeholders.status-private") : cfg.text("placeholders.status-public"));
                    if ("%warp_status_material%".equalsIgnoreCase(itemCfg.materialString)) { // Si le matériau est un placeholder
                        // Déterminer le matériau réel
                        materialString = warpToManage.hasPrivateFlag()
                            ? plugin.getConfig().getString("manage-warp-gui.items.bouton_toggle_privacy_manage.material-private", "REDSTONE_BLOCK")
                            : plugin.getConfig().getString("manage-warp-gui.items.bouton_toggle_privacy_manage.material-public", "EMERALD_BLOCK");
                    }
                }
                if ("EDIT_WARP_CATEGORY".equals(itemCfg.action)) {
                    itemPlaceholders.put("%warp_category%", WarpRules.categoryName(plugin, warpOwner.getUniqueId(), warpToManage));
                }
                if ("MANAGE_WARP_FEATURE".equals(itemCfg.action)) {
                    FeaturedWarpsManager fwm = plugin.getFeaturedWarpsManager();
                    FeaturedWarpsManager.FeaturedWarpEntry featureEntry = fwm.getFeaturedEntry(warpOwner.getUniqueId(), warpToManage.getName());
                    boolean isFeatured = featureEntry != null && !featureEntry.isExpired();

                    itemPlaceholders.put("%feature_status_text%", isFeatured ? plugin.getConfigManager().text("placeholders.feature-remove") : plugin.getConfigManager().text("placeholders.feature-add"));
                    if (isFeatured && featureEntry != null) {
                        String date = plugin.getConfigManager().date(featureEntry.expiryTimestamp);
                        itemPlaceholders.put("%feature_expiry_date%", date);
                        itemPlaceholders.put("%feature_state%", plugin.getConfigManager().text("placeholders.feature-state-on").replace("%date%", date));
                    } else {
                        itemPlaceholders.put("%feature_expiry_date%", plugin.getConfigManager().text("placeholders.never"));
                        itemPlaceholders.put("%feature_state%", plugin.getConfigManager().text("placeholders.feature-state-off"));
                    }
                    itemPlaceholders.put("%feature_cost%", ConfigManager.money(plugin.getConfigManager().featuredCost));
                    String currency = plugin.getVaultHook().getEconomy() != null ? plugin.getVaultHook().getEconomy().currencyNamePlural() : "";
                    itemPlaceholders.put("%vault_currency_name_plural%", currency != null ? currency : "");
                    itemPlaceholders.put("%feature_duration_formatted%", ConfigManager.formatDuration(plugin.getConfigManager().featuredDurationMillis, plugin.getConfigManager().featuredDurationFormat));

                    if ("%feature_status_material%".equalsIgnoreCase(itemCfg.materialString)) {
                        materialString = isFeatured ? plugin.getConfig().getString("manage-warp-gui.items.bouton_manage_feature_manage.material-featured", "GOLD_BLOCK")
                            : plugin.getConfig().getString("manage-warp-gui.items.bouton_manage_feature_manage.material-not-featured", "IRON_BLOCK");
                    }
                }
                ItemConfig processedItemCfg = itemCfg;
                // objet choisi selon l'état du warp : copie du modèle avec cet objet
                if (!materialString.equals(itemCfg.materialString)) {
                    processedItemCfg = new ItemConfig(
                        materialString, itemCfg.nameTemplate, itemCfg.loreTemplate, itemCfg.action, itemCfg.command,
                        itemCfg.customModelData, itemCfg.glow, itemCfg.nbt, itemCfg.clickSound
                    );
                }

                // le warp visé est écrit sur chaque bouton pour l'action du clic
                ItemStack itemStack = buildItemFromConfig(processedItemCfg, warpOwner, itemPlaceholders,
                    Map.of(WARP_OWNER_KEY, warpOwner.getUniqueId().toString(), WARP_NAME_KEY, warpToManage.getName()), null);
                if (itemStack != null) {

                    for (int slot : configuredItemEntry.slots) {
                        if (slot >= 0 && slot < guiConfig.size) {
                            inventory.setItem(slot, itemStack.clone());
                        }
                    }
                }
            }
        }
    }


    @Override
    protected ItemStack createDynamicItem(Object data, OfflinePlayer placeholderContext, ItemConfig baseItemConfig) {
        return null;
    }

    public void handleManageAction(Player player, String action, ItemStack clickedItem) {
        // le bouton cliqué doit viser le warp de ce menu (renommé entre-temps par exemple : menu à rouvrir)
        String warpNameFromPDC = getItemPersistentData(clickedItem, WARP_NAME_KEY);
        if (warpNameFromPDC == null || !warpNameFromPDC.equals(this.warpToManage.getName())) {
            ChatUtils.sendMessage(player, plugin.getConfigManager().text("manage-warp-messages.warp-mismatch"));
            player.closeInventory();
            return;
        }

        if (this.island == null) {
            ChatUtils.sendMessage(player, plugin.getConfigManager().msgIslandNotFound);
            player.closeInventory();
            return;
        }

        // Le menu a pu rester ouvert pendant que le warp disparaissait ou que le joueur quittait l'île
        if (WarpRules.resolveForEdit(plugin, player, this.warpToManage, null) == null) {
            player.closeInventory();
            return;
        }

        ConfigManager cfgMgr = plugin.getConfigManager();
        WarpRules.Right right = switch (action.toUpperCase(Locale.ROOT)) {
            case "DELETE_WARP_CONFIRM", "DO_DELETE_WARP" -> WarpRules.Right.DELETE;
            case "MANAGE_WARP_FEATURE" -> null; // réservé au chef, vérifié avec le paiement
            default -> WarpRules.Right.EDIT;
        };
        if (right != null && !WarpRules.checkRight(plugin, player, this.island, right)) {
            cfgMgr.play(player, "refus");
            return;
        }
        String messageToSend;

        switch (action.toUpperCase(Locale.ROOT)) {
            case "EDIT_WARP_ICON":
                if (!WarpRules.setIconFromHand(plugin, player, this.warpToManage)) {
                    cfgMgr.play(player, "refus");
                    break;
                }
                cfgMgr.play(player, "validation");
                refreshList(warpOwner.getUniqueId());
                open();
                break;
            case "EDIT_WARP_NAME":
                // client 1.21.6+ : dialogue natif ; sinon (ou dialogues désactivés) saisie dans le chat comme avant
                if (!askRenameDialog(player)) {
                    startChatRename(player, warpNameFromPDC);
                }
                break;
            case "EDIT_WARP_DESCRIPTION":
                if (!askDescriptionDialog(player)) {
                    startChatDescription(player, warpNameFromPDC);
                }
                break;
            case "EDIT_WARP_CATEGORY":
                new CategoriesGUI(plugin, player, this.warpToManage, this).open();
                break;
            case "EDIT_WARP_LOCATION":
                // Comme /is setwarp : l'emplacement doit rester dans l'île, sinon un warp public mènerait n'importe où
                if (!island.isInsideRange(player.getLocation())) {
                    ChatUtils.sendMessage(player, cfgMgr.text("manage-warp-messages.location-outside-island"));
                    cfgMgr.play(player, "refus");
                    break;
                }
                this.warpToManage.setLocation(player.getLocation());
                messageToSend = cfgMgr.msgWarpLocSet.replace("%warp_name%", warpNameFromPDC);
                ChatUtils.sendMessage(player, messageToSend);
                cfgMgr.play(player, "validation");
                open();
                break;
            case "TOGGLE_WARP_PRIVACY":
                boolean currentPrivateStatus = this.warpToManage.hasPrivateFlag();
                this.warpToManage.setPrivateFlag(!currentPrivateStatus);
                String statusText = !currentPrivateStatus ? ChatUtils.color(cfgMgr.text("placeholders.status-private")) : ChatUtils.color(cfgMgr.text("placeholders.status-public"));
                messageToSend = cfgMgr.msgWarpPrivacySet
                    .replace("%warp_name%", warpNameFromPDC)
                    .replace("%status%", statusText);
                ChatUtils.sendMessage(player, messageToSend);
                // devenu visible : allumé ; devenu privé : éteint
                cfgMgr.play(player, currentPrivateStatus ? "clic" : "clic-off");
                if (!currentPrivateStatus) {
                    // dernier warp public rendu privé : le chef disparaît de la liste, et des favoris
                    plugin.getWarpCleanup().ownerMayBeHidden(warpOwner.getUniqueId());
                } else {
                    plugin.getNewWarps().opened(island, this.warpToManage);
                }
                refreshList(warpOwner.getUniqueId());
                open();
                break;
            case "MANAGE_WARP_FEATURE":
                plugin.getGuiListener().handleManageFeatureClick(player, clickedItem, this);
                break;
            case "DELETE_WARP_CONFIRM":
                openDeleteConfirmationGUI(player);
                break;
            case "DO_DELETE_WARP":
                String warpNameToDelete = getItemPersistentData(clickedItem, WARP_NAME_KEY);
                if (warpNameToDelete == null || !warpNameToDelete.equals(this.warpToManage.getName())) {
                    ChatUtils.sendMessage(player, cfgMgr.text("manage-warp-messages.delete-mismatch"));
                    cfgMgr.play(player, "refus");
                    return;
                }
                deleteWarpAndReturn(player, warpNameToDelete);
                break;
            default:
                ChatUtils.sendMessage(player, cfgMgr.text("manage-warp-messages.unknown-action").replace("%action%", action));
                break;
        }
    }

    // ------------------------------------------------------------------ saisies : dialogue natif ou chat

    /**
     * Saisie du nouveau nom dans le chat (clients sans dialogues, ou dialogues désactivés).
     */
    private void startChatRename(Player player, String warpName) {
        String messageToSend = plugin.getConfigManager().instructionRename
            .replace("%warp_name%", warpName)
            .replace("%max_length%", String.valueOf(plugin.getSuperiorSkyblock().getSettings().getIslandNames().getMaxLength()));
        ChatUtils.sendMessage(player, messageToSend);
        player.closeInventory();
        PlayerChatInput.requestPlayerInput(player, PlayerChatInput.InputType.RENAME_WARP, this.warpToManage);
    }

    /**
     * Saisie de la description dans le chat (clients sans dialogues, ou dialogues désactivés).
     */
    private void startChatDescription(Player player, String warpName) {
        String messageToSend = plugin.getConfigManager().instructionSetDesc
            .replace("%warp_name%", warpName)
            .replace("%max_lines%", String.valueOf(plugin.getConfig().getInt("manage-warp-gui.max-lore-lines", 5)));
        ChatUtils.sendMessage(player, messageToSend);
        player.closeInventory();
        PlayerChatInput.requestPlayerInput(player, PlayerChatInput.InputType.SET_WARP_DESCRIPTION_LINE, this.warpToManage);
    }

    /**
     * @return true si le dialogue de renommage est parti (le joueur n'a alors plus rien à faire dans le chat)
     */
    private boolean askRenameDialog(Player player) {
        WarpDialogs dialogs = plugin.getWarpDialogs();
        if (dialogs == null || !dialogs.supported(player)) {
            return false;
        }
        player.closeInventory();
        return dialogs.askRename(player, this.warpToManage, () -> startChatRename(player, this.warpToManage.getName()));
    }

    private boolean askDescriptionDialog(Player player) {
        WarpDialogs dialogs = plugin.getWarpDialogs();
        if (dialogs == null || !dialogs.supported(player)) {
            return false;
        }
        player.closeInventory();
        return dialogs.askDescription(player, this.warpToManage, () -> startChatDescription(player, this.warpToManage.getName()));
    }

    /**
     * Supprime le warp puis revient à la liste des warps (suppression confirmée par le menu ou par le dialogue).
     */
    private void deleteWarpAndReturn(Player player, String warpNameToDelete) {
        island.deleteWarp(warpNameToDelete);
        // compteur du warp retiré ; plus aucun warp public : le chef disparaît des favoris
        plugin.getWarpCleanup().warpDeleted(warpOwner.getUniqueId(), warpNameToDelete);
        String messageToSend = plugin.getConfigManager().msgWarpDeleted.replace("%warp_name%", warpNameToDelete);
        ChatUtils.sendMessage(player, messageToSend);
        plugin.getConfigManager().play(player, "validation");

        // retour à la liste des warps de l'île, relue
        if (previousGui instanceof PlayerSpecificWarpsGUI) {
            ((PlayerSpecificWarpsGUI) previousGui).refreshWarpsAndReopen();
        } else if (previousGui != null) {
            previousGui.open();
        } else {
            player.closeInventory();
        }
    }

    /**
     * Oui, dans le dialogue de suppression : revérifie que le warp existe toujours et que le joueur peut le supprimer.
     */
    private void confirmDeleteFromDialog(Player player) {
        IslandWarp current = WarpRules.resolveForEdit(plugin, player, this.warpToManage, WarpRules.Right.DELETE);
        if (current == null) {
            return;
        }
        deleteWarpAndReturn(player, current.getName());
    }

    private void openDeleteConfirmationGUI(Player player) {
        // Client 1.21.6+ : dialogue de confirmation natif ; sinon (ou dialogues désactivés) le menu ci-dessous
        WarpDialogs dialogs = plugin.getWarpDialogs();
        if (dialogs != null && dialogs.supported(player)) {
            player.closeInventory();
            if (dialogs.askDelete(player, this.warpToManage, this::open, this::confirmDeleteFromDialog,
                () -> openDeleteConfirmationInventory(player))) {
                return;
            }
        }
        openDeleteConfirmationInventory(player);
    }

    private void openDeleteConfirmationInventory(Player player) {
        // Disposition dans config.yml (confirmation-gui), textes dans messages.yml (delete-confirmation-gui-texts)
        ConfigManager cfg = plugin.getConfigManager();
        // le menu de gestion est le menu de retour de la confirmation
        Inventory confirmDeleteInv = Bukkit.createInventory(
            new GuiListener.ConfirmationGUICallbackHolder(this),
            cfg.confirmGuiSize,
            ChatUtils.component(cfg.text("delete-confirmation-gui-texts.title").replace("%warp_name%", warpToManage.getName()))
        );

        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("%warp_name%", warpToManage.getName());

        // Bouton Oui (Confirmer suppression)
        ItemConfig yesDeleteCfg = new ItemConfig(cfg.confirmGuiDeleteConfirmMaterial, cfg.text("delete-confirmation-gui-texts.confirm-button.name"),
            cfg.textList("delete-confirmation-gui-texts.confirm-button.lore"),
            "DO_DELETE_WARP", null, 0, true, null,
            null);
        ItemStack yesDeleteItem = buildItemFromConfig(yesDeleteCfg, player, placeholders,
            Map.of(WARP_NAME_KEY, warpToManage.getName()), null);

        // Bouton Non (Annuler)
        ItemConfig noCancelCfg = new ItemConfig(cfg.confirmGuiDeleteCancelMaterial, cfg.text("delete-confirmation-gui-texts.cancel-button.name"),
            cfg.textList("delete-confirmation-gui-texts.cancel-button.lore"),
            "BACK_FROM_CONFIRM_TO_PREVIOUS", null, 0, false, null,
            null);
        ItemStack noCancelItem = buildItemFromConfig(noCancelCfg, player, placeholders);

        confirmDeleteInv.setItem(cfg.confirmGuiConfirmSlot, yesDeleteItem);
        confirmDeleteInv.setItem(cfg.confirmGuiCancelSlot, noCancelItem);

        ItemStack filler = new ItemStack(cfg.material(cfg.confirmGuiFillerMaterial, Material.GRAY_STAINED_GLASS_PANE));
        ItemMeta fillerMeta = filler.getItemMeta();
        if (fillerMeta != null) {
            fillerMeta.displayName(ChatUtils.component(" "));
            filler.setItemMeta(fillerMeta);
        }
        for (int i = 0; i < confirmDeleteInv.getSize(); i++) {
            if (confirmDeleteInv.getItem(i) == null) confirmDeleteInv.setItem(i, filler.clone());
        }
        player.openInventory(confirmDeleteInv);
    }
}

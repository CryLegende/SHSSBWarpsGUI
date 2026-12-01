package org.Cry_Legende.sHSSBWarpsGUI.gui;

import com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI; // Non utilisé directement, mais bon à garder
import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
// import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer; // Pas utilisé directement ici
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfigManager;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfiguredItem;
import org.Cry_Legende.sHSSBWarpsGUI.config.ItemConfig;
import org.Cry_Legende.sHSSBWarpsGUI.config.SoundConfig;
import org.Cry_Legende.sHSSBWarpsGUI.managers.FeaturedWarpsManager;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ChatUtils;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ItemStackBuilder;
import org.Cry_Legende.sHSSBWarpsGUI.dialog.WarpDialogs;
import org.Cry_Legende.sHSSBWarpsGUI.utils.PlayerChatInput;
import org.Cry_Legende.sHSSBWarpsGUI.utils.PlayerNames;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpRules;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ManageWarpGUI extends BaseGUI {

    private final IslandWarp warpToManage;
    private final OfflinePlayer warpOwner;
    private final Island island;

    public ManageWarpGUI(SHSSBWarpsGUI plugin, Player viewer, IslandWarp warpToManage, PlayerSpecificWarpsGUI previousGui) {
        super(plugin, viewer, plugin.getConfigManager().getManageWarpGuiConfig(), null, previousGui); // itemsToDisplay est null car pas de liste paginée ici
        this.warpToManage = warpToManage;
        this.island = warpToManage.getIsland();
        this.warpOwner = (this.island != null && this.island.getOwner() != null) ?
            Bukkit.getOfflinePlayer(this.island.getOwner().getUniqueId()) : viewer; // Fallback sur viewer si owner est null, bien que peu probable ici
    }

    @Override
    protected void createAndFillInventory() {
        if (guiConfig == null) {
            plugin.getLogger().severe("GuiConfig est null pour ManageWarpGUI. Impossible de créer l'inventaire.");
            ChatUtils.sendMessage(viewer, plugin.getConfigManager().text("manage-warp-messages.open-error"));
            inventory = Bukkit.createInventory(this, 27, ChatUtils.color(plugin.getConfigManager().text("manage-warp-messages.open-error-title"))); // Fallback inventory
            return;
        }
        Map<String, String> titlePlaceholders = new HashMap<>();
        titlePlaceholders.put("%warp_name%", warpToManage.getName());
        titlePlaceholders.put("%owner_name%", PlayerNames.of(warpOwner, plugin.getConfigManager().text("placeholders.unknown-player")));

        String title = parsePlaceholders(guiConfig.title, warpOwner, titlePlaceholders);
        inventory = Bukkit.createInventory(this, guiConfig.size, ChatUtils.color(title));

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
                if ("MANAGE_WARP_FEATURE".equals(itemCfg.action)) {
                    FeaturedWarpsManager fwm = plugin.getFeaturedWarpsManager();
                    FeaturedWarpsManager.FeaturedWarpEntry featureEntry = fwm.getFeaturedEntry(warpOwner.getUniqueId(), warpToManage.getName());
                    boolean isFeatured = featureEntry != null && !featureEntry.isExpired();

                    itemPlaceholders.put("%feature_status_text%", isFeatured ? plugin.getConfigManager().text("placeholders.feature-remove") : plugin.getConfigManager().text("placeholders.feature-add"));
                    if (isFeatured && featureEntry != null) {
                        SimpleDateFormat sdf = new SimpleDateFormat(plugin.getConfigManager().featuredDateTimeFormat);
                        itemPlaceholders.put("%feature_expiry_date%", sdf.format(new Date(featureEntry.expiryTimestamp)));
                    } else {
                        itemPlaceholders.put("%feature_expiry_date%", plugin.getConfigManager().text("placeholders.never"));
                    }
                    itemPlaceholders.put("%feature_cost%", String.format("%,.2f", plugin.getConfigManager().featuredCost));
                    String currency = plugin.getVaultHook().getEconomy() != null ? plugin.getVaultHook().getEconomy().currencyNamePlural() : "";
                    itemPlaceholders.put("%vault_currency_name_plural%", currency != null ? currency : "");
                    itemPlaceholders.put("%feature_duration_formatted%", ConfigManager.formatDuration(plugin.getConfigManager().featuredDurationMillis, plugin.getConfigManager().featuredDurationFormat));

                    if ("%feature_status_material%".equalsIgnoreCase(itemCfg.materialString)) {
                        materialString = isFeatured ? plugin.getConfig().getString("manage-warp-gui.items.bouton_manage_feature_manage.material-featured", "GOLD_BLOCK")
                            : plugin.getConfig().getString("manage-warp-gui.items.bouton_manage_feature_manage.material-not-featured", "IRON_BLOCK");
                    }
                }
                // Ajouter d'autres placeholders si nécessaire pour d'autres boutons

                ItemConfig processedItemCfg = itemCfg;
                // Si le materialString a été changé dynamiquement, créer une instance temporaire d'ItemConfig
                if (!materialString.equals(itemCfg.materialString)) {
                    processedItemCfg = new ItemConfig(
                        materialString, itemCfg.nameTemplate, itemCfg.loreTemplate, itemCfg.action, itemCfg.command,
                        itemCfg.customModelData, itemCfg.glow, itemCfg.nbt, itemCfg.clickSound
                    );
                }

                ItemStack itemStack = buildItemFromConfig(processedItemCfg, warpOwner, itemPlaceholders);
                if (itemStack != null) {
                    // S'assurer que les données du warp sont sur l'item pour les actions
                    setItemPersistentData(itemStack, WARP_OWNER_KEY, warpOwner.getUniqueId().toString());
                    setItemPersistentData(itemStack, WARP_NAME_KEY, warpToManage.getName());

                    for (int slot : configuredItemEntry.slots) {
                        if (slot >= 0 && slot < guiConfig.size) {
                            inventory.setItem(slot, itemStack.clone()); // Cloner pour éviter les modifications partagées
                        }
                    }
                }
            }
        }
        // Pas d'items dynamiques paginés dans ce GUI, donc pas d'appel à fillDynamicItems ou updateNavigationButtonsState
    }


    @Override
    protected ItemStack createDynamicItem(Object data, OfflinePlayer placeholderContext, ItemConfig baseItemConfig) {
        // Ce GUI n'a pas d'items dynamiques paginés comme MainWarpsGUI ou PlayerSpecificWarpsGUI
        return null;
    }

    public void handleManageAction(Player player, String action, ItemStack clickedItem) {
        String warpNameFromPDC = getItemPersistentData(clickedItem, WARP_NAME_KEY); // Vérifier le warp concerné par l'item
        if (warpNameFromPDC == null || !warpNameFromPDC.equals(this.warpToManage.getName())) {
            ChatUtils.sendMessage(player, plugin.getConfigManager().text("manage-warp-messages.warp-mismatch"));
            player.closeInventory();
            return;
        }

        if (this.island == null) { // Devrait être vérifié à la création du GUI, mais double sécurité
            ChatUtils.sendMessage(player, plugin.getConfigManager().msgIslandNotFound);
            player.closeInventory();
            return;
        }

        // Le menu a pu rester ouvert pendant que le warp disparaissait ou que les droits du joueur changeaient
        if (WarpRules.resolveForEdit(plugin, player, this.warpToManage) == null) {
            player.closeInventory();
            return;
        }

        ConfigManager cfgMgr = plugin.getConfigManager();
        String messageToSend;

        switch (action.toUpperCase()) {
            case "EDIT_WARP_ICON":
                messageToSend = cfgMgr.instructionSetIcon.replace("%warp_name%", warpNameFromPDC);
                ChatUtils.sendMessage(player, messageToSend);
                player.closeInventory();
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
            case "EDIT_WARP_LOCATION":
                // Comme /is setwarp : l'emplacement doit rester dans l'île, sinon un warp public mènerait n'importe où
                if (!island.isInsideRange(player.getLocation())) {
                    ChatUtils.sendMessage(player, cfgMgr.text("manage-warp-messages.location-outside-island"));
                    cfgMgr.play(player, "refus");
                    break;
                }
                this.warpToManage.setLocation(player.getLocation());
                // SuperiorSkyblockAPI.getSuperiorSkyblock().getGrid().saveIsland(this.island); // Si SSB2 ne sauvegarde pas automatiquement
                messageToSend = cfgMgr.msgWarpLocSet.replace("%warp_name%", warpNameFromPDC);
                ChatUtils.sendMessage(player, messageToSend);
                cfgMgr.play(player, "validation");
                open(); // Re-open GUI to reflect changes if any (though location is not visible in this GUI)
                break;
            case "TOGGLE_WARP_PRIVACY":
                boolean currentPrivateStatus = this.warpToManage.hasPrivateFlag();
                this.warpToManage.setPrivateFlag(!currentPrivateStatus);
                // SuperiorSkyblockAPI.getSuperiorSkyblock().getGrid().saveIsland(this.island);
                String statusText = !currentPrivateStatus ? ChatUtils.color(cfgMgr.text("placeholders.status-private")) : ChatUtils.color(cfgMgr.text("placeholders.status-public"));
                messageToSend = cfgMgr.msgWarpPrivacySet
                    .replace("%warp_name%", warpNameFromPDC)
                    .replace("%status%", statusText);
                ChatUtils.sendMessage(player, messageToSend);
                cfgMgr.play(player, currentPrivateStatus ? "clic" : "clic-off"); // devenu visible : allumé ; devenu privé : éteint
                open(); // Re-open to update button text/material
                break;
            case "MANAGE_WARP_FEATURE": // Cliqué depuis ManageWarpGUI, ouvre le confirm GUI de feature
                plugin.getGuiListener().handleManageFeatureClick(player, clickedItem, this);
                break;
            case "DELETE_WARP_CONFIRM": // Ouvre le GUI de confirmation de suppression
                openDeleteConfirmationGUI(player);
                break;
            case "DO_DELETE_WARP": // Action réelle de suppression, appelée depuis le GUI de confirmation
                String warpNameToDelete = getItemPersistentData(clickedItem, WARP_NAME_KEY); // Devrait être le même que this.warpToManage.getName()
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
        // SuperiorSkyblockAPI.getSuperiorSkyblock().getGrid().saveIsland(this.island);
        String messageToSend = plugin.getConfigManager().msgWarpDeleted.replace("%warp_name%", warpNameToDelete);
        ChatUtils.sendMessage(player, messageToSend);
        plugin.getConfigManager().play(player, "validation");

        // Revenir au GUI précédent (PlayerSpecificWarpsGUI) et le rafraîchir
        if (previousGui instanceof PlayerSpecificWarpsGUI) {
            ((PlayerSpecificWarpsGUI) previousGui).refreshWarpsAndReopen();
        } else if (previousGui != null) {
            previousGui.open(); // Fallback si ce n'est pas PlayerSpecificWarpsGUI
        } else {
            player.closeInventory(); // Si pas de GUI précédent, fermer
        }
    }

    /**
     * Oui, dans le dialogue de suppression : revérifie que le warp existe toujours et que le joueur peut le supprimer.
     */
    private void confirmDeleteFromDialog(Player player) {
        IslandWarp current = WarpRules.resolveForEdit(plugin, player, this.warpToManage);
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
        Inventory confirmDeleteInv = Bukkit.createInventory(
            new GuiListener.ConfirmationGUICallbackHolder(this), // Le GUI actuel est le "previous" pour le confirm GUI
            cfg.confirmGuiSize,
            ChatUtils.color(cfg.text("delete-confirmation-gui-texts.title").replace("%warp_name%", warpToManage.getName()))
        );

        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("%warp_name%", warpToManage.getName());

        // Bouton Oui (Confirmer suppression)
        ItemConfig yesDeleteCfg = new ItemConfig(cfg.confirmGuiDeleteConfirmMaterial, cfg.text("delete-confirmation-gui-texts.confirm-button.name"),
            cfg.textList("delete-confirmation-gui-texts.confirm-button.lore"),
            "DO_DELETE_WARP", null, 0, true, null,
            null);
        ItemStack yesDeleteItem = buildItemFromConfig(yesDeleteCfg, player, placeholders);
        setItemPersistentData(yesDeleteItem, WARP_NAME_KEY, warpToManage.getName()); // S'assurer que le nom du warp est sur le bouton

        // Bouton Non (Annuler)
        ItemConfig noCancelCfg = new ItemConfig(cfg.confirmGuiDeleteCancelMaterial, cfg.text("delete-confirmation-gui-texts.cancel-button.name"),
            cfg.textList("delete-confirmation-gui-texts.cancel-button.lore"),
            "BACK_FROM_CONFIRM_TO_PREVIOUS", null, 0, false, null,
            null);
        ItemStack noCancelItem = buildItemFromConfig(noCancelCfg, player, placeholders);
        // L'action BACK_FROM_CONFIRM_TO_PREVIOUS est gérée par GuiListener pour retourner à `this` (ManageWarpGUI)

        confirmDeleteInv.setItem(cfg.confirmGuiConfirmSlot, yesDeleteItem);
        confirmDeleteInv.setItem(cfg.confirmGuiCancelSlot, noCancelItem);

        // Remplissage
        ItemStack filler = new ItemStack(cfg.material(cfg.confirmGuiFillerMaterial, Material.GRAY_STAINED_GLASS_PANE));
        ItemMeta fillerMeta = filler.getItemMeta();
        if (fillerMeta != null) {
            fillerMeta.setDisplayName(" ");
            filler.setItemMeta(fillerMeta);
        }
        for (int i = 0; i < confirmDeleteInv.getSize(); i++) {
            if (confirmDeleteInv.getItem(i) == null) confirmDeleteInv.setItem(i, filler.clone());
        }
        player.openInventory(confirmDeleteInv);
    }
}

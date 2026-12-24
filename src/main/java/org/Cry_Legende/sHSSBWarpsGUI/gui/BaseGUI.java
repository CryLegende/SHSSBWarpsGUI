package org.Cry_Legende.sHSSBWarpsGUI.gui;

import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import org.Cry_Legende.socle.NomsJeu;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.commands.IslandCommand;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfiguredItem;
import org.Cry_Legende.sHSSBWarpsGUI.config.GuiConfig;
import org.Cry_Legende.sHSSBWarpsGUI.config.ItemConfig;
import org.Cry_Legende.sHSSBWarpsGUI.config.SoundConfig;
import org.Cry_Legende.sHSSBWarpsGUI.managers.WarpManager;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ChatUtils;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ItemStackBuilder;
import org.Cry_Legende.sHSSBWarpsGUI.utils.PlayerNames;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public abstract class BaseGUI implements InventoryHolder {
    protected final SHSSBWarpsGUI plugin;
    protected final Player viewer;
    protected Inventory inventory;
    protected int currentPage = 0;
    protected List<?> itemsToDisplay;
    protected GuiConfig guiConfig;
    protected BaseGUI previousGui;

    public static final NamespacedKey ITEM_ACTION_KEY = new NamespacedKey(SHSSBWarpsGUI.getInstance(), "gui_item_action");
    public static final NamespacedKey ITEM_COMMAND_KEY = new NamespacedKey(SHSSBWarpsGUI.getInstance(), "gui_item_command");
    public static final NamespacedKey WARP_OWNER_KEY = new NamespacedKey(SHSSBWarpsGUI.getInstance(), "gui_warp_owner_uuid");
    public static final NamespacedKey WARP_NAME_KEY = new NamespacedKey(SHSSBWarpsGUI.getInstance(), "gui_warp_name");
    public static final NamespacedKey TARGET_PLAYER_UUID_KEY = new NamespacedKey(SHSSBWarpsGUI.getInstance(), "gui_target_player_uuid");
    public static final NamespacedKey CATEGORY_KEY = new NamespacedKey(SHSSBWarpsGUI.getInstance(), "gui_category");

    public BaseGUI(SHSSBWarpsGUI plugin, Player viewer, GuiConfig guiConfig, List<?> itemsToDisplay, BaseGUI previousGui) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.guiConfig = guiConfig;
        this.itemsToDisplay = itemsToDisplay;
        this.previousGui = previousGui;
    }

    protected abstract ItemStack createDynamicItem(Object data, OfflinePlayer placeholderContext, ItemConfig baseItemConfig);

    public void open() {
        if (guiConfig == null) {
            plugin.getLogger().severe("GuiConfig est null pour " + this.getClass().getSimpleName() + " (viewer: " + viewer.getName() + "). Impossible d'ouvrir le GUI.");
            ChatUtils.sendMessage(viewer, plugin.getConfigManager().text("messages.menu-config-missing"));
            return;
        }
        createAndFillInventory();
        if (inventory != null) {
            viewer.openInventory(inventory);
        } else {
            plugin.getLogger().severe("L'inventaire n'a pas pu être créé pour " + this.getClass().getSimpleName() + " (viewer: " + viewer.getName() + ").");
            ChatUtils.sendMessage(viewer, plugin.getConfigManager().text("messages.menu-open-failed"));
        }
    }

    /** Titre du menu, avant ses placeholders. */
    protected String title() {
        return guiConfig.title;
    }

    /** Placeholders du titre et des objets fixes du menu, ou null. */
    protected Map<String, String> menuPlaceholders() {
        return null;
    }

    /** Faux pour un objet fixe qui ne sert pas en ce moment : sa case garde le cadre. */
    protected boolean shows(ItemConfig staticItem) {
        return true;
    }

    protected void createAndFillInventory() {
        String title = parsePlaceholders(title(), viewer, menuPlaceholders());
        inventory = Bukkit.createInventory(this, guiConfig.size, ChatUtils.component(title));
        fillStaticItems();
        fillDynamicItems();
        updateNavigationButtonsState();
    }

    /** Objets fixes du menu (cadre, boutons) dans l'inventaire déjà créé. */
    protected void fillStaticItems() {
        if (guiConfig.staticItems != null) {
            Map<String, String> placeholders = menuPlaceholders();
            for (ConfiguredItem configuredItem : guiConfig.staticItems) {
                if (configuredItem.itemConfig == null || !shows(configuredItem.itemConfig)) continue;
                ItemStack itemStack = buildItemFromConfig(configuredItem.itemConfig, viewer, placeholders);
                if (itemStack != null) {
                    for (int slot : configuredItem.slots) {
                        if (slot >= 0 && slot < guiConfig.size) {
                            inventory.setItem(slot, itemStack.clone());
                        } else {
                            plugin.getLogger().warning("Slot " + slot + " hors limites pour l'item '" + configuredItem.itemConfig.nameTemplate + "' dans " + guiConfig.title);
                        }
                    }
                }
            }
        }
    }

    protected void fillDynamicItems() {
        if (inventory == null) return;
        if (itemsToDisplay == null || guiConfig.dynamicItemSlots == null || guiConfig.dynamicItemSlots.isEmpty() || guiConfig.dynamicItemTemplate == null) {
            if (guiConfig.dynamicItemSlots != null && !guiConfig.dynamicItemSlots.isEmpty()) {
                for (int slot : guiConfig.dynamicItemSlots) {
                    if (slot >= 0 && slot < inventory.getSize()) inventory.setItem(slot, null);
                }
            }
            return;
        }
        for (int slot : guiConfig.dynamicItemSlots) {
            if (slot >= 0 && slot < inventory.getSize()) inventory.setItem(slot, null);
        }

        int itemsPerPage = guiConfig.dynamicItemSlots.size();
        int startIndex = currentPage * itemsPerPage;
        int endIndex = Math.min(startIndex + itemsPerPage, itemsToDisplay.size());

        for (int i = startIndex; i < endIndex; i++) {
            int slotIndexInDynamicList = i - startIndex;
            if (slotIndexInDynamicList < guiConfig.dynamicItemSlots.size()) {
                int actualSlotInGui = guiConfig.dynamicItemSlots.get(slotIndexInDynamicList);
                if (actualSlotInGui < 0 || actualSlotInGui >= inventory.getSize()) continue;

                Object itemData = itemsToDisplay.get(i);
                OfflinePlayer placeholderContext = determineContextForDynamicItem(itemData);
                boolean isFeatured = isDynamicItemFeatured(itemData);

                ItemConfig baseItemCfg = isFeatured && guiConfig.featuredDynamicItemTemplate != null ?
                    guiConfig.featuredDynamicItemTemplate : guiConfig.dynamicItemTemplate;

                if (baseItemCfg == null) {
                    plugin.getLogger().severe("Modèle d'objet dynamique absent pour le menu " + guiConfig.title + " ("
                        + (isFeatured ? "featured-dynamic-item-template" : "dynamic-item-template") + "), vérifiez config.yml.");
                    continue;
                }

                ItemStack displayItem = createDynamicItem(itemData, placeholderContext, baseItemCfg);
                inventory.setItem(actualSlotInGui, displayItem);
            }
        }
    }

    protected OfflinePlayer determineContextForDynamicItem(Object itemData) {
        if (itemData instanceof WarpManager.PlayerWarpData) {
            return ((WarpManager.PlayerWarpData) itemData).getOwner();
        } else if (itemData instanceof IslandWarp iw) {
            if (iw.getIsland() != null && iw.getIsland().getOwner() != null) {
                return Bukkit.getOfflinePlayer(iw.getIsland().getOwner().getUniqueId());
            }
        }
        return viewer;
    }

    protected boolean isDynamicItemFeatured(Object itemData) {
        if (itemData instanceof WarpManager.PlayerWarpData) {
            WarpManager.PlayerWarpData pwd = (WarpManager.PlayerWarpData) itemData;
            return pwd.getWarps().stream().anyMatch(w -> plugin.getFeaturedWarpsManager().isFeatured(pwd.getOwner().getUniqueId(), w.getName()));
        } else if (itemData instanceof IslandWarp iw) {
            if (iw.getIsland() != null && iw.getIsland().getOwner() != null) {
                return plugin.getFeaturedWarpsManager().isFeatured(iw.getIsland().getOwner().getUniqueId(), iw.getName());
            }
        }
        return false;
    }

    protected ItemStack buildItemFromConfig(ItemConfig itemCfg, OfflinePlayer placeholderContext, Map<String, String> additionalPlaceholders) {
        return buildItemFromConfig(itemCfg, placeholderContext, additionalPlaceholders, null, null);
    }

    /**
     * Objet d'un modèle de config.yml, construit en une seule passe sur son ItemMeta.
     *
     * @param data   données du plugin écrites sur l'objet en plus de celles du modèle (warp visé, joueur visé...), ou null
     * @param skinOf joueur dont la tête prend le skin si l'objet est une tête, ou null
     */
    protected ItemStack buildItemFromConfig(ItemConfig itemCfg, OfflinePlayer placeholderContext, Map<String, String> additionalPlaceholders,
                                            Map<NamespacedKey, String> data, OfflinePlayer skinOf) {
        if (itemCfg == null) {
            plugin.getLogger().warning("buildItemFromConfig a reçu ItemConfig null. Context: " + (placeholderContext != null ? PlayerNames.of(placeholderContext) : "null"));
            return new ItemStack(Material.BARRIER);
        }
        if ("AIR".equalsIgnoreCase(itemCfg.materialString)) {
            plugin.getLogger().fine("buildItemFromConfig: ItemConfig avec material AIR pour template: " + itemCfg.nameTemplate);
            return null;
        }

        Material mat = NomsJeu.materiau(itemCfg.materialString, null, null);
        if (mat == null || !mat.isItem()) {
            plugin.getLogger().warning("config.yml : « " + itemCfg.materialString + " » n'est pas un objet du jeu (bouton « " + itemCfg.nameTemplate + " »), BARRIER à la place.");
            mat = Material.BARRIER;
        }
        ItemStackBuilder builder = new ItemStackBuilder(mat)
            .setName(parsePlaceholders(itemCfg.nameTemplate, placeholderContext, additionalPlaceholders))
            .setLore(parseLorePlaceholders(itemCfg.loreTemplate, placeholderContext, additionalPlaceholders))
            .setCustomModelData(itemCfg.customModelData);
        if (itemCfg.glow) {
            builder.glow();
        }
        if (itemCfg.action != null && !itemCfg.action.equalsIgnoreCase("NONE")) {
            builder.setData(ITEM_ACTION_KEY, itemCfg.action);
        }
        if ("COMMAND".equalsIgnoreCase(itemCfg.action) && itemCfg.command != null) {
            builder.setData(ITEM_COMMAND_KEY, itemCfg.command);
        }
        if (itemCfg.nbt != null) {
            for (Map.Entry<String, String> nbtEntry : itemCfg.nbt.entrySet()) {
                builder.setData(new NamespacedKey(plugin, nbtEntry.getKey().toLowerCase(Locale.ROOT).replace(" ", "_")), nbtEntry.getValue());
            }
        }
        if (data != null) {
            data.forEach(builder::setData);
        }
        return builder.skin(skinOf).build();
    }

    protected SoundConfig getSoundConfigForItem(ItemConfig itemConfigFromLayoutOrTemplate) {
        if (itemConfigFromLayoutOrTemplate != null && itemConfigFromLayoutOrTemplate.clickSound != null) {
            return itemConfigFromLayoutOrTemplate.clickSound;
        }
        if (guiConfig != null && guiConfig.defaultClickSound != null) {
            return guiConfig.defaultClickSound;
        }
        return null;
    }

    /**
     * PlaceholderAPI sur le modèle, puis les placeholders du menu (%player_name%, %warp_name%...).
     * Les placeholders du menu sont masqués pendant le passage de PlaceholderAPI : sinon PAPI résout lui-même
     * %player_name% d'un joueur hors ligne en relisant son fichier playerdata, et une valeur saisie par un joueur
     * (nom ou description de warp) ne passe jamais par PAPI. Sans autre placeholder, PAPI n'est pas appelé.
     */
    protected String parsePlaceholders(String text, OfflinePlayer p, Map<String, String> customPlaceholders) {
        if (text == null) return "";

        List<Map.Entry<String, String>> present = new ArrayList<>();
        String result = text;
        if (customPlaceholders != null) {
            for (Map.Entry<String, String> entry : customPlaceholders.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null && result.contains(entry.getKey())) {
                    result = result.replace(entry.getKey(), "\u0000" + present.size() + "\u0000");
                    present.add(entry);
                }
            }
        }

        if (plugin.getPapiHook() != null && result.indexOf('%') >= 0) {
            result = plugin.getPapiHook().setPlaceholders(p, result);
        }

        for (int i = 0; i < present.size(); i++) {
            result = result.replace("\u0000" + i + "\u0000", present.get(i).getValue());
        }
        return result;
    }

    protected List<String> parseLorePlaceholders(List<String> lore, OfflinePlayer p, Map<String, String> customPlaceholders) {
        if (lore == null) return Collections.emptyList();
        return lore.stream()
            .map(line -> parsePlaceholders(line, p, customPlaceholders))
            .collect(Collectors.toList());
    }

    protected void setItemPersistentData(ItemStack item, NamespacedKey key, String value) {
        if (item == null || item.getType() == Material.AIR) return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, value);
        item.setItemMeta(meta);
    }

    protected String getItemPersistentData(ItemStack item, NamespacedKey key) {
        if (item == null || item.getType() == Material.AIR || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        PersistentDataContainer container = meta.getPersistentDataContainer();
        return container.getOrDefault(key, PersistentDataType.STRING, null);
    }

    public void nextPage() {
        if (itemsToDisplay == null || guiConfig.dynamicItemSlots == null || guiConfig.dynamicItemSlots.isEmpty())
            return;
        if ((currentPage + 1) * guiConfig.dynamicItemSlots.size() < itemsToDisplay.size()) {
            currentPage++;
            fillDynamicItems();
            updateNavigationButtonsState();
        }
    }

    public void previousPage() {
        if (currentPage > 0) {
            currentPage--;
            fillDynamicItems();
            updateNavigationButtonsState();
        }
    }

    protected void updateNavigationButtonsState() {
        if (inventory == null || guiConfig.staticItems == null) return;

        for (ConfiguredItem configuredItem : guiConfig.staticItems) {
            ItemConfig itemCfg = configuredItem.itemConfig;
            if (itemCfg == null) continue;

            if ("PREVIOUS_PAGE".equals(itemCfg.action)) {
                for (int slot : configuredItem.slots) {
                    if (slot >= 0 && slot < inventory.getSize()) {
                        if (currentPage > 0) {
                            inventory.setItem(slot, buildItemFromConfig(itemCfg, viewer, null));
                        } else {
                            inventory.setItem(slot, null);
                        }
                    }
                }
            } else if ("NEXT_PAGE".equals(itemCfg.action)) {
                boolean hasNextPage = (itemsToDisplay != null && guiConfig.dynamicItemSlots != null && !guiConfig.dynamicItemSlots.isEmpty() &&
                    (currentPage + 1) * guiConfig.dynamicItemSlots.size() < itemsToDisplay.size());
                for (int slot : configuredItem.slots) {
                    if (slot >= 0 && slot < inventory.getSize()) {
                        if (hasNextPage) {
                            inventory.setItem(slot, buildItemFromConfig(itemCfg, viewer, null));
                        } else {
                            inventory.setItem(slot, null);
                        }
                    }
                }
            }
        }
    }

    /** Les warps de ce chef ont changé : la liste d'où vient le joueur est mise à jour, « Retour » la montre à jour. */
    protected void refreshList(UUID owner) {
        for (BaseGUI gui = this; gui != null; gui = gui.previousGui) {
            if (gui instanceof MainWarpsGUI list) {
                list.refreshOwner(owner);
            }
        }
    }

    /**
     * Bouton retour : le menu d'où vient le joueur. Les warps d'un joueur ouverts directement (/is warp, /is warps
     * &lt;pseudo&gt;, un classement) reviennent à la liste des warps de tous les joueurs.
     */
    public void goBack() {
        if (previousGui != null) {
            previousGui.open();
        } else if (!(this instanceof MainWarpsGUI) && viewer.hasPermission("shssbwarpsgui.use")) {
            new IslandCommand(plugin).openMainGui(viewer);
        } else {
            viewer.closeInventory();
        }
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}

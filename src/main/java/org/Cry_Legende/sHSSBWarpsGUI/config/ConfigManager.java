package org.Cry_Legende.sHSSBWarpsGUI.config;

import org.Cry_Legende.socle.NomsJeu;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpSearch;
import org.bukkit.Sound;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class ConfigManager {

    private final SHSSBWarpsGUI plugin;
    public FileConfiguration config;

    // Sons de la charte (section sons de config.yml) : navigation, clic, clic-off, validation, refus, teleportation
    private volatile Map<String, SoundConfig> sons = Map.of();

    public GuiConfig mainGuiConfig;
    public GuiConfig playerWarpsGuiConfig;
    public GuiConfig manageWarpGuiConfig;
    public GuiConfig categoriesGuiConfig;

    /** Noms des warps écrits sur la tête d'un chef d'île (main-gui.warp-names). */
    public record WarpNames(int max, int maxLength, String line, String featuredLine, String matchLine, String moreOne, String more,
                            String locked, String matchMember, String matchIsland) {
    }

    public WarpNames warpNames;

    // Catégories de warps dans l'ordre du menu, et celle d'un warp que rien ne range (null seulement sans aucune catégorie).
    // Lues aussi hors du fil principal, pendant la construction de la liste.
    public volatile List<WarpCategory> warpCategories = List.of();
    public volatile WarpCategory defaultWarpCategory;
    // Menu des catégories quand un chef range son warp : une catégorie, et celle où il est déjà
    public ItemConfig assignCategoryTemplate;
    public ItemConfig assignCurrentTemplate;

    public boolean featuredEnabled;
    public double featuredCost;
    public long featuredDurationMillis;
    public String featuredDurationFormat;
    public String featuredDateTimeFormat;

    // Compteur de visites
    public boolean visitCounterEnabled;
    public int visitCounterCooldownSeconds;

    // Favoris
    public int favoritesMaxCount;
    public ItemConfig favoriteSeparatorConfig;
    public String msgFavoriteAdded;
    public String msgFavoriteRemoved;
    public String msgFavoriteFull;
    public List<String> loreLineFavorite;
    // Instruction du shift-clic sur une tête : mettre en favori, ou retirer
    public String msgLoreShiftClickFavorite;
    public String msgLoreShiftClickUnfavorite;

    public ItemConfig featureWarpButtonConfig;
    public ItemConfig unfeatureWarpButtonConfig;

    public String msgNoPermissionCommand;
    public String msgNoPermissionFeature;
    public String msgPlayerOnlyCommand;
    public String msgWarpNotFound;
    public String msgIslandNotFound;
    public String msgNoIsland;
    public String msgNotYourWarp;
    public String msgGenericError;
    public String msgActionCancelled;
    public String msgPendingInputActionCancelled;
    public String msgMaxLoreLinesReached;

    public String msgFeaturedSuccess, msgFeaturedRemoved, msgNotEnoughMoney, msgAlreadyFeatured, msgNotFeatured, msgFeaturePrivateWarp, msgFeatureExpired;

    public String msgWarpRenamed, msgWarpIconSet, msgWarpDescSet, msgWarpLocSet, msgWarpPrivacySet, msgWarpDeleted;
    public String instructionRename, instructionSetDesc;

    public String titleFeatureConfirmGui;
    public String titleUnfeatureConfirmGui;
    public String itemCancelNameFeatureConfirmGui;
    public List<String> itemCancelLoreFeatureConfirmGui;

    // Ligne des favoris en haut du menu principal
    public List<Integer> favoriteSlots;
    public List<Integer> favoriteSeparatorSlots;

    // Menus de confirmation (mise en avant, suppression sans dialogue)
    public int confirmGuiSize;
    public int confirmGuiConfirmSlot;
    public int confirmGuiCancelSlot;
    public String confirmGuiFillerMaterial;
    public String confirmGuiFeatureCancelMaterial;
    public String confirmGuiDeleteConfirmMaterial;
    public String confirmGuiDeleteCancelMaterial;

    // Mots de formatDuration (statique : appelé sans instance)
    private static volatile String wordPermanent = "Permanent";
    private static volatile String wordExpired = "Expiré";
    private static volatile String wordDay = "jour";
    private static volatile String wordDays = "jours";


    public ConfigManager(SHSSBWarpsGUI plugin) {
        this.plugin = plugin;
    }

    /**
     * Relit les réglages de config.yml et les textes de messages.yml. Toute clé absente d'un fichier du serveur prend
     * la valeur du fichier du jar : aucun texte n'est écrit dans le code.
     */
    public void loadConfigs() {
        config = plugin.getConfig();
        loadSons();
        wordPermanent = text("placeholders.duration-permanent");
        wordExpired = text("placeholders.duration-expired");
        wordDay = text("placeholders.day");
        wordDays = text("placeholders.days");

        favoriteSlots = parseSlots(config.getStringList("favorites.slots"));
        favoriteSeparatorSlots = parseSlots(config.getStringList("favorites.separator-slots"));

        confirmGuiSize = menuSize("confirmation-gui.size", config.getInt("confirmation-gui.size"));
        confirmGuiConfirmSlot = confirmSlot("confirmation-gui.confirm-slot", Math.min(11, confirmGuiSize - 2));
        confirmGuiCancelSlot = confirmSlot("confirmation-gui.cancel-slot", Math.min(15, confirmGuiSize - 1));
        confirmGuiFillerMaterial = config.getString("confirmation-gui.filler-material");
        confirmGuiFeatureCancelMaterial = config.getString("confirmation-gui.feature-cancel-material");
        confirmGuiDeleteConfirmMaterial = config.getString("confirmation-gui.delete-confirm-material");
        confirmGuiDeleteCancelMaterial = config.getString("confirmation-gui.delete-cancel-material");

        visitCounterEnabled = config.getBoolean("visit-counter.enabled");
        visitCounterCooldownSeconds = Math.max(0, config.getInt("visit-counter.cooldown-seconds"));

        favoritesMaxCount = Math.max(0, config.getInt("favorites.max-count"));
        favoriteSeparatorConfig = loadItemConfig(config.getConfigurationSection("favorites.separator-item"), "GRAY_STAINED_GLASS_PANE", "NONE");
        loreLineFavorite = config.getStringList("favorites.lore-indicator");
        msgLoreShiftClickFavorite = config.getString("favorites.lore-action", "");
        msgLoreShiftClickUnfavorite = config.getString("favorites.lore-action-remove", "");
        msgFavoriteAdded = text("favorites.messages.added");
        msgFavoriteRemoved = text("favorites.messages.removed");
        msgFavoriteFull = text("favorites.messages.full");

        msgNoPermissionCommand = text("messages.no-permission-command");
        msgNoPermissionFeature = text("messages.no-permission-feature");
        msgPlayerOnlyCommand = text("messages.player-only-command");
        msgWarpNotFound = text("messages.warp-not-found");
        msgIslandNotFound = text("messages.island-not-found");
        msgNoIsland = text("messages.no-island");
        msgNotYourWarp = text("messages.not-your-warp");
        msgGenericError = text("messages.generic-error");
        instructionRename = text("messages.instruction-rename");
        instructionSetDesc = text("messages.instruction-setdesc");
        msgActionCancelled = text("messages.action-cancelled");
        msgPendingInputActionCancelled = text("messages.pending-input-action-cancelled");
        msgMaxLoreLinesReached = text("messages.max-lore-lines-reached");

        mainGuiConfig = loadGuiConfig("main-gui",
            "dynamic-item-template", "PLAYER_HEAD", "OPEN_PLAYER_WARPS",
            "featured-dynamic-item-template", "PLAYER_HEAD", "OPEN_PLAYER_WARPS",
            "dynamic-slots");

        playerWarpsGuiConfig = loadGuiConfig("player-warps-gui",
            "dynamic-item-template", "ENDER_PEARL", "TELEPORT_TO_WARP",
            "featured-dynamic-item-template", "NETHER_STAR", "TELEPORT_TO_WARP",
            "dynamic-slots");

        manageWarpGuiConfig = loadGuiConfig("manage-warp-gui",
            null, null, null,
            null, null, null,
            null);

        warpNames = new WarpNames(Math.max(0, config.getInt("main-gui.warp-names.max")), config.getInt("main-gui.warp-names.max-length"),
            setting("main-gui.warp-names.line"), setting("main-gui.warp-names.featured-line"),
            setting("main-gui.warp-names.match-line"), setting("main-gui.warp-names.more-one"),
            setting("main-gui.warp-names.more"), setting("main-gui.warp-names.locked"),
            setting("main-gui.warp-names.match-member"), setting("main-gui.warp-names.match-island"));
        loadWarpCategories();
        categoriesGuiConfig = loadGuiConfig("categories-gui",
            "dynamic-item-template", "PAPER", "FILTER_CATEGORY",
            null, null, null,
            "dynamic-slots");
        assignCategoryTemplate = loadItemConfig(config.getConfigurationSection("categories-gui.assign-item-template"), "PAPER", "SET_WARP_CATEGORY");
        assignCurrentTemplate = loadItemConfig(config.getConfigurationSection("categories-gui.assign-current-template"), "PAPER", "SET_WARP_CATEGORY");

        featuredEnabled = config.getBoolean("featured-warps.enabled");
        featuredCost = Math.max(0, config.getDouble("featured-warps.cost"));
        featuredDurationMillis = featuredDuration();
        featuredDurationFormat = config.getString("featured-warps.duration-format", "%d%j, %h%h, %m%m");
        featuredDateTimeFormat = config.getString("featured-warps.date-format", "dd/MM/yyyy HH:mm");
        msgFeaturedSuccess = text("featured-warps.messages.success");
        msgFeaturedRemoved = text("featured-warps.messages.removed");
        msgNotEnoughMoney = text("featured-warps.messages.not-enough-money");
        msgAlreadyFeatured = text("featured-warps.messages.already-featured");
        msgNotFeatured = text("featured-warps.messages.not-featured");
        msgFeaturePrivateWarp = text("featured-warps.messages.private-warp");
        msgFeatureExpired = text("featured-warps.messages.expired");

        featureWarpButtonConfig = loadItemConfig(config.getConfigurationSection("player-warps-gui.feature-this-warp-button"),
            "EMERALD_BLOCK", "CONFIRM_FEATURE_THIS_WARP");
        unfeatureWarpButtonConfig = loadItemConfig(config.getConfigurationSection("player-warps-gui.unfeature-this-warp-button"),
            "REDSTONE_BLOCK", "CONFIRM_UNFEATURE_THIS_WARP");

        msgWarpRenamed = text("manage-warp-messages.renamed");
        msgWarpIconSet = text("manage-warp-messages.icon-set");
        msgWarpDescSet = text("manage-warp-messages.desc-set");
        msgWarpLocSet = text("manage-warp-messages.location-set");
        msgWarpPrivacySet = text("manage-warp-messages.privacy-set");
        msgWarpDeleted = text("manage-warp-messages.deleted");

        titleFeatureConfirmGui = text("feature-confirmation-gui-texts.title-feature");
        titleUnfeatureConfirmGui = text("feature-confirmation-gui-texts.title-unfeature");
        itemCancelNameFeatureConfirmGui = text("feature-confirmation-gui-texts.cancel-button.name");
        itemCancelLoreFeatureConfirmGui = textList("feature-confirmation-gui-texts.cancel-button.lore");
    }

    /** Taille d'un menu ; une taille que le jeu refuse est corrigée, sinon le menu ne s'ouvrirait jamais. */
    private int menuSize(String path, int written) {
        int size = validMenuSize(written);
        if (size != written) {
            plugin.getLogger().warning("config.yml, " + path + " : " + written + " cases, il faut 9, 18, 27, 36, 45 ou 54. " + size + " utilisées.");
        }
        return size;
    }

    /** Le multiple de 9 du dessus, entre 9 et 54. */
    static int validMenuSize(int size) {
        return Math.max(9, Math.min(54, (size + 8) / 9 * 9));
    }

    private int confirmSlot(String path, int fallback) {
        int slot = config.getInt(path);
        if (slot >= 0 && slot < confirmGuiSize) {
            return slot;
        }
        plugin.getLogger().warning("config.yml, " + path + " : case " + slot + " hors du menu (0 à " + (confirmGuiSize - 1) + "), " + fallback + " utilisée.");
        return fallback;
    }

    /** Durée d'une mise en avant ; illisible, celle du jar : jamais une mise en avant sans fin par une faute de frappe. */
    private long featuredDuration() {
        String written = config.getString("featured-warps.duration");
        long millis = parseDuration(written);
        if (millis > 0) {
            return millis;
        }
        Configuration jar = config.getDefaults();
        String fallback = jar == null ? "3d" : jar.getString("featured-warps.duration", "3d");
        plugin.getLogger().warning("config.yml, featured-warps.duration : durée « " + written + " » illisible (exemples : 3d, 12h, 1w, permanent), "
            + fallback + " utilisée.");
        return parseDuration(fallback);
    }

    /** Catégories de warp-categories.list ; celles du jar si le fichier du serveur n'a pas cette section. */
    private void loadWarpCategories() {
        ConfigurationSection list = config.getConfigurationSection("warp-categories.list");
        Configuration defaults = config.getDefaults();
        if (defaults != null && !config.contains("warp-categories.list", true)) {
            list = defaults.getConfigurationSection("warp-categories.list");
        }
        List<WarpCategory> loaded = new ArrayList<>();
        if (list != null) {
            for (String id : list.getKeys(false)) {
                ConfigurationSection section = list.getConfigurationSection(id);
                if (section == null) continue;
                List<String> words = section.getStringList("words").stream()
                    .map(WarpSearch::fold).filter(word -> !word.isEmpty()).toList();
                loaded.add(new WarpCategory(id, section.getString("name", id), section.getString("icon", "PAPER"),
                    List.copyOf(section.getStringList("lore")), words));
            }
        }
        String defaultId = setting("warp-categories.default");
        WarpCategory fallback = loaded.isEmpty() ? null : loaded.get(loaded.size() - 1);
        for (WarpCategory category : loaded) {
            if (category.id().equalsIgnoreCase(defaultId)) fallback = category;
        }
        defaultWarpCategory = fallback;
        warpCategories = List.copyOf(loaded);
    }

    /** Texte de config.yml ; une clé absente du fichier du serveur prend la valeur du jar. */
    public String setting(String path) {
        String value = config.getString(path);
        return value == null ? "" : value;
    }

    /** Texte de messages.yml ; une clé absente du fichier du serveur prend le texte du jar. */
    public String text(String path) {
        String value = plugin.getTexts().getString(path);
        return value == null ? "" : value;
    }

    /** Lignes de messages.yml ; une clé absente du fichier du serveur prend les lignes du jar. */
    public List<String> textList(String path) {
        return plugin.getTexts().getStringList(path);
    }

    /** Objet du jeu écrit en config ({@code minecraft:x}, {@code x} ou ancien nom en capitales), ou {@code fallback}. */
    public org.bukkit.Material material(String name, org.bukkit.Material fallback) {
        org.bukkit.Material material = NomsJeu.materiau(name, plugin.getLogger(), "config.yml");
        return material != null && material.isItem() ? material : fallback;
    }

    public GuiConfig getManageWarpGuiConfig() {
        if (this.manageWarpGuiConfig == null) {
            plugin.getLogger().warning("manageWarpGuiConfig était null, tentative de rechargement ad-hoc.");
            this.manageWarpGuiConfig = loadGuiConfig("manage-warp-gui", null, null, null, null, null, null, null);
        }
        return this.manageWarpGuiConfig;
    }

    private GuiConfig loadGuiConfig(String basePath,
                                    String dynamicItemConfigPath, String defaultDynamicMaterial, String defaultDynamicAction,
                                    String featuredDynamicItemConfigPath, String defaultFeaturedMaterial, String defaultFeaturedAction,
                                    String dynamicSlotsConfigPath) {
        ConfigurationSection section = config.getConfigurationSection(basePath);

        String effectiveDefaultDynMat = (dynamicItemConfigPath != null) ? defaultDynamicMaterial : "STONE";
        String effectiveDefaultDynAct = (dynamicItemConfigPath != null) ? defaultDynamicAction : "NONE";
        String effectiveDefaultFeatMat = (featuredDynamicItemConfigPath != null) ? defaultFeaturedMaterial : "STONE";
        String effectiveDefaultFeatAct = (featuredDynamicItemConfigPath != null) ? defaultFeaturedAction : "NONE";

        if (section == null) {
            plugin.getLogger().warning("Section GUI '" + basePath + "' manquante! Une config par défaut minimale sera utilisée.");
            SoundConfig errorSound = null;
            ItemConfig errorDynamic = (dynamicItemConfigPath != null) ? new ItemConfig(effectiveDefaultDynMat, "Erreur Template Dyn", Collections.emptyList(), effectiveDefaultDynAct, null, 0, false, null, null) : null;
            ItemConfig errorFeatured = (featuredDynamicItemConfigPath != null) ? new ItemConfig(effectiveDefaultFeatMat, "Erreur Template Feat", Collections.emptyList(), effectiveDefaultFeatAct, null, 0, true, null, null) : null;
            List<Integer> defaultDynSlots = (dynamicSlotsConfigPath != null) ? getDefaultSlotsForGui(basePath, 27) : Collections.emptyList();
            return new GuiConfig("Erreur Config: " + basePath, 27, errorSound, new ArrayList<>(), errorDynamic, errorFeatured, defaultDynSlots);
        }

        String title = section.getString("title", "Inventaire " + basePath);
        int size = menuSize(basePath + ".size", section.getInt("size", 27));
        SoundConfig defaultSound = loadSoundConfig(section.getConfigurationSection("default-click-sound"), null);

        List<ConfiguredItem> staticItemsList = new ArrayList<>();
        ConfigurationSection itemsSection = section.getConfigurationSection("items");
        if (itemsSection != null) {
            for (String itemKey : itemsSection.getKeys(false)) {
                ConfigurationSection itemEntrySection = itemsSection.getConfigurationSection(itemKey);
                if (itemEntrySection == null) {
                    continue;
                }
                ItemConfig itemCfg = loadItemConfig(itemEntrySection, "STONE", "NONE");

                List<Integer> parsedSlots;
                if (itemEntrySection.isList("slots")) {
                    parsedSlots = parseSlots(itemEntrySection.getStringList("slots"));
                } else {
                    parsedSlots = parseSlots(Collections.singletonList(itemEntrySection.getString("slots", "")));
                }

                if (itemCfg != null && !parsedSlots.isEmpty()) {
                    staticItemsList.add(new ConfiguredItem(itemCfg, parsedSlots));
                }
            }
        }

        ItemConfig dynamicItemTpl = (dynamicItemConfigPath != null) ? loadItemConfig(section.getConfigurationSection(dynamicItemConfigPath), effectiveDefaultDynMat, effectiveDefaultDynAct) : null;
        ItemConfig featuredDynamicItemTpl = (featuredDynamicItemConfigPath != null) ? loadItemConfig(section.getConfigurationSection(featuredDynamicItemConfigPath), effectiveDefaultFeatMat, effectiveDefaultFeatAct) : null;

        if (featuredDynamicItemTpl != null && dynamicItemConfigPath != null && section.isSet(featuredDynamicItemConfigPath) && !section.isSet(featuredDynamicItemConfigPath + ".glow")) {
            if (!section.getBoolean(featuredDynamicItemConfigPath + ".glow-explicitly-false", false)) {
                featuredDynamicItemTpl = new ItemConfig(featuredDynamicItemTpl.materialString, featuredDynamicItemTpl.nameTemplate, featuredDynamicItemTpl.loreTemplate, featuredDynamicItemTpl.action, featuredDynamicItemTpl.command, featuredDynamicItemTpl.customModelData, true, featuredDynamicItemTpl.nbt, featuredDynamicItemTpl.clickSound);
            }
        }

        List<Integer> dynamicSlots = (dynamicSlotsConfigPath != null) ? parseSlots(section.getStringList(dynamicSlotsConfigPath)) : Collections.emptyList();
        if (dynamicSlotsConfigPath != null && dynamicSlots.isEmpty() && !"manage-warp-gui".equals(basePath)) {
            dynamicSlots = getDefaultSlotsForGui(basePath, size);
        }

        return new GuiConfig(title, size, defaultSound, staticItemsList, dynamicItemTpl, featuredDynamicItemTpl, dynamicSlots);
    }

    private ItemConfig loadItemConfig(ConfigurationSection section, String defaultMaterialOnError, String defaultActionOnError) {
        if (section == null) {
            return new ItemConfig(defaultMaterialOnError, "Item Défaut (Section Null)", Collections.emptyList(), defaultActionOnError, null, 0, false, null, null);
        }

        String material = section.getString("material", defaultMaterialOnError);
        String name = section.getString("name-template", section.getString("name", ""));
        List<String> lore = section.getStringList("lore-template");
        if (lore.isEmpty() && section.isList("lore")) lore = section.getStringList("lore");
        String action = section.getString("action", defaultActionOnError).toUpperCase(Locale.ROOT);
        String command = section.getString("command");
        int modelData = section.getInt("custom-model-data", 0);
        boolean glow = section.getBoolean("glow", false);
        SoundConfig sound = loadSoundConfig(section.getConfigurationSection("click-sound"), null);

        Map<String, String> nbtMap = null;
        ConfigurationSection nbtSection = section.getConfigurationSection("nbt");
        if (nbtSection != null) {
            nbtMap = new HashMap<>();
            for (String key : nbtSection.getKeys(false)) {
                nbtMap.put(key, nbtSection.getString(key));
            }
        }
        return new ItemConfig(material, name, lore, action, command, modelData, glow, nbtMap, sound);
    }

    private void loadSons() {
        Map<String, SoundConfig> loaded = new HashMap<>();
        ConfigurationSection section = config.getConfigurationSection("sons");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                SoundConfig sound = loadSoundConfig(section.getConfigurationSection(key), null);
                if (sound != null) loaded.put(key, sound);
            }
        }
        sons = Map.copyOf(loaded);
    }

    /** Joue au joueur le son sons.<categorie> du config.yml ; une catégorie absente ou sur « none » ne joue rien. */
    public void play(org.bukkit.entity.Player player, String category) {
        SoundConfig sound = sons.get(category);
        if (player == null || sound == null || sound.sound == null) return;
        player.playSound(player.getLocation(), sound.sound, sound.volume, sound.pitch);
    }

    private SoundConfig loadSoundConfig(ConfigurationSection section, SoundConfig defaultConfig) {
        if (section == null) return defaultConfig;
        String raw = section.getString("sound");
        if (raw != null && (raw.isBlank() || raw.trim().equalsIgnoreCase("none"))) {
            return new SoundConfig(null, 1f, 1f);
        }
        Sound sound = raw == null
            ? (defaultConfig != null ? defaultConfig.sound : Sound.UI_BUTTON_CLICK)
            : sound(raw);
        if (sound == null) {
            plugin.getLogger().warning("Son invalide dans la config: '" + raw + "' (section: " + section.getCurrentPath() + ").");
            return defaultConfig != null ? defaultConfig : new SoundConfig(Sound.UI_BUTTON_CLICK, 1.0f, 1.0f);
        }
        float volume = (float) section.getDouble("volume", defaultConfig != null ? defaultConfig.volume : 1.0);
        float pitch = (float) section.getDouble("pitch", defaultConfig != null ? defaultConfig.pitch : 1.0);
        return new SoundConfig(sound, volume, pitch);
    }

    /**
     * Son lu en config : ancien nom (ENTITY_PLAYER_LEVELUP) ou clé (minecraft:entity.player.levelup). Un nom
     * inconnu rend null (l'appelant prévient dans la console).
     */
    private static Sound sound(String raw) {
        return NomsJeu.son(raw, null, null);
    }

    private List<Integer> getDefaultSlotsForGui(String guiBasePath, int guiSize) {
        List<Integer> defaultSlots = new ArrayList<>();
        if (guiSize == 54) {
            for (int i = 10; i <= 16; i++) defaultSlots.add(i);
            for (int i = 19; i <= 25; i++) defaultSlots.add(i);
            for (int i = 28; i <= 34; i++) defaultSlots.add(i);
            for (int i = 37; i <= 43; i++) defaultSlots.add(i);
        } else if (guiSize == 45) {
            for (int i = 10; i <= 16; i++) defaultSlots.add(i);
            for (int i = 19; i <= 25; i++) defaultSlots.add(i);
            for (int i = 28; i <= 34; i++) defaultSlots.add(i);
        } else if (guiSize == 36) {
            for (int i = 10; i <= 16; i++) defaultSlots.add(i);
            for (int i = 19; i <= 25; i++) defaultSlots.add(i);
        } else if (guiSize == 27) {
            for (int i = 10; i <= 16; i++) defaultSlots.add(i);
        } else {
            int startSlot = (guiSize >= 18) ? 10 : 0;
            int endSlot = guiSize - (guiSize >= 18 ? 10 : 1);
            for (int i = startSlot; i <= endSlot && defaultSlots.size() < (guiSize > 9 ? guiSize - 9 : guiSize); i++) {
                if (i % 9 != 0 && (i + 1) % 9 != 0) defaultSlots.add(i);
            }
        }
        return defaultSlots;
    }

    private List<Integer> parseSlots(List<String> slotStrings) {
        List<Integer> slots = new ArrayList<>();
        if (slotStrings == null) return slots;
        for (String s : slotStrings) {
            if (s == null || s.trim().isEmpty()) continue;
            s = s.trim();
            if (s.contains("-")) {
                String[] parts = s.split("-");
                if (parts.length == 2) {
                    try {
                        int start = Integer.parseInt(parts[0].trim());
                        int end = Integer.parseInt(parts[1].trim());
                        for (int i = start; i <= end; i++) slots.add(i);
                    } catch (NumberFormatException e) {
                        plugin.getLogger().warning("Format de slot (range) invalide: '" + s + "'");
                    }
                }
            } else {
                try {
                    slots.add(Integer.parseInt(s));
                } catch (NumberFormatException e) {
                    plugin.getLogger().warning("Format de slot (single) invalide: '" + s + "'");
                }
            }
        }
        return slots.stream().distinct().collect(Collectors.toList());
    }

    /** Montant écrit comme ailleurs sur le serveur : « 50 000 », « 1 500,50 ». */
    public static String money(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return "0";
        }
        BigDecimal rounded = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
        long whole = rounded.setScale(0, RoundingMode.DOWN).longValue();
        int cents = rounded.subtract(BigDecimal.valueOf(whole)).abs().movePointRight(2).intValue();
        String sign = rounded.signum() < 0 ? "-" : "";
        String digits = Long.toString(Math.abs(whole));
        StringBuilder grouped = new StringBuilder();
        int head = digits.length() % 3;
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (i - head) % 3 == 0) {
                grouped.append(' ');
            }
            grouped.append(digits.charAt(i));
        }
        return sign + grouped + (cents == 0 ? "" : "," + (cents < 10 ? "0" : "") + cents);
    }

    /** Échéance d'une mise en avant au format de featured-warps.date-format (« Permanent » pour une mise en avant sans fin). */
    public String date(long timestamp) {
        if (timestamp >= Long.MAX_VALUE / 2) {
            return wordPermanent;
        }
        SimpleDateFormat format;
        try {
            format = new SimpleDateFormat(featuredDateTimeFormat);
        } catch (IllegalArgumentException | NullPointerException e) {
            format = new SimpleDateFormat("dd/MM/yyyy HH:mm");
        }
        return format.format(new Date(timestamp));
    }

    /** Durée en millisecondes (« 1w12h ») ; Long.MAX_VALUE / 2 pour « permanent », 0 pour un texte illisible. */
    public static long parseDuration(String durationStr) {
        if (durationStr == null) {
            return 0;
        }
        if ("permanent".equalsIgnoreCase(durationStr.strip()) || "perm".equalsIgnoreCase(durationStr.strip())) {
            return Long.MAX_VALUE / 2;
        }
        long totalMillis = 0;
        // neuf chiffres au plus : aucun dépassement possible
        Matcher matcher = Pattern.compile("(\\d{1,9})([wdhms])").matcher(durationStr.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            long val = Long.parseLong(matcher.group(1));
            switch (matcher.group(2)) {
                case "w":
                    totalMillis += TimeUnit.DAYS.toMillis(val * 7);
                    break;
                case "d":
                    totalMillis += TimeUnit.DAYS.toMillis(val);
                    break;
                case "h":
                    totalMillis += TimeUnit.HOURS.toMillis(val);
                    break;
                case "m":
                    totalMillis += TimeUnit.MINUTES.toMillis(val);
                    break;
                case "s":
                    totalMillis += TimeUnit.SECONDS.toMillis(val);
                    break;
            }
        }
        return totalMillis;
    }

    public static String formatDuration(long millis, String formatTemplate) {
        if (millis >= Long.MAX_VALUE / 2) return wordPermanent;
        if (millis <= 0) return wordExpired;

        long days = TimeUnit.MILLISECONDS.toDays(millis);
        millis -= TimeUnit.DAYS.toMillis(days);
        long hours = TimeUnit.MILLISECONDS.toHours(millis);
        millis -= TimeUnit.HOURS.toMillis(hours);
        long minutes = TimeUnit.MILLISECONDS.toMinutes(millis);
        millis -= TimeUnit.MINUTES.toMillis(minutes);
        long seconds = TimeUnit.MILLISECONDS.toSeconds(millis);

        String result = formatTemplate;
        result = result.replace("%d%", String.valueOf(days))
            .replace("%h%", String.valueOf(hours))
            .replace("%m%", String.valueOf(minutes))
            .replace("%s%", String.valueOf(seconds));

        if (formatTemplate.contains("%j")) result = result.replace("%j", days == 1 ? wordDay : wordDays);

        return result.trim();
    }
}

package org.Cry_Legende.sHSSBWarpsGUI;

import com.bgsoftware.superiorskyblock.api.SuperiorSkyblock;
import com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI;
import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;
import org.Cry_Legende.sHSSBWarpsGUI.commands.CommandManager;
import org.Cry_Legende.sHSSBWarpsGUI.commands.AdminCommand;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfigManager;
import org.Cry_Legende.sHSSBWarpsGUI.config.Messages;
import org.Cry_Legende.sHSSBWarpsGUI.dialog.WarpDialogs;
import org.Cry_Legende.sHSSBWarpsGUI.gui.GuiListener;
import org.Cry_Legende.sHSSBWarpsGUI.hooks.PAPIHook;
import org.Cry_Legende.sHSSBWarpsGUI.hooks.PapiExpansion;
import org.Cry_Legende.sHSSBWarpsGUI.hooks.VaultHook;
import org.Cry_Legende.sHSSBWarpsGUI.managers.FavoritesManager;
import org.Cry_Legende.sHSSBWarpsGUI.managers.FeaturedWarpsManager;
import org.Cry_Legende.sHSSBWarpsGUI.managers.NewWarps;
import org.Cry_Legende.sHSSBWarpsGUI.managers.RandomWarps;
import org.Cry_Legende.sHSSBWarpsGUI.managers.WarpArrivals;
import org.Cry_Legende.sHSSBWarpsGUI.managers.WarpCategories;
import org.Cry_Legende.sHSSBWarpsGUI.managers.WarpChunks;
import org.Cry_Legende.sHSSBWarpsGUI.managers.WarpCleanup;
import org.Cry_Legende.sHSSBWarpsGUI.managers.WarpManager;
import org.Cry_Legende.sHSSBWarpsGUI.managers.WarpSearches;
import org.Cry_Legende.sHSSBWarpsGUI.managers.WarpVisitManager;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ChatUtils;
import org.Cry_Legende.sHSSBWarpsGUI.utils.PlayerChatInput;
import org.Cry_Legende.socle.DialogBlindness;
import org.Cry_Legende.socle.FichierConfig;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.permissions.Permission;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.logging.Level;

public class SHSSBWarpsGUI extends JavaPlugin {

    /** Sections de config.yml dont les clés sont du contenu (objets des menus, catégories) : les exemples du jar n'y sont jamais ajoutés. */
    private static final String[] CONFIG_CONTENTS = {"main-gui.items", "player-warps-gui.items", "manage-warp-gui.items",
        "categories-gui.items", "warp-categories.list"};

    /** Ticks pendant lesquels le chunk d'un warp reste chargé après la fin du délai de téléportation. */
    private static final long KEEP_AFTER_WARMUP_TICKS = 100L;

    private static SHSSBWarpsGUI instance;
    private Thread mainThread;
    private ConfigManager configManager;
    // config.yml, avec les réglages du jar en valeurs par défaut
    private volatile YamlConfiguration config;
    // Textes de messages.yml, avec les défauts du jar
    private volatile YamlConfiguration texts;
    private WarpManager warpManager;
    private WarpVisitManager warpVisitManager;
    private FeaturedWarpsManager featuredWarpsManager;
    private FavoritesManager favoritesManager;
    private WarpCleanup warpCleanup;
    private WarpArrivals warpArrivals;
    private WarpChunks warpChunks;
    private WarpCategories warpCategories;
    private WarpSearches warpSearches;
    private RandomWarps randomWarps;
    private NewWarps newWarps;
    private VaultHook vaultHook;
    private PAPIHook papiHook;
    // retire les placeholders du plugin ; null sans PlaceholderAPI
    private Runnable papiExpansion;
    private GuiListener guiListenerInstance;
    private PlayerChatInput playerChatInputListener;
    // null sur un serveur sans dialogues (avant 1.21.6) : tout passe alors par le chat
    private WarpDialogs warpDialogs;
    // Aveugle le joueur tant qu'un dialogue est affiché ; null sur un serveur sans dialogues
    private DialogBlindness dialogBlindness;

    @Override
    public void onEnable() {
        instance = this;
        mainThread = Thread.currentThread();
        registerPermissions();

        if (Bukkit.getPluginManager().getPlugin("SuperiorSkyblock2") == null) {
            getLogger().severe("SuperiorSkyblock2 n'est pas trouvé ! Le plugin va se désactiver.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        this.configManager = new ConfigManager(this);
        try {
            config = loadConfigFile();
        } catch (IOException | InvalidConfigurationException e) {
            getLogger().warning("config.yml illisible, réglages du jar utilisés : " + e.getMessage());
            config = jarConfig();
        }
        // Crée messages.yml au premier démarrage, avec les textes des anciennes sections de config.yml
        Messages.prepare(this);
        try {
            texts = Messages.load(this);
        } catch (IOException | InvalidConfigurationException e) {
            getLogger().warning("messages.yml illisible, textes du jar utilisés : " + e.getMessage());
            texts = Messages.defaults(this);
        }
        configManager.loadConfigs();

        this.featuredWarpsManager = new FeaturedWarpsManager(this, new File(getDataFolder(), "featured_warps.yml"));
        this.favoritesManager = new FavoritesManager(this);
        this.warpManager = new WarpManager(this);
        this.warpVisitManager = new WarpVisitManager(this);
        this.warpCategories = new WarpCategories(this);
        this.warpCleanup = new WarpCleanup(this);
        this.warpArrivals = new WarpArrivals(this);
        this.warpChunks = new WarpChunks(this);
        this.warpSearches = new WarpSearches(this);
        this.randomWarps = new RandomWarps(this);
        this.newWarps = new NewWarps(this);

        setupHooks();
        registerCommands();
        registerListeners();
        warpCleanup.start();
        warpArrivals.start();
        warpChunks.start();
        newWarps.start();
        closeMenus(true);
    }

    /**
     * Déclare au serveur les permissions de plugin.yml qu'il ne connaît pas : un chargement à chaud (plugman load) ne
     * les enregistre pas, et une permission « default: true » serait alors refusée aux joueurs. Rien à un démarrage normal.
     */
    private void registerPermissions() {
        PluginManager pm = getServer().getPluginManager();
        int added = 0;
        for (Permission permission : getPluginMeta().getPermissions()) {
            if (pm.getPermission(permission.getName()) == null) {
                pm.addPermission(permission);
                added++;
            }
        }
        if (added > 0) {
            getLogger().info(added + " permission(s) déclarée(s) au serveur, absentes après un chargement à chaud.");
        }
    }

    /**
     * Ferme les menus du plugin ouverts par les joueurs. Au déchargement : un menu resté ouvert ne serait plus protégé
     * et ses objets (icônes des warps comprises) pourraient être pris. Au chargement ({@code stale} vrai) : ferme ceux
     * d'une version précédente du plugin restés ouverts après un rechargement à chaud.
     */
    private void closeMenus(boolean stale) {
        String ours = SHSSBWarpsGUI.class.getPackageName() + ".";
        for (Player player : getServer().getOnlinePlayers()) {
            InventoryHolder holder = player.getOpenInventory().getTopInventory().getHolder(false);
            if (holder != null && holder.getClass().getName().startsWith(ours)
                && (!stale || holder.getClass().getClassLoader() != getClassLoader())) {
                player.closeInventory();
            }
        }
    }

    @Override
    public void onDisable() {
        if (configManager != null) {
            closeMenus(false);
        }
        if (warpCleanup != null) {
            warpCleanup.stop();
        }
        if (warpArrivals != null) {
            warpArrivals.stop();
        }
        if (warpChunks != null) {
            warpChunks.stop();
        }
        if (newWarps != null) {
            newWarps.stop();
        }
        if (papiExpansion != null) {
            papiExpansion.run();
        }
        if (featuredWarpsManager != null) {
            featuredWarpsManager.saveFeaturedWarps();
            featuredWarpsManager.stopExpiryCheckTask();
        }
        if (favoritesManager != null) {
            favoritesManager.saveFavorites();
        }
        if (warpVisitManager != null) {
            warpVisitManager.saveVisits();
        }
        if (warpCategories != null) {
            warpCategories.save();
        }
        if (playerChatInputListener != null) {
            PlayerChatInput.clearAllPendingActions();
        }
        if (warpDialogs != null) {
            warpDialogs.clear();
        }
        if (dialogBlindness != null) {
            dialogBlindness.shutdown();
        }
    }

    /**
     * Configure les hooks pour Vault (économie) et PlaceholderAPI.
     */
    private void setupHooks() {
        this.vaultHook = new VaultHook(this);
        if (!vaultHook.setupEconomy()) {
            getLogger().warning("Aucune économie trouvée par Vault : la mise en avant payante et les warps payants sont refusés.");
        }

        this.papiHook = new PAPIHook();
        if (!papiHook.isEnabled()) {
            getLogger().info("PlaceholderAPI non détecté.");
        } else {
            papiExpansion = PapiExpansion.enable(this);
        }
    }

    /**
     * Enregistre les commandes définies dans le plugin.yml.
     */
    private void registerCommands() {
        // Commande d'administration /shssbwarpsgui (anciens noms : /swgadmin, /shssbwarps)
        AdminCommand adminCommand = new AdminCommand(this);
        Objects.requireNonNull(getCommand("shssbwarpsgui")).setExecutor(adminCommand);
        Objects.requireNonNull(getCommand("shssbwarpsgui")).setTabCompleter(adminCommand);
    }

    /**
     * Relit config.yml et messages.yml. Les deux sont lus à part et ne remplacent l'état en cours que s'ils sont
     * valides ; sinon l'ancienne configuration reste active. Les fichiers de données (favoris, visites, warps mis en
     * avant) et la base ne sont pas touchés.
     */
    public void reload() throws ReloadException {
        String file = "config.yml";
        YamlConfiguration loadedConfig;
        YamlConfiguration loaded;
        try {
            loadedConfig = loadConfigFile();
            file = "messages.yml";
            loaded = Messages.load(this);
        } catch (IOException | InvalidConfigurationException e) {
            throw new ReloadException(file, e);
        }
        config = loadedConfig;
        texts = loaded;
        configManager.loadConfigs();
        if (dialogBlindness != null) {
            dialogBlindness.setEnabled(getConfig().getBoolean("aveugler-pendant-dialogues", true));
        }
    }

    /** Fichier de configuration illisible pendant un reload. */
    public static final class ReloadException extends Exception {

        private final String file;
        private final String detail;

        ReloadException(String file, Throwable cause) {
            super(file + " : " + firstLine(cause), cause);
            this.file = file;
            this.detail = firstLine(cause);
        }

        public String file() {
            return file;
        }

        public String detail() {
            return detail;
        }

        private static String firstLine(Throwable cause) {
            String message = cause.getMessage() == null ? cause.toString() : cause.getMessage();
            return message.lines().findFirst().orElse("");
        }
    }

    /** Textes de messages.yml (les défauts du jar complètent les clés absentes). */
    public YamlConfiguration getTexts() {
        return texts;
    }

    /**
     * config.yml lu par {@link FichierConfig} : les options nouvelles du jar y sont ajoutées (jamais les objets
     * d'exemple des menus), et le fichier du jar sert de valeurs par défaut.
     */
    @Override
    public FileConfiguration getConfig() {
        YamlConfiguration current = config;
        return current != null ? current : super.getConfig();
    }

    private YamlConfiguration loadConfigFile() throws IOException, InvalidConfigurationException {
        return FichierConfig.charger(this, "config.yml", CONFIG_CONTENTS);
    }

    /** Réglages du jar seuls, quand config.yml est illisible au démarrage. */
    private YamlConfiguration jarConfig() {
        YamlConfiguration yaml = new YamlConfiguration();
        try (InputStream in = getResource("config.yml")) {
            if (in != null) {
                yaml.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        } catch (IOException ignored) {
            // config vide : chaque lecture prend la valeur par défaut du code
        }
        return yaml;
    }

    /**
     * Enregistre tous les listeners nécessaires au plugin.
     */
    private void registerListeners() {
        // Enregistre le listener qui intercepte les commandes /is pour nous
        Bukkit.getPluginManager().registerEvents(new CommandManager(this), this);

        // Enregistre les listeners pour les GUIs et la saisie de chat
        this.guiListenerInstance = new GuiListener(this);
        Bukkit.getPluginManager().registerEvents(this.guiListenerInstance, this);

        this.playerChatInputListener = new PlayerChatInput(this);

        // Saisies par dialogue natif (clients 1.21.6+) ; indisponibles avant 1.21.6, le chat reste alors la seule saisie
        try {
            Class.forName("io.papermc.paper.event.player.PlayerCustomClickEvent");
            this.dialogBlindness = new DialogBlindness(this, getConfig().getBoolean("aveugler-pendant-dialogues", true));
            this.warpDialogs = new WarpDialogs(this, dialogBlindness);
        } catch (ClassNotFoundException | LinkageError e) {
            this.warpDialogs = null;
            getLogger().info("Dialogues indisponibles sur ce serveur : saisie dans le chat.");
        }
    }

    // --- Getters pour accéder aux composants du plugin ---

    public static SHSSBWarpsGUI getInstance() {
        return instance;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public WarpManager getWarpManager() {
        return warpManager;
    }

    public WarpVisitManager getWarpVisitManager() {
        return warpVisitManager;
    }

    public FeaturedWarpsManager getFeaturedWarpsManager() {
        return featuredWarpsManager;
    }

    public FavoritesManager getFavoritesManager() {
        return favoritesManager;
    }

    public WarpCategories getWarpCategories() {
        return warpCategories;
    }

    public WarpSearches getWarpSearches() {
        return warpSearches;
    }

    public RandomWarps getRandomWarps() {
        return randomWarps;
    }

    public NewWarps getNewWarps() {
        return newWarps;
    }

    public WarpCleanup getWarpCleanup() {
        return warpCleanup;
    }

    public VaultHook getVaultHook() {
        return vaultHook;
    }

    public PAPIHook getPapiHook() {
        return papiHook;
    }

    /**
     * Lance {@code action} sur le fil principal : tout de suite si l'appel en vient, sinon au tick suivant. Bukkit.isPrimaryThread()
     * ne suffit pas : il dit oui aussi sur le fil d'un monde, d'où revient par exemple le chargement d'un chunk.
     *
     * @return faux si le plugin est arrêté : l'action n'est alors jamais lancée
     */
    public boolean onMain(Runnable action) {
        if (Thread.currentThread() == mainThread) {
            action.run();
            return true;
        }
        if (!isEnabled()) {
            return false;
        }
        Bukkit.getScheduler().runTask(this, action);
        return true;
    }

    /** Vrai si le joueur est en ligne et visible pour {@code viewer} (un joueur invisible ne l'est pas). */
    public boolean isVisibleOnline(Player viewer, UUID id) {
        Player local = Bukkit.getPlayer(id);
        return local != null && viewer.canSee(local);
    }

    /**
     * Téléportation de SuperiorSkyblock2 : prix du warp, délai annulé si le joueur bouge (avec ses messages), contrôle de
     * sécurité de l'emplacement. {@code arrival} est lancé à l'arrivée du joueur au warp.
     * <p>
     * Le chunk du warp est chargé avant, hors du fil principal ({@link WarpChunks}) : le contrôle de sécurité le trouve
     * déjà chargé. Île supprimée ou warp retiré pendant ce chargement : refus, comme au clic.
     */
    public void warpHere(SuperiorPlayer sPlayer, Island island, IslandWarp warp, Runnable arrival) {
        Player player = sPlayer.asPlayer();
        if (player == null) {
            island.warpPlayer(sPlayer, warp.getName());
            return;
        }
        Location target = warp.getLocation();
        long warmup = Math.max(0L, getSuperiorSkyblock().getSettings().getWarpsWarmup());
        // même règle que SuperiorSkyblock2 pour le délai : le chunk doit rester chargé jusqu'à la fin de celui-ci
        boolean waits = warmup > 0 && !sPlayer.hasBypassModeEnabled() && !sPlayer.hasPermission("superior.admin.bypass.warmup");
        long keepTicks = waits ? warmup / 50L + KEEP_AFTER_WARMUP_TICKS : 0L;
        String warpName = warp.getName();
        warpChunks.whenLoaded(player, target, keepTicks, () -> {
            if (SuperiorSkyblockAPI.getIslandByUUID(island.getUniqueId()) != island) {
                ChatUtils.sendMessage(player, configManager.msgIslandNotFound);
                configManager.play(player, "refus");
                return;
            }
            if (island.getWarp(warpName) == null) {
                ChatUtils.sendMessage(player, configManager.msgWarpNotFound.replace("%warp_name%", warpName));
                configManager.play(player, "refus");
                return;
            }
            if (arrival != null) {
                warpArrivals.expect(player, target, warmup + 30_000L, arrival);
            }
            island.warpPlayer(sPlayer, warpName);
        });
    }

    public SuperiorSkyblock getSuperiorSkyblock() {
        return SuperiorSkyblockAPI.getSuperiorSkyblock();
    }

    public GuiListener getGuiListener() {
        return guiListenerInstance;
    }

    /**
     * Saisies par dialogue natif, ou null si le serveur ne les gère pas.
     */
    public WarpDialogs getWarpDialogs() {
        return warpDialogs;
    }
}
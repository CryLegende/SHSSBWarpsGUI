package org.Cry_Legende.sHSSBWarpsGUI.managers;

import com.bgsoftware.superiorskyblock.api.events.IslandCreateWarpEvent;
import com.bgsoftware.superiorskyblock.api.events.IslandOpenWarpEvent;
import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfigManager;
import org.Cry_Legende.sHSSBWarpsGUI.utils.AtomicFiles;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ChatUtils;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpRules;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Nouveaux warps des îles en favori. Un warp est nouveau quand il devient public (créé, ou rendu public) sans avoir encore reçu
 * de visite : un vieux warp fermé puis rouvert n'en est pas un. Le chef a d'abord {@code new-warp.delay-seconds} pour le nommer
 * ou le fermer, puis les joueurs connectés qui ont l'île en favori reçoivent un message cliquable, une fois par île et par jour.
 * <p>
 * L'heure du dernier nouveau warp de chaque île est gardée (new_warps.yml) : un redémarrage ne prévient pas deux fois, et
 * un joueur absent l'apprend à sa connexion ({@link #absence}).
 */
public final class NewWarps implements Listener {

    private final SHSSBWarpsGUI plugin;
    private final File file;
    /** Heure du dernier nouveau warp annoncé, par chef d'île. */
    private final Map<UUID, Long> openings = new ConcurrentHashMap<>();
    /** Texte « pendant votre absence » de chaque joueur connecté qui a quelque chose à apprendre, jusqu'à son départ. */
    private final Map<UUID, String> absences = new ConcurrentHashMap<>();
    private final Object fileLock = new Object();
    private long version;
    private long written;

    public NewWarps(SHSSBWarpsGUI plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "new_warps.yml");
        load();
    }

    public void start() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    public void stop() {
        HandlerList.unregisterAll(this);
        absences.clear();
    }

    // ------------------------------------------------------------------ un warp s'ouvre

    /** Fil principal. Ce warp vient de devenir public. */
    public void opened(Island island, IslandWarp warp) {
        if (!plugin.getConfig().getBoolean("new-warp.enabled", true) || visited(island, warp)) {
            return;
        }
        long delay = 20L * Math.max(0, plugin.getConfig().getInt("new-warp.delay-seconds", 60));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> announce(island, warp), Math.max(1L, delay));
    }

    private boolean visited(Island island, IslandWarp warp) {
        UUID owner = WarpRules.ownerOf(island);
        return owner == null || plugin.getWarpVisitManager().getVisitCount(owner, warp.getName()) > 0;
    }

    private void announce(Island island, IslandWarp warp) {
        UUID owner = WarpRules.ownerOf(island);
        // supprimé ou fermé pendant le délai (son nom, lui, a pu changer) ; île dissoute ou verrouillée
        if (owner == null || WarpRules.ownedIsland(owner) != island || island.getWarp(warp.getName()) != warp
            || warp.hasPrivateFlag() || island.isLocked()) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = openings.get(owner);
        if (last != null && day(last).equals(day(now))) {
            return;
        }
        openings.put(owner, now);
        saveAsync();

        SuperiorPlayer chief = island.getOwner();
        ConfigManager cfg = plugin.getConfigManager();
        String message = cfg.text("new-warp.online").replace("%owner_name%", chief.getName())
            .replace("%warp_name%", ChatUtils.unclickable(ChatUtils.plain(warp.getName(), cfg.warpNames.maxLength())));
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (concerns(player, owner, island)) {
                ChatUtils.sendClickable(player, message, cfg.text("new-warp.hover"));
                cfg.play(player, "info");
            }
        }
    }

    /** Le joueur a cette île en favori et peut y aller. */
    private boolean concerns(Player player, UUID owner, Island island) {
        if (!plugin.getFavoritesManager().isFavorite(player.getUniqueId(), owner)) {
            return false;
        }
        SuperiorPlayer superiorPlayer = WarpRules.known(player.getUniqueId());
        return superiorPlayer != null && !island.isMember(superiorPlayer) && !island.isBanned(superiorPlayer);
    }

    private static LocalDate day(long time) {
        return Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate();
    }

    /** L'île a changé de chef : ce qu'elle a annoncé passe à son nom. */
    public void moveOwner(UUID oldOwner, UUID newOwner) {
        Long moved = oldOwner.equals(newOwner) ? null : openings.remove(oldOwner);
        if (moved != null) {
            openings.put(newOwner, moved);
            saveAsync();
        }
    }

    // ------------------------------------------------------------------ joueurs absents

    /** Ligne pour « Pendant votre absence », gardée jusqu'au départ du joueur ; vide s'il n'y a rien à dire. */
    public String absence(UUID player) {
        return absences.getOrDefault(player, "");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        List<UUID> favorites = plugin.getFavoritesManager().getFavorites(player.getUniqueId());
        if (favorites.isEmpty() || openings.isEmpty()) {
            return;
        }
        // à la connexion, la dernière fois que le serveur l'a vu (0 s'il n'est jamais venu)
        long lastSeen = player.getLastPlayed();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            String text = lastSeen <= 0 || !player.isOnline() ? "" : describe(player, favorites, lastSeen);
            if (!text.isEmpty()) {
                absences.put(player.getUniqueId(), text);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        absences.remove(event.getPlayer().getUniqueId());
    }

    private String describe(Player player, List<UUID> favorites, long lastSeen) {
        if (!plugin.getConfig().getBoolean("new-warp.enabled", true)) {
            return "";
        }
        List<String> owners = new ArrayList<>();
        long oldest = System.currentTimeMillis() - keepMillis();
        for (UUID owner : favorites) {
            Long opening = openings.get(owner);
            if (opening == null || opening <= lastSeen || opening < oldest) {
                continue;
            }
            // tout fermé ou supprimé depuis : il n'y a plus rien à aller voir
            Island island = WarpRules.ownedIsland(owner);
            if (island != null && !island.isLocked() && concerns(player, owner, island) && WarpRules.hasPublicWarps(owner)) {
                owners.add(island.getOwner().getName());
            }
        }
        ConfigManager cfg = plugin.getConfigManager();
        return switch (owners.size()) {
            case 0 -> "";
            case 1 -> cfg.text("new-warp.absence-one").replace("%owner_name%", owners.get(0));
            default -> cfg.text("new-warp.absence-many").replace("%count%", String.valueOf(owners.size()));
        };
    }

    // ------------------------------------------------------------------ SuperiorSkyblock2 (commandes, pancartes, menus)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCreateWarp(IslandCreateWarpEvent event) {
        Island island = event.getIsland();
        String name = event.getWarpName();
        // au tick suivant : le warp existe alors
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            IslandWarp warp = island.getWarp(name);
            if (warp != null && !warp.hasPrivateFlag()) {
                opened(island, warp);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpenWarp(IslandOpenWarpEvent event) {
        Island island = event.getIsland();
        IslandWarp warp = event.getIslandWarp();
        plugin.getServer().getScheduler().runTask(plugin, () -> opened(island, warp));
    }

    // ------------------------------------------------------------------ fichier

    private long keepMillis() {
        return 86_400_000L * Math.max(1, plugin.getConfig().getInt("new-warp.keep-days", 14));
    }

    private void load() {
        if (!file.isFile()) {
            return;
        }
        ConfigurationSection section = YamlConfiguration.loadConfiguration(file).getConfigurationSection("new-warps");
        if (section == null) {
            return;
        }
        long oldest = System.currentTimeMillis() - keepMillis();
        for (String key : section.getKeys(false)) {
            long time = section.getLong(key);
            try {
                if (time >= oldest) {
                    openings.put(UUID.fromString(key), time);
                }
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("new_warps.yml : chef d'île illisible ignoré (" + key + ").");
            }
        }
    }

    private void saveAsync() {
        YamlConfiguration yaml = new YamlConfiguration();
        ConfigurationSection section = yaml.createSection("new-warps");
        long id;
        synchronized (this) {
            openings.forEach((owner, time) -> section.set(owner.toString(), time));
            id = ++version;
        }
        try {
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> write(yaml, id));
        } catch (RuntimeException disabled) {
            write(yaml, id);
        }
    }

    private void write(YamlConfiguration yaml, long id) {
        synchronized (fileLock) {
            if (id <= written) {
                return;
            }
            try {
                AtomicFiles.write(file, yaml.saveToString());
                written = id;
            } catch (IOException e) {
                plugin.getLogger().severe("Impossible d'écrire new_warps.yml : " + e.getMessage());
            }
        }
    }
}

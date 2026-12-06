package org.Cry_Legende.sHSSBWarpsGUI.managers;

import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.utils.AtomicFiles;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpRules;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

/**
 * Compteurs de visites des warps, par chef d'île et par nom de warp (en minuscules). Une visite compte quand le joueur
 * arrive au warp, au plus une fois par joueur et par warp pendant {@code visit-counter.cooldown-seconds} ; les membres
 * de l'île ne comptent pas.
 */
public class WarpVisitManager {

    /** Mode réseau : chaque changement passe par la base commune au lieu du fichier. */
    public interface Sink {

        /** Une visite, ajoutée par incrément atomique. */
        void counted(UUID owner, String warpKey);

        /** Compteur d'un warp qui n'existe plus. */
        void removed(UUID owner, String warpKey);

        /** Le compteur suit le warp renommé. */
        void renamed(UUID owner, String oldKey, String newKey);

        /** L'île a changé de chef : ses compteurs passent au nouveau chef. */
        void ownerChanged(UUID oldOwner, UUID newOwner);
    }

    /** Un compteur : chef d'île et nom du warp en minuscules. */
    public record Entry(UUID owner, String warpKey) {
    }

    private final SHSSBWarpsGUI plugin;
    private final File visitsFile;

    private final Map<UUID, Map<String, Integer>> visitCounts = new ConcurrentHashMap<>();
    private final VisitCooldowns cooldowns = new VisitCooldowns();

    private final AtomicBoolean dirty = new AtomicBoolean(false);
    private volatile Sink sink;

    public WarpVisitManager(SHSSBWarpsGUI plugin) {
        this.plugin = plugin;
        this.visitsFile = new File(plugin.getDataFolder(), "warp_visits.yml");
        loadVisits();
        startMaintenanceTask();
    }

    /** Clé d'un warp dans les compteurs (et dans la base du réseau). */
    public static String key(String warpName) {
        return warpName.toLowerCase(Locale.ROOT);
    }

    /**
     * YAML de warp_visits.yml : un nom de warp peut contenir un point, qui ne doit pas devenir un sous-chemin (« a.b »
     * serait écrit « a: b: » et son compteur perdu au chargement suivant).
     */
    public static YamlConfiguration visitsYaml() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('\u0000');
        return yaml;
    }

    /** warp_visits.yml lu avec {@link #visitsYaml()} ; un fichier illisible donne des compteurs vides, comme avant. */
    public static YamlConfiguration readVisitsFile(File file) {
        YamlConfiguration yaml = visitsYaml();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            SHSSBWarpsGUI.getInstance().getLogger().log(Level.SEVERE, "warp_visits.yml illisible : " + e.getMessage());
        }
        return yaml;
    }

    public void loadVisits() {
        visitCounts.clear();
        if (!visitsFile.isFile()) {
            return;
        }
        YamlConfiguration visitsConfig = readVisitsFile(visitsFile);
        ConfigurationSection visitsSection = visitsConfig.getConfigurationSection("visits");
        if (visitsSection == null) {
            return;
        }
        for (String ownerUuidStr : visitsSection.getKeys(false)) {
            try {
                UUID ownerUuid = UUID.fromString(ownerUuidStr);
                ConfigurationSection warpsSection = visitsSection.getConfigurationSection(ownerUuidStr);
                if (warpsSection != null) {
                    Map<String, Integer> warpVisits = new ConcurrentHashMap<>();
                    for (String warpName : warpsSection.getKeys(false)) {
                        warpVisits.put(key(warpName), warpsSection.getInt(warpName));
                    }
                    if (!warpVisits.isEmpty()) {
                        visitCounts.put(ownerUuid, warpVisits);
                    }
                }
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("UUID invalide dans warp_visits.yml : " + ownerUuidStr);
            }
        }
    }

    /**
     * Écrit les compteurs sur le disque (copie des compteurs en mémoire, écriture atomique : un arrêt brutal ne tronque pas
     * le fichier). Peut être appelée hors du fil principal.
     */
    public synchronized void saveVisits() {
        if (sink != null) {
            return;
        }
        dirty.set(false);
        YamlConfiguration config = visitsYaml();
        ConfigurationSection visitsSection = config.createSection("visits");

        visitCounts.forEach((ownerUuid, warpMap) -> {
            if (!warpMap.isEmpty()) {
                ConfigurationSection ownerSection = visitsSection.createSection(ownerUuid.toString());
                warpMap.forEach(ownerSection::set);
            }
        });

        try {
            AtomicFiles.write(visitsFile, config.saveToString());
        } catch (IOException e) {
            dirty.set(true);
            plugin.getLogger().severe("Impossible de sauvegarder le fichier warp_visits.yml : " + e.getMessage());
        }
    }

    /**
     * Toutes les cinq minutes : sauvegarde si des compteurs ont changé (un arrêt brutal du serveur ne perd pas toute la
     * session) et oubli des délais expirés (sans cela la table grossirait avec chaque couple visiteur/warp).
     */
    private void startMaintenanceTask() {
        plugin.getServer().getScheduler().runTaskTimerAsynchronously(plugin, () -> {
            cooldowns.prune(System.currentTimeMillis());
            if (dirty.get()) {
                saveVisits();
            }
        }, 20L * 300, 20L * 300);
    }

    /** Passe en mode réseau : le fichier n'est plus écrit, les compteurs viennent de la base (voir {@link #replaceAll}). */
    public void setSink(Sink sink) {
        this.sink = sink;
    }

    /** Remplace les compteurs par ceux de la base. Peut être appelée hors du fil principal. */
    public void replaceAll(Map<UUID, Map<String, Integer>> fresh) {
        fresh.forEach((owner, warps) -> visitCounts.put(owner, new ConcurrentHashMap<>(warps)));
        visitCounts.keySet().removeIf(owner -> !fresh.containsKey(owner));
    }

    /** Total d'un warp tel que la base vient de le rendre après une visite. */
    public void setVisitCount(UUID ownerUuid, String warpKey, int count) {
        visitCounts.computeIfAbsent(ownerUuid, k -> new ConcurrentHashMap<>()).put(warpKey, count);
    }

    public int getVisitCount(UUID ownerUuid, String warpName) {
        Map<String, Integer> ownerWarps = visitCounts.get(ownerUuid);
        return ownerWarps == null ? 0 : ownerWarps.getOrDefault(key(warpName), 0);
    }

    /** Copie de la liste des compteurs (pour retirer ceux des warps qui n'existent plus). */
    public List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        visitCounts.forEach((owner, warps) -> warps.keySet().forEach(warp -> entries.add(new Entry(owner, warp))));
        return entries;
    }

    /** Le warp n'existe plus : son compteur est retiré. */
    public void remove(UUID owner, String warpName) {
        String warpKey = key(warpName);
        boolean[] had = new boolean[1];
        // sous le verrou de l'entrée : un compteur ajouté au même moment ne tombe pas dans une table qui vient d'être retirée
        visitCounts.computeIfPresent(owner, (id, warps) -> {
            had[0] = warps.remove(warpKey) != null;
            return warps.isEmpty() ? null : warps;
        });
        Sink network = sink;
        if (network != null) {
            network.removed(owner, warpKey);
        } else if (had[0]) {
            dirty.set(true);
        }
    }

    /**
     * Le warp a été renommé : son compteur passe au nouveau nom. Un compteur resté au nouveau nom (ancien warp supprimé
     * du même nom) n'est pas celui de ce warp et disparaît.
     */
    public void rename(UUID owner, String oldName, String newName) {
        String oldKey = key(oldName);
        String newKey = key(newName);
        if (oldKey.equals(newKey)) {
            return;
        }
        Map<String, Integer> warps = visitCounts.get(owner);
        boolean changed = false;
        if (warps != null) {
            Integer count = warps.remove(oldKey);
            if (count != null) {
                warps.put(newKey, count);
                changed = true;
            } else {
                changed = warps.remove(newKey) != null;
            }
        }
        Sink network = sink;
        if (network != null) {
            network.renamed(owner, oldKey, newKey);
        } else if (changed) {
            dirty.set(true);
        }
    }

    /**
     * L'île a changé de chef : ses compteurs passent au nouveau chef. Pour un même nom de warp, le compteur de l'île
     * remplace celui que le nouveau chef aurait gardé d'une ancienne île.
     */
    public void moveOwner(UUID oldOwner, UUID newOwner) {
        if (oldOwner.equals(newOwner)) {
            return;
        }
        Map<String, Integer> moved = visitCounts.remove(oldOwner);
        if (moved != null && !moved.isEmpty()) {
            visitCounts.computeIfAbsent(newOwner, k -> new ConcurrentHashMap<>()).putAll(moved);
        }
        Sink network = sink;
        if (network != null) {
            network.ownerChanged(oldOwner, newOwner);
        } else if (moved != null) {
            dirty.set(true);
        }
    }

    /**
     * Compte une visite du joueur arrivé au warp : pas pour un membre de l'île, au plus une fois par joueur et par warp
     * pendant le délai de visit-counter.
     */
    public void incrementVisitCount(Player visitor, IslandWarp warp) {
        if (!plugin.getConfigManager().visitCounterEnabled) {
            return;
        }
        Island island = warp.getIsland();
        UUID ownerUuid = island == null ? null : WarpRules.ownerOf(island);
        if (ownerUuid == null) {
            return;
        }
        SuperiorPlayer sVisitor = WarpRules.known(visitor.getUniqueId());
        if (sVisitor == null || island.isMember(sVisitor)) {
            return;
        }

        UUID visitorUuid = visitor.getUniqueId();
        String warpKey = key(warp.getName());
        String uniqueWarpId = ownerUuid + ":" + warpKey;

        if (!cooldowns.tryStart(visitorUuid, uniqueWarpId, System.currentTimeMillis(),
                plugin.getConfigManager().visitCounterCooldownSeconds * 1000L)) {
            return;
        }

        visitCounts.compute(ownerUuid, (id, warps) -> {
            Map<String, Integer> table = warps == null ? new ConcurrentHashMap<>() : warps;
            table.merge(warpKey, 1, Integer::sum);
            return table;
        });
        Sink network = sink;
        if (network == null) {
            dirty.set(true);
        } else {
            network.counted(ownerUuid, warpKey);
        }
    }
}

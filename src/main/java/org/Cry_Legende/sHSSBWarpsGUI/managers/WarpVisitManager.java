package org.Cry_Legende.sHSSBWarpsGUI.managers;

import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.utils.AtomicFiles;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpRules;
import org.bukkit.configuration.ConfigurationSection;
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

/**
 * Compteurs de visites des warps, par chef d'île et par nom de warp (en minuscules). Une visite compte quand le joueur
 * arrive au warp, au plus une fois par joueur et par warp pendant {@code visit-counter.cooldown-seconds} ; les membres
 * de l'île ne comptent pas.
 */
public class WarpVisitManager {

    /** Un compteur : chef d'île et nom du warp en minuscules. */
    public record Entry(UUID owner, String warpKey) {
    }

    private final SHSSBWarpsGUI plugin;
    private final File visitsFile;

    private final Map<UUID, Map<String, Integer>> visitCounts = new ConcurrentHashMap<>();
    private final VisitCooldowns cooldowns = new VisitCooldowns();

    private final AtomicBoolean dirty = new AtomicBoolean(false);

    public WarpVisitManager(SHSSBWarpsGUI plugin) {
        this.plugin = plugin;
        this.visitsFile = new File(plugin.getDataFolder(), "warp_visits.yml");
        loadVisits();
        startMaintenanceTask();
    }

    /** Clé d'un warp dans les compteurs. */
    public static String key(String warpName) {
        return warpName.toLowerCase(Locale.ROOT);
    }

    /** Identifiant d'un warp dans les délais des visiteurs. */
    static String cooldownId(UUID owner, String warpKey) {
        return owner + ":" + warpKey;
    }

    /** Identifiant d'un warp après la cession de son île, le même pour celui d'une autre île. */
    static String movedId(String id, UUID oldOwner, UUID newOwner) {
        String before = cooldownId(oldOwner, "");
        return id.startsWith(before) ? cooldownId(newOwner, id.substring(before.length())) : id;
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

    public void loadVisits() {
        visitCounts.clear();
        ConfigurationSection visitsSection = AtomicFiles.read(visitsFile, visitsYaml(), plugin.getLogger()).getConfigurationSection("visits");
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
        if (had[0]) {
            dirty.set(true);
        }
    }

    /**
     * Le warp a été renommé : son compteur et les délais de ses visiteurs passent au nouveau nom. Un compteur resté au
     * nouveau nom (ancien warp supprimé du même nom) n'est pas celui de ce warp et disparaît.
     */
    public void rename(UUID owner, String oldName, String newName) {
        String oldKey = key(oldName);
        String newKey = key(newName);
        if (oldKey.equals(newKey)) {
            return;
        }
        String oldId = cooldownId(owner, oldKey);
        cooldowns.rename(id -> id.equals(oldId) ? cooldownId(owner, newKey) : id);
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
        if (changed) {
            dirty.set(true);
        }
    }

    /**
     * L'île a changé de chef : ses compteurs et les délais de ses visiteurs passent au nouveau chef. Pour un même nom de
     * warp, le compteur de l'île remplace celui que le nouveau chef aurait gardé d'une ancienne île.
     */
    public void moveOwner(UUID oldOwner, UUID newOwner) {
        if (oldOwner.equals(newOwner)) {
            return;
        }
        cooldowns.rename(id -> movedId(id, oldOwner, newOwner));
        Map<String, Integer> moved = visitCounts.remove(oldOwner);
        if (moved != null && !moved.isEmpty()) {
            visitCounts.computeIfAbsent(newOwner, k -> new ConcurrentHashMap<>()).putAll(moved);
        }
        if (moved != null) {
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

        if (!cooldowns.tryStart(visitorUuid, cooldownId(ownerUuid, warpKey), System.currentTimeMillis(),
                plugin.getConfigManager().visitCounterCooldownSeconds * 1000L)) {
            return;
        }

        visitCounts.compute(ownerUuid, (id, warps) -> {
            Map<String, Integer> table = warps == null ? new ConcurrentHashMap<>() : warps;
            table.merge(warpKey, 1, Integer::sum);
            return table;
        });
        dirty.set(true);
    }
}

package org.Cry_Legende.sHSSBWarpsGUI.managers;

import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.utils.AtomicFiles;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ChatUtils;
import org.Cry_Legende.sHSSBWarpsGUI.utils.PlayerNames;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.stream.Collectors;

public class FeaturedWarpsManager {

    /** Mode réseau : les mises en avant sont écrites dans la base commune au lieu du fichier. */
    public interface Sink {

        void saved(UUID ownerUUID, String warpName, long expiryTimestamp);

        void removed(UUID ownerUUID, String warpName);

        /** Le warp a été renommé : sa mise en avant suit son nouveau nom. */
        void renamed(UUID ownerUUID, String oldName, String newName);

        /** L'île a changé de chef : ses mises en avant passent au nouveau chef, avec leur échéance. */
        void ownerChanged(UUID oldOwner, UUID newOwner);

        /** Une mise en avant est échue : un seul serveur la retire de la base et prévient le propriétaire. */
        void expired(FeaturedWarpEntry entry);

        /** Relit les mises en avant en base. */
        void reload();
    }

    private final SHSSBWarpsGUI plugin;
    private final File featuredWarpsFile;
    private final Set<FeaturedWarpEntry> featuredWarps = ConcurrentHashMap.newKeySet();
    private BukkitTask expiryCheckTask;
    private volatile Sink sink;
    // écriture du fichier : une copie à la fois, la plus récente gagne toujours
    private final Object fileLock = new Object();
    private long version;
    private long written;

    public static class FeaturedWarpEntry {
        public final UUID ownerUUID;
        public final String warpName;
        public volatile long expiryTimestamp;

        public FeaturedWarpEntry(UUID ownerUUID, String warpName, long expiryTimestamp) {
            this.ownerUUID = ownerUUID;
            this.warpName = warpName;
            this.expiryTimestamp = expiryTimestamp;
        }

        public boolean isExpired() {
            // Si expiryTimestamp est Long.MAX_VALUE / 2 (permanent), ne jamais expirer
            if (this.expiryTimestamp == Long.MAX_VALUE / 2) return false;
            return System.currentTimeMillis() > expiryTimestamp;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            FeaturedWarpEntry that = (FeaturedWarpEntry) o;
            return ownerUUID.equals(that.ownerUUID) && warpName.equalsIgnoreCase(that.warpName);
        }

        @Override
        public int hashCode() {
            return Objects.hash(ownerUUID, warpName.toLowerCase(Locale.ROOT));
        }

        public String toSaveString() {
            return ownerUUID.toString() + ":" + warpName + ":" + expiryTimestamp;
        }

        public static FeaturedWarpEntry fromSaveString(String s) {
            // uuid:nom:expiration — le nom d'un warp peut lui-même contenir des « : », l'expiration est après le dernier
            int firstColon = s.indexOf(':');
            int lastColon = s.lastIndexOf(':');
            if (firstColon > 0 && lastColon > firstColon) {
                try {
                    return new FeaturedWarpEntry(UUID.fromString(s.substring(0, firstColon)),
                        s.substring(firstColon + 1, lastColon), Long.parseLong(s.substring(lastColon + 1)));
                } catch (IllegalArgumentException e) {
                    SHSSBWarpsGUI.getInstance().getLogger().warning("Erreur de format pour l'entrée de warp mis en avant: " + s + " - " + e.getMessage());
                }
            }
            return null;
        }
    }

    public FeaturedWarpsManager(SHSSBWarpsGUI plugin, File file) {
        this.plugin = plugin;
        this.featuredWarpsFile = file;
        loadFeaturedWarps();
        startExpiryCheckTask();
    }

    /** Passe en mode réseau : le fichier n'est plus lu ni écrit, les mises en avant viennent de la base. */
    public void setSink(Sink sink) {
        this.sink = sink;
    }

    /**
     * Remplace les mises en avant par celles de la base, échues comprises (la tâche d'expiration les retire une fois
     * pour tout le réseau). Peut être appelée hors du fil principal.
     */
    public void replaceAll(Collection<FeaturedWarpEntry> fresh) {
        Set<FeaturedWarpEntry> wanted = new HashSet<>(fresh);
        featuredWarps.removeIf(entry -> !wanted.contains(entry));
        for (FeaturedWarpEntry entry : wanted) {
            FeaturedWarpEntry known = findEntry(entry.ownerUUID, entry.warpName);
            if (known == null) {
                featuredWarps.add(entry);
            } else {
                known.expiryTimestamp = entry.expiryTimestamp;
            }
        }
    }

    public void loadFeaturedWarps() {
        Sink network = sink;
        if (network != null) {
            network.reload();
            return;
        }
        featuredWarps.clear();
        if (!featuredWarpsFile.isFile()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(featuredWarpsFile);
        yaml.getStringList("featured-list").stream()
            .map(FeaturedWarpEntry::fromSaveString)
            .filter(Objects::nonNull)
            .filter(entry -> !entry.isExpired())
            .forEach(featuredWarps::add);
    }

    /** Écrit le fichier tout de suite (arrêt du plugin). Rien en mode réseau. */
    public void saveFeaturedWarps() {
        if (sink != null) {
            return;
        }
        write(snapshot());
    }

    /** Écrit le fichier hors du fil principal : une mise en avant est payée, elle ne doit jamais se perdre. */
    private void saveAsync() {
        if (sink != null) {
            return;
        }
        Snapshot snapshot = snapshot();
        try {
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> write(snapshot));
        } catch (RuntimeException disabled) {
            // plugin en cours d'arrêt : l'écriture finale de onDisable s'en charge
        }
    }

    private record Snapshot(long version, List<String> lines) {
    }

    // échues comprises : le chargement et la tâche d'expiration les retirent
    private synchronized Snapshot snapshot() {
        List<String> lines = new ArrayList<>(featuredWarps.size());
        for (FeaturedWarpEntry entry : featuredWarps) {
            lines.add(entry.toSaveString());
        }
        return new Snapshot(++version, lines);
    }

    /** Fichier temporaire puis remplacement : un arrêt brutal ne laisse jamais un fichier à moitié écrit. */
    private void write(Snapshot snapshot) {
        synchronized (fileLock) {
            if (snapshot.version() <= written) {
                return;
            }
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set("featured-list", snapshot.lines());
            try {
                AtomicFiles.write(featuredWarpsFile, yaml.saveToString());
                written = snapshot.version();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Impossible de sauvegarder les warps mis en avant: " + e.getMessage());
            }
        }
    }

    public boolean isFeatured(UUID ownerUUID, String warpName) {
        FeaturedWarpEntry entry = findEntry(ownerUUID, warpName);
        return entry != null && !entry.isExpired();
    }

    public FeaturedWarpEntry getFeaturedEntry(UUID ownerUUID, String warpName) {
        return findEntry(ownerUUID, warpName);
    }

    private FeaturedWarpEntry findEntry(UUID ownerUUID, String warpName) {
        for (FeaturedWarpEntry entry : featuredWarps) {
            if (entry.ownerUUID.equals(ownerUUID) && entry.warpName.equalsIgnoreCase(warpName)) {
                return entry;
            }
        }
        return null;
    }

    public void addFeaturedWarp(UUID ownerUUID, String warpName) {
        long durationMillis = plugin.getConfigManager().featuredDurationMillis;
        long expiryTimestamp;
        if (durationMillis >= Long.MAX_VALUE / 2 || durationMillis <= 0) {
            // durée « permanent »
            expiryTimestamp = Long.MAX_VALUE / 2;
        } else {
            expiryTimestamp = System.currentTimeMillis() + durationMillis;
        }

        FeaturedWarpEntry existingEntry = findEntry(ownerUUID, warpName);
        if (existingEntry != null) {
            existingEntry.expiryTimestamp = expiryTimestamp;
            plugin.getLogger().info("Mise en avant prolongée : warp " + warpName + " de " + ownerUUID + ".");
        } else {
            featuredWarps.add(new FeaturedWarpEntry(ownerUUID, warpName, expiryTimestamp));
            plugin.getLogger().info("Warp mis en avant : " + warpName + " de " + ownerUUID + ".");
        }
        Sink network = sink;
        if (network == null) {
            saveAsync();
        } else {
            network.saved(ownerUUID, existingEntry != null ? existingEntry.warpName : warpName, expiryTimestamp);
        }
    }

    public void removeFeaturedWarp(UUID ownerUUID, String warpName) {
        boolean removed = featuredWarps.removeIf(entry -> entry.ownerUUID.equals(ownerUUID) && entry.warpName.equalsIgnoreCase(warpName));
        if (removed) {
            plugin.getLogger().info("Mise en avant retirée : warp " + warpName + " de " + ownerUUID + ".");
            Sink network = sink;
            if (network == null) {
                saveAsync();
            } else {
                network.removed(ownerUUID, warpName);
            }
        }
    }

    /**
     * Le warp a été renommé : sa mise en avant (payée) passe au nouveau nom, avec la même échéance. Une mise en avant
     * restée au nouveau nom (ancien warp supprimé du même nom) est remplacée.
     */
    public void rename(UUID ownerUUID, String oldName, String newName) {
        FeaturedWarpEntry entry = findEntry(ownerUUID, oldName);
        if (entry != null) {
            featuredWarps.removeIf(e -> e.ownerUUID.equals(ownerUUID)
                && (e.warpName.equalsIgnoreCase(oldName) || e.warpName.equalsIgnoreCase(newName)));
            featuredWarps.add(new FeaturedWarpEntry(ownerUUID, newName, entry.expiryTimestamp));
        }
        Sink network = sink;
        if (network != null) {
            network.renamed(ownerUUID, oldName, newName);
        } else if (entry != null) {
            saveAsync();
        }
    }

    /**
     * L'île a changé de chef : ses mises en avant (payées) passent au nouveau chef, avec leur échéance. Pour un même nom
     * de warp, l'échéance la plus tardive est gardée.
     */
    public void moveOwner(UUID oldOwner, UUID newOwner) {
        if (oldOwner.equals(newOwner)) {
            return;
        }
        boolean hadOld = featuredWarps.stream().anyMatch(e -> e.ownerUUID.equals(oldOwner));
        if (hadOld) {
            Set<FeaturedWarpEntry> after = movedEntries(new ArrayList<>(featuredWarps), oldOwner, newOwner);
            featuredWarps.removeIf(e -> e.ownerUUID.equals(oldOwner) || e.ownerUUID.equals(newOwner));
            for (FeaturedWarpEntry entry : after) {
                if (entry.ownerUUID.equals(newOwner)) {
                    featuredWarps.add(entry);
                }
            }
        }
        Sink network = sink;
        if (network != null) {
            network.ownerChanged(oldOwner, newOwner);
        } else if (hadOld) {
            saveAsync();
        }
    }

    /** Mises en avant après le changement de chef : celles de l'ancien chef au nom du nouveau, échéance la plus tardive. */
    static Set<FeaturedWarpEntry> movedEntries(Collection<FeaturedWarpEntry> entries, UUID oldOwner, UUID newOwner) {
        Map<String, FeaturedWarpEntry> byWarp = new LinkedHashMap<>();
        Set<FeaturedWarpEntry> result = new HashSet<>();
        for (FeaturedWarpEntry entry : entries) {
            if (entry.ownerUUID.equals(oldOwner) || entry.ownerUUID.equals(newOwner)) {
                String key = entry.warpName.toLowerCase(Locale.ROOT);
                FeaturedWarpEntry known = byWarp.get(key);
                // le nom affiché de l'île cédée l'emporte, l'échéance la plus tardive aussi
                String name = entry.ownerUUID.equals(oldOwner) || known == null ? entry.warpName : known.warpName;
                long expiry = known == null ? entry.expiryTimestamp : Math.max(known.expiryTimestamp, entry.expiryTimestamp);
                byWarp.put(key, new FeaturedWarpEntry(newOwner, name, expiry));
            } else {
                result.add(entry);
            }
        }
        result.addAll(byWarp.values());
        return result;
    }

    /** Mises en avant non échues. */
    public Set<FeaturedWarpEntry> getFeaturedWarps() {
        return featuredWarps.stream().filter(e -> !e.isExpired()).collect(Collectors.toSet());
    }

    private void startExpiryCheckTask() {
        if (expiryCheckTask != null && !expiryCheckTask.isCancelled()) {
            expiryCheckTask.cancel();
        }
        // Sur le thread principal : la tâche prévient le propriétaire (API Bukkit, PlaceholderAPI) et ne parcourt qu'une petite liste
        expiryCheckTask = new ExpiryCheckTask().runTaskTimer(plugin, 20L * 60, 20L * 60); // Toutes les minutes
    }

    public void stopExpiryCheckTask() {
        if (expiryCheckTask != null && !expiryCheckTask.isCancelled()) {
            expiryCheckTask.cancel();
            expiryCheckTask = null;
        }
    }

    /**
     * Prévient le propriétaire d'une mise en avant échue, s'il est connecté à ce serveur, et l'écrit dans la console
     * si {@code log} est vrai.
     */
    public void notifyExpired(UUID ownerUUID, String warpName, boolean log) {
        OfflinePlayer owner = Bukkit.getOfflinePlayer(ownerUUID);
        String ownerName = PlayerNames.of(owner, ownerUUID.toString().substring(0, 6));

        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("%warp_name%", warpName);
        placeholders.put("%owner_name%", ownerName);

        // PlaceholderAPI sur le modèle, puis les placeholders du plugin (un nom de warp ne passe jamais par PlaceholderAPI)
        String message = ChatUtils.setPlaceholders(owner, plugin.getConfigManager().msgFeatureExpired);
        for (Map.Entry<String, String> pEntry : placeholders.entrySet()) {
            message = message.replace(pEntry.getKey(), pEntry.getValue());
        }

        if (log) {
            plugin.getLogger().info(ChatUtils.strip(ChatUtils.color(message)));
        }
        if (owner.isOnline() && owner.getPlayer() != null) {
            ChatUtils.sendMessage(owner.getPlayer(), message);
        }
    }

    private class ExpiryCheckTask extends BukkitRunnable {
        @Override
        public void run() {
            boolean changed = false;
            for (FeaturedWarpEntry entry : List.copyOf(featuredWarps)) {
                // une mise en avant renouvelée entre-temps (même entrée, échéance prolongée) n'est pas retirée
                if (entry.isExpired() && featuredWarps.removeIf(e -> e == entry && e.isExpired())) {
                    changed = true;
                    Sink network = sink;
                    if (network == null) {
                        notifyExpired(entry.ownerUUID, entry.warpName, true);
                    } else {
                        network.expired(entry);
                    }
                }
            }
            if (changed) {
                saveAsync();
            }
        }
    }
}

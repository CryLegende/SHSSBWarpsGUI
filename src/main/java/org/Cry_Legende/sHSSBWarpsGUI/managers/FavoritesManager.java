package org.Cry_Legende.sHSSBWarpsGUI.managers;

import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.logging.Level;

/**
 * Favoris des joueurs : pour chaque joueur, les chefs d'île dont il suit les warps.
 * <p>
 * Seuls les favoris montrés par le menu comptent dans la limite ({@code favorites.max-count}) : un favori dont le chef
 * n'a plus de warp public n'apparaît plus et ne prend plus de place, en attendant d'être retiré des données
 * ({@link WarpCleanup}). Quand une île change de chef, ses favoris passent au nouveau chef.
 * <p>
 * Les écouteurs de DivineMC tournent sur plusieurs fils : toute la mémoire est lue et écrite sous le verrou de l'objet.
 * Le fichier est écrit hors du fil principal, une copie à la fois, la plus récente gagnant toujours.
 */
public class FavoritesManager {

    /** Mode réseau : les favoris sont écrits un par un dans la base commune au lieu du fichier. */
    public interface Sink {

        void added(UUID viewer, UUID target);

        void removed(UUID viewer, UUID target);

        /** Plus aucun joueur ne garde ce chef d'île en favori (base, et mémoire des autres serveurs). */
        void purged(UUID target);

        /** L'île a changé de chef : l'ancien chef devient le nouveau dans les favoris de tous (base, autres serveurs). */
        void replaced(UUID oldTarget, UUID newTarget);
    }

    /** Résultat d'un shift-clic sur une tête du menu. */
    public enum Toggle {ADDED, REMOVED, FULL}

    private final SHSSBWarpsGUI plugin;
    private final File file;
    private final Map<UUID, List<UUID>> favorites = new HashMap<>();
    private final Object fileLock = new Object();
    private long version;
    private long written;
    private volatile Sink sink;

    public FavoritesManager(SHSSBWarpsGUI plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "favorites.yml");
        loadFavorites();
    }

    public synchronized void loadFavorites() {
        favorites.clear();
        if (!file.isFile()) {
            return;
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        for (String key : config.getKeys(false)) {
            UUID viewer;
            try {
                viewer = UUID.fromString(key);
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("favorites.yml : joueur illisible ignoré (" + key + ").");
                continue;
            }
            List<UUID> targets = new ArrayList<>();
            for (String raw : config.getStringList(key)) {
                try {
                    UUID target = UUID.fromString(raw);
                    if (!targets.contains(target)) {
                        targets.add(target);
                    }
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("favorites.yml : favori illisible ignoré pour " + key + " (" + raw + ").");
                }
            }
            if (!targets.isEmpty()) {
                favorites.put(viewer, targets);
            }
        }
    }

    /**
     * Passe en mode réseau : le fichier n'est plus écrit et la mémoire se vide, les favoris d'un joueur sont relus en
     * base à son arrivée (voir {@link #replace}).
     */
    public synchronized void setSink(Sink sink) {
        this.sink = sink;
        favorites.clear();
    }

    /** Favoris d'un joueur tels que la base les donne. */
    public synchronized void replace(UUID viewer, Collection<UUID> targets) {
        List<UUID> list = new ArrayList<>();
        for (UUID target : targets) {
            if (!list.contains(target)) {
                list.add(target);
            }
        }
        if (list.isEmpty()) {
            favorites.remove(viewer);
        } else {
            favorites.put(viewer, list);
        }
    }

    /** Oublie les favoris d'un joueur parti (mode réseau). */
    public synchronized void forget(UUID viewer) {
        favorites.remove(viewer);
    }

    /** Copie des favoris du joueur, dans l'ordre où il les a ajoutés. */
    public synchronized List<UUID> getFavorites(UUID viewer) {
        List<UUID> list = favorites.get(viewer);
        return list == null ? new ArrayList<>() : new ArrayList<>(list);
    }

    public synchronized boolean isFavorite(UUID viewer, UUID target) {
        List<UUID> list = favorites.get(viewer);
        return list != null && list.contains(target);
    }

    /** Tous les chefs d'île gardés en favori par au moins un joueur en mémoire (tous les joueurs hors mode réseau). */
    public synchronized Set<UUID> targets() {
        Set<UUID> all = new HashSet<>();
        for (List<UUID> list : favorites.values()) {
            all.addAll(list);
        }
        return all;
    }

    /**
     * Ajoute ou retire un favori. Pour ajouter, seuls les favoris pour lesquels {@code counted} est vrai (ceux que le
     * menu montre) comptent dans la limite.
     */
    public Toggle toggle(UUID viewer, UUID target, Predicate<UUID> counted) {
        Toggle result;
        synchronized (this) {
            List<UUID> list = favorites.get(viewer);
            if (list != null && list.remove(target)) {
                if (list.isEmpty()) {
                    favorites.remove(viewer);
                }
                result = Toggle.REMOVED;
            } else {
                if (countShown(list, counted) >= plugin.getConfigManager().favoritesMaxCount) {
                    return Toggle.FULL;
                }
                favorites.computeIfAbsent(viewer, k -> new ArrayList<>()).add(target);
                result = Toggle.ADDED;
            }
        }
        Sink network = sink;
        if (network == null) {
            saveAsync();
        } else if (result == Toggle.ADDED) {
            network.added(viewer, target);
        } else {
            network.removed(viewer, target);
        }
        return result;
    }

    /** Nombre de favoris de la liste qui comptent dans la limite. */
    static int countShown(List<UUID> favorites, Predicate<UUID> counted) {
        int shown = 0;
        if (favorites != null) {
            for (UUID favorite : favorites) {
                if (counted.test(favorite)) {
                    shown++;
                }
            }
        }
        return shown;
    }

    /**
     * Retire ce chef d'île des favoris de tous les joueurs : fichier, ou base et mémoire de tous les serveurs en mode
     * réseau (les joueurs hors ligne n'y sont pas en mémoire).
     */
    public void purgeTarget(UUID target) {
        boolean changed = dropTarget(target);
        Sink network = sink;
        if (network != null) {
            network.purged(target);
        } else if (changed) {
            saveAsync();
        }
    }

    /**
     * L'île a changé de chef : dans les favoris de tous les joueurs, l'ancien chef devient le nouveau, à la même place.
     * Un joueur qui avait déjà le nouveau chef en favori le garde une seule fois, et le nouveau chef ne se retrouve
     * jamais dans ses propres favoris : le nombre de favoris d'un joueur ne grandit donc jamais.
     */
    public void replaceTarget(UUID oldTarget, UUID newTarget) {
        boolean changed = swapTarget(oldTarget, newTarget);
        Sink network = sink;
        if (network != null) {
            network.replaced(oldTarget, newTarget);
        } else if (changed) {
            saveAsync();
        }
    }

    /** {@link #replaceTarget} dans la mémoire seulement (annonce d'un autre serveur, qui a déjà écrit en base). */
    public synchronized boolean swapTarget(UUID oldTarget, UUID newTarget) {
        boolean changed = false;
        Iterator<Map.Entry<UUID, List<UUID>>> it = favorites.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, List<UUID>> entry = it.next();
            if (swapIn(entry.getKey(), entry.getValue(), oldTarget, newTarget)) {
                changed = true;
                if (entry.getValue().isEmpty()) {
                    it.remove();
                }
            }
        }
        return changed;
    }

    /** Remplace l'ancien chef par le nouveau dans la liste d'un joueur ; vrai si la liste a changé. */
    static boolean swapIn(UUID viewer, List<UUID> favorites, UUID oldTarget, UUID newTarget) {
        int index = favorites.indexOf(oldTarget);
        if (index < 0) {
            return false;
        }
        if (viewer.equals(newTarget) || favorites.contains(newTarget)) {
            favorites.remove(index);
        } else {
            favorites.set(index, newTarget);
        }
        return true;
    }

    /** Retire ce chef d'île de la mémoire seulement (annonce d'un autre serveur, qui a déjà écrit en base). */
    public synchronized boolean dropTarget(UUID target) {
        boolean changed = false;
        Iterator<Map.Entry<UUID, List<UUID>>> it = favorites.entrySet().iterator();
        while (it.hasNext()) {
            List<UUID> list = it.next().getValue();
            if (list.remove(target)) {
                changed = true;
                if (list.isEmpty()) {
                    it.remove();
                }
            }
        }
        return changed;
    }

    /** Écrit le fichier tout de suite (arrêt du plugin). Rien hors mode fichier. */
    public void saveFavorites() {
        if (sink != null) {
            return;
        }
        Snapshot snapshot = snapshot();
        write(snapshot);
    }

    private void saveAsync() {
        Snapshot snapshot = snapshot();
        try {
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> write(snapshot));
        } catch (RuntimeException disabled) {
            // plugin en cours d'arrêt : l'écriture finale de onDisable s'en charge
        }
    }

    private record Snapshot(long version, Map<UUID, List<UUID>> data) {
    }

    private synchronized Snapshot snapshot() {
        Map<UUID, List<UUID>> copy = new LinkedHashMap<>();
        favorites.forEach((viewer, list) -> copy.put(viewer, List.copyOf(list)));
        return new Snapshot(++version, copy);
    }

    /** Fichier temporaire puis remplacement : un arrêt brutal ne laisse jamais un fichier à moitié écrit. */
    private void write(Snapshot snapshot) {
        synchronized (fileLock) {
            if (snapshot.version() <= written) {
                return;
            }
            YamlConfiguration yaml = new YamlConfiguration();
            snapshot.data().forEach((viewer, list) -> {
                List<String> raw = new ArrayList<>(list.size());
                list.forEach(target -> raw.add(target.toString()));
                yaml.set(viewer.toString(), raw);
            });
            try {
                File parent = file.getParentFile();
                if (parent != null) {
                    parent.mkdirs();
                }
                File tmp = new File(parent, file.getName() + ".tmp");
                Files.writeString(tmp.toPath(), yaml.saveToString(), StandardCharsets.UTF_8);
                try {
                    Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                written = snapshot.version();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Impossible d'écrire favorites.yml : " + e.getMessage());
            }
        }
    }
}

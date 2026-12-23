package org.Cry_Legende.sHSSBWarpsGUI.managers;

import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.config.WarpCategory;
import org.Cry_Legende.sHSSBWarpsGUI.utils.AtomicFiles;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ChatUtils;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpIcons;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpSearch;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Catégorie de chaque warp (warp-categories de config.yml) : celle que son chef a choisie, sinon celle dont un mot est dans son
 * nom ou sa description, sinon la catégorie par défaut.
 * <p>
 * Les catégories de SuperiorSkyblock2 ne conviennent pas : chaque île y invente les siennes, un warp n'en change qu'en étant
 * supprimé puis recréé, et un nouveau warp tombe dans la première trouvée. Le choix est donc gardé ici, par chef d'île et par
 * nom de warp comme les visites et les mises en avant, et suit le warp de la même façon ({@link WarpCleanup}).
 * <p>
 * Lu hors du fil principal (construction de la liste) : table concurrente, écriture du fichier hors du fil principal.
 */
public final class WarpCategories {

    private final SHSSBWarpsGUI plugin;
    private final File file;
    private final Map<UUID, Map<String, String>> chosen = new ConcurrentHashMap<>();
    private final Object fileLock = new Object();
    private long version;
    private long written;

    public WarpCategories(SHSSBWarpsGUI plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "warp_categories.yml");
        load();
    }

    private void load() {
        if (!file.isFile()) {
            return;
        }
        // un nom de warp peut contenir un point : même lecture que les visites
        ConfigurationSection owners = WarpVisitManager.readVisitsFile(file).getConfigurationSection("categories");
        if (owners == null) {
            return;
        }
        for (String rawOwner : owners.getKeys(false)) {
            ConfigurationSection warps = owners.getConfigurationSection(rawOwner);
            if (warps == null) {
                continue;
            }
            try {
                Map<String, String> table = new ConcurrentHashMap<>();
                for (String warp : warps.getKeys(false)) {
                    table.put(WarpVisitManager.key(warp), String.valueOf(warps.get(warp)));
                }
                chosen.put(UUID.fromString(rawOwner), table);
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("warp_categories.yml : chef d'île illisible ignoré (" + rawOwner + ").");
            }
        }
    }

    // ------------------------------------------------------------------ lecture

    /** Catégorie de ce warp ; null seulement si config.yml n'en a aucune. */
    public WarpCategory of(UUID owner, IslandWarp warp) {
        List<WarpCategory> categories = plugin.getConfigManager().warpCategories;
        WarpCategory category = byId(categories, chosenId(owner, warp.getName()));
        if (category == null) {
            category = guess(categories, ChatUtils.plain(warp.getName()));
        }
        if (category == null) {
            category = guess(categories, WarpIcons.description(warp));
        }
        return category != null ? category : plugin.getConfigManager().defaultWarpCategory;
    }

    private String chosenId(UUID owner, String warpName) {
        Map<String, String> island = chosen.get(owner);
        return island == null ? null : island.get(WarpVisitManager.key(warpName));
    }

    /** Catégorie de cette clé (majuscules indifférentes) ou de ce nom affiché, ou null. */
    public WarpCategory find(String typed) {
        List<WarpCategory> categories = plugin.getConfigManager().warpCategories;
        WarpCategory category = byId(categories, typed);
        if (category != null) {
            return category;
        }
        String wanted = WarpSearch.joined(typed);
        for (WarpCategory candidate : categories) {
            if (!wanted.isEmpty() && (WarpSearch.joined(candidate.id()).equals(wanted)
                || WarpSearch.joined(ChatUtils.plain(candidate.name())).equals(wanted))) {
                return candidate;
            }
        }
        return null;
    }

    private static WarpCategory byId(List<WarpCategory> categories, String id) {
        if (id != null) {
            for (WarpCategory category : categories) {
                if (category.id().equalsIgnoreCase(id)) {
                    return category;
                }
            }
        }
        return null;
    }

    /** Première catégorie dont un mot est dans ce texte, ou null. */
    static WarpCategory guess(List<WarpCategory> categories, String text) {
        String folded = WarpSearch.fold(text);
        if (!folded.isEmpty()) {
            for (WarpCategory category : categories) {
                if (category.matches(folded)) {
                    return category;
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ changements (fil principal)

    /** Le chef range son warp. */
    public void set(UUID owner, String warpName, WarpCategory category) {
        chosen.computeIfAbsent(owner, id -> new ConcurrentHashMap<>()).put(WarpVisitManager.key(warpName), category.id());
        saveAsync();
    }

    /** Le warp n'existe plus. */
    public void remove(UUID owner, String warpName) {
        Map<String, String> island = chosen.get(owner);
        if (island != null && island.remove(WarpVisitManager.key(warpName)) != null) {
            saveAsync();
        }
    }

    /** Le warp a été renommé : il garde sa catégorie. */
    public void rename(UUID owner, String oldName, String newName) {
        Map<String, String> island = chosen.get(owner);
        String oldKey = WarpVisitManager.key(oldName);
        String newKey = WarpVisitManager.key(newName);
        if (island == null || oldKey.equals(newKey)) {
            return;
        }
        String id = island.remove(oldKey);
        String replaced = id != null ? island.put(newKey, id) : island.remove(newKey);
        if (id != null || replaced != null) {
            saveAsync();
        }
    }

    /** L'île a changé de chef : ses catégories passent au nouveau. */
    public void moveOwner(UUID oldOwner, UUID newOwner) {
        Map<String, String> moved = oldOwner.equals(newOwner) ? null : chosen.remove(oldOwner);
        if (moved != null) {
            chosen.computeIfAbsent(newOwner, id -> new ConcurrentHashMap<>()).putAll(moved);
            saveAsync();
        }
    }

    /** Copie des choix enregistrés, pour retirer ceux des warps qui n'existent plus. */
    public List<WarpVisitManager.Entry> entries() {
        List<WarpVisitManager.Entry> entries = new ArrayList<>();
        chosen.forEach((owner, warps) -> warps.keySet().forEach(warp -> entries.add(new WarpVisitManager.Entry(owner, warp))));
        return entries;
    }

    // ------------------------------------------------------------------ fichier

    /** Écrit le fichier tout de suite (arrêt du plugin). */
    public void save() {
        synchronized (this) {
            if (version == 0) {
                return; // rien n'a changé depuis le démarrage
            }
        }
        write(snapshot());
    }

    private void saveAsync() {
        Snapshot snapshot = snapshot();
        try {
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> write(snapshot));
        } catch (RuntimeException disabled) {
            // plugin en cours d'arrêt : l'écriture finale de onDisable s'en charge
        }
    }

    private record Snapshot(long version, YamlConfiguration yaml) {
    }

    private synchronized Snapshot snapshot() {
        YamlConfiguration yaml = WarpVisitManager.visitsYaml();
        ConfigurationSection owners = yaml.createSection("categories");
        chosen.forEach((owner, warps) -> {
            if (!warps.isEmpty()) {
                ConfigurationSection section = owners.createSection(owner.toString());
                warps.forEach(section::set);
            }
        });
        return new Snapshot(++version, yaml);
    }

    /** Fichier temporaire puis remplacement ; une copie ancienne n'écrase jamais une plus récente. */
    private void write(Snapshot snapshot) {
        synchronized (fileLock) {
            if (snapshot.version() <= written) {
                return;
            }
            try {
                AtomicFiles.write(file, snapshot.yaml().saveToString());
                written = snapshot.version();
            } catch (IOException e) {
                plugin.getLogger().severe("Impossible d'écrire warp_categories.yml : " + e.getMessage());
            }
        }
    }
}

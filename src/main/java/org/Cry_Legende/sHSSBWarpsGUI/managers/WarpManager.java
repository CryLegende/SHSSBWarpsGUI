package org.Cry_Legende.sHSSBWarpsGUI.managers;

import com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI;
import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.config.WarpCategory;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

public class WarpManager {

    private final SHSSBWarpsGUI plugin;

    public WarpManager(SHSSBWarpsGUI plugin) {
        this.plugin = plugin;
    }

    public static class PlayerWarpData {
        private final OfflinePlayer owner;
        private final String ownerName;
        private final List<IslandWarp> warps;
        private final List<WarpCategory> categories;
        private final boolean isOnline;
        private final boolean hasFeaturedWarp;

        /** @param categories catégorie de chaque warp, à la même place que lui dans {@code warps} */
        public PlayerWarpData(OfflinePlayer owner, String ownerName, List<IslandWarp> warps, List<WarpCategory> categories, boolean isOnline, boolean hasFeaturedWarp) {
            this.owner = owner;
            this.ownerName = ownerName;
            this.warps = warps;
            this.categories = categories;
            this.isOnline = isOnline;
            this.hasFeaturedWarp = hasFeaturedWarp;
        }

        public OfflinePlayer getOwner() {
            return owner;
        }

        /**
         * Nom du propriétaire lu dans SuperiorSkyblock2 (en mémoire). OfflinePlayer#getName relit le fichier du
         * joueur sur le disque pour un joueur hors ligne : à ne jamais appeler dans un tri.
         */
        public String getOwnerName() {
            return ownerName;
        }

        public List<IslandWarp> getWarps() {
            return warps;
        }

        /** Île de ces warps. */
        public Island getIsland() {
            return warps.get(0).getIsland();
        }

        /** Les mêmes données avec seulement les warps de cette catégorie, ou null s'il n'y en a aucun. */
        public PlayerWarpData only(WarpCategory category, FeaturedWarpsManager featured) {
            List<IslandWarp> kept = new ArrayList<>();
            for (int i = 0; i < warps.size(); i++) {
                if (category.equals(categories.get(i))) {
                    kept.add(warps.get(i));
                }
            }
            if (kept.isEmpty()) {
                return null;
            }
            boolean featuredHere = kept.stream().anyMatch(warp -> featured.isFeatured(owner.getUniqueId(), warp.getName()));
            return new PlayerWarpData(owner, ownerName, kept, Collections.nCopies(kept.size(), category), isOnline, featuredHere);
        }

        /** Nombre de warps rangés dans cette catégorie. */
        public int count(WarpCategory category) {
            return Collections.frequency(categories, category);
        }

        public boolean isOnline() {
            return isOnline;
        }

        public boolean hasFeaturedWarp() {
            return hasFeaturedWarp;
        }
    }

    /**
     * Warps publics par chef d'île (le tri est fait par l'appelant, qui connaît le joueur). Le parcours de toutes les îles
     * (SuperiorSkyblock2) se fait hors du fil principal ; le reste (joueurs hors ligne, état en ligne, mises en avant)
     * utilise l'API Bukkit et se fait sur le fil principal : le futur retourné se termine donc sur le fil principal.
     */
    public CompletableFuture<List<PlayerWarpData>> getAllWarpsSorted() {
        CompletableFuture<List<OwnerWarps>> collected = new CompletableFuture<>();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                collected.complete(collectPublicWarps());
            } catch (Throwable t) {
                collected.completeExceptionally(t);
            }
        });
        return collected.thenApplyAsync(this::buildSortedData, runnable -> {
            if (Bukkit.isPrimaryThread()) {
                runnable.run();
            } else if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, runnable);
            }
        });
    }

    // Propriétaire d'île et ses warps publics, nom compris : le nom vient de SuperiorSkyblock2, sans accès disque
    private record OwnerWarps(UUID ownerId, String ownerName, List<IslandWarp> warps, List<WarpCategory> categories) {
    }

    /** Catégorie de chacun de ces warps, dans le même ordre. */
    public List<WarpCategory> categoriesOf(UUID owner, List<IslandWarp> warps) {
        List<WarpCategory> categories = new ArrayList<>(warps.size());
        for (IslandWarp warp : warps) {
            categories.add(plugin.getWarpCategories().of(owner, warp));
        }
        return categories;
    }

    private List<OwnerWarps> collectPublicWarps() {
        List<Island> islands = SuperiorSkyblockAPI.getGrid().getIslands();
        List<OwnerWarps> result = new ArrayList<>();

        for (Island island : islands) {
            if (island.getOwner() == null || island.getOwner().getUniqueId() == null) {
                plugin.getLogger().fine("getAllWarpsSorted: Île sans propriétaire ou UUID de propriétaire null, ignorée: " + (island.getUniqueId() != null ? island.getUniqueId() : "UUID île inconnu"));
                continue;
            }

            Map<String, IslandWarp> islandWarpsMap = island.getIslandWarps();
            if (islandWarpsMap.isEmpty()) {
                continue;
            }

            List<IslandWarp> accessibleWarps = islandWarpsMap.values().stream()
                .filter(warp -> !warp.hasPrivateFlag())
                .collect(Collectors.toList());

            if (!accessibleWarps.isEmpty()) {
                UUID ownerId = island.getOwner().getUniqueId();
                result.add(new OwnerWarps(ownerId, island.getOwner().getName(), accessibleWarps, categoriesOf(ownerId, accessibleWarps)));
            }
        }
        return result;
    }

    private List<PlayerWarpData> buildSortedData(List<OwnerWarps> collected) {
        List<PlayerWarpData> playerDataList = new ArrayList<>();
        FeaturedWarpsManager fwm = plugin.getFeaturedWarpsManager();

        for (OwnerWarps entry : collected) {
            OfflinePlayer owner = Bukkit.getOfflinePlayer(entry.ownerId());
            List<IslandWarp> accessibleWarps = entry.warps();
            boolean isAnyWarpFeatured = accessibleWarps.stream()
                .anyMatch(w -> fwm.isFeatured(entry.ownerId(), w.getName()));
            boolean online = owner.isOnline();
            playerDataList.add(new PlayerWarpData(owner, entry.ownerName(), accessibleWarps, entry.categories(), online, isAnyWarpFeatured));
        }
        return playerDataList;
    }
}

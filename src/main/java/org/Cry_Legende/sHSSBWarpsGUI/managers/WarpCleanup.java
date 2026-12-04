package org.Cry_Legende.sHSSBWarpsGUI.managers;

import com.bgsoftware.superiorskyblock.api.events.IslandCloseWarpEvent;
import com.bgsoftware.superiorskyblock.api.events.IslandDeleteWarpEvent;
import com.bgsoftware.superiorskyblock.api.events.IslandDisbandEvent;
import com.bgsoftware.superiorskyblock.api.events.IslandRenameWarpEvent;
import com.bgsoftware.superiorskyblock.api.events.IslandTransferEvent;
import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.network.NetworkWarps;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpRules;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.scheduler.BukkitTask;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * Données qui suivent les warps. Un favori vise un chef d'île qui a au moins un warp public (c'est ce que la liste des
 * warps montre) ; un compteur de visites vise un warp qui existe. Quand ce n'est plus vrai, la donnée est retirée :
 * <ul>
 *   <li>tout de suite après une action faite sur ce serveur : warp supprimé ou rendu privé, île dissoute, par le menu du
 *       plugin comme par SuperiorSkyblock2. Un warp renommé garde ses visites et sa mise en avant ; une île cédée garde
 *       ses favoris, ses visites et sa mise en avant, qui passent au nouveau chef ;</li>
 *   <li>sinon à l'ouverture du menu et par un passage toutes les dix minutes, à deux conditions : la donnée est vue
 *       morte deux fois à au moins deux minutes d'écart, et ce serveur connaît toutes les îles (seul, ou en réseau avec
 *       SHSkyBridge). Une île pas encore chargée, ou tout juste créée sur un autre serveur, n'efface donc rien.</li>
 * </ul>
 */
public final class WarpCleanup implements Listener {

    /** Une donnée n'est retirée à la lecture qu'après avoir été vue morte deux fois, à au moins ce délai d'écart. */
    private static final long GRACE_MILLIS = 120_000L;
    /** Une donnée vue morte une fois puis plus jamais examinée est oubliée au bout d'une heure. */
    private static final long FORGET_MILLIS = 3_600_000L;
    private static final long FIRST_SWEEP_TICKS = 20L * 150;
    private static final long SWEEP_TICKS = 20L * 600;

    private final SHSSBWarpsGUI plugin;
    /** Données vues mortes : "f:chef" pour un favori, "v:chef:warp" pour un compteur. */
    private final DeadSince deadSince = new DeadSince(GRACE_MILLIS);
    private BukkitTask sweepTask;

    public WarpCleanup(SHSSBWarpsGUI plugin) {
        this.plugin = plugin;
    }

    public void start() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        sweepTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::sweep, FIRST_SWEEP_TICKS, SWEEP_TICKS);
    }

    public void stop() {
        HandlerList.unregisterAll(this);
        if (sweepTask != null) {
            sweepTask.cancel();
            sweepTask = null;
        }
        deadSince.clear();
    }

    // ------------------------------------------------------------------ après une action faite sur ce serveur

    /** Fil principal. Le chef n'a peut-être plus aucun warp public : ses favoris disparaissent alors chez tout le monde. */
    public void ownerMayBeHidden(UUID owner) {
        if (!WarpRules.hasPublicWarps(owner)) {
            deadSince.forget(favoriteKey(owner));
            plugin.getFavoritesManager().purgeTarget(owner);
        }
    }

    /** Fil principal. Le warp vient d'être supprimé. */
    public void warpDeleted(UUID owner, String warpName) {
        plugin.getWarpVisitManager().remove(owner, warpName);
        ownerMayBeHidden(owner);
    }

    /**
     * Fil principal. L'île a changé de chef : ses favoris (chez tous les joueurs), ses visites et sa mise en avant
     * passent au nouveau chef. Peut être rejouée sans effet : il ne reste alors rien au nom de l'ancien chef.
     */
    public void ownerChanged(UUID oldOwner, UUID newOwner) {
        deadSince.forget(favoriteKey(oldOwner));
        deadSince.forget(favoriteKey(newOwner));
        plugin.getFavoritesManager().replaceTarget(oldOwner, newOwner);
        plugin.getWarpVisitManager().moveOwner(oldOwner, newOwner);
        plugin.getFeaturedWarpsManager().moveOwner(oldOwner, newOwner);
    }

    /** Fil principal. Le warp vient d'être renommé : visites et mise en avant suivent son nouveau nom. */
    public void warpRenamed(UUID owner, String oldName, String newName) {
        plugin.getWarpVisitManager().rename(owner, oldName, newName);
        plugin.getFeaturedWarpsManager().rename(owner, oldName, newName);
    }

    // ------------------------------------------------------------------ à la lecture

    /** Fil principal, à l'ouverture du menu : les favoris du joueur absents de la liste sont examinés. */
    public void reviewFavorites(Collection<UUID> favorites, Set<UUID> shownOwners) {
        for (UUID target : favorites) {
            if (!shownOwners.contains(target)) {
                considerFavorite(target);
            }
        }
    }

    private void considerFavorite(UUID target) {
        String key = favoriteKey(target);
        if (WarpRules.hasPublicWarps(target)) {
            deadSince.forget(key);
        } else if (deadLongEnough(key)) {
            plugin.getFavoritesManager().purgeTarget(target);
        }
    }

    private void considerVisits(WarpVisitManager.Entry entry) {
        String key = "v:" + entry.owner() + ":" + entry.warpKey();
        if (WarpRules.warpExists(entry.owner(), entry.warpKey())) {
            deadSince.forget(key);
        } else if (deadLongEnough(key)) {
            plugin.getWarpVisitManager().remove(entry.owner(), entry.warpKey());
        }
    }

    /** Vrai si la donnée a déjà été vue morte il y a au moins {@link #GRACE_MILLIS} ; sinon note l'heure. */
    private boolean deadLongEnough(String key) {
        return knowsAllIslands() && deadSince.seenDead(key, System.currentTimeMillis());
    }

    /** Seul, ce serveur a toutes les îles ; en réseau, seulement avec SHSkyBridge, qui garde celles des autres en mémoire. */
    private boolean knowsAllIslands() {
        NetworkWarps network = plugin.getNetwork();
        return network == null || network.sharesIslands();
    }

    private void sweep() {
        deadSince.prune(System.currentTimeMillis(), FORGET_MILLIS);
        if (!knowsAllIslands()) {
            return;
        }
        NetworkWarps network = plugin.getNetwork();
        if (network == null) {
            plugin.getFavoritesManager().targets().forEach(this::considerFavorite);
        } else {
            // les joueurs hors ligne n'ont leurs favoris qu'en base
            network.favoriteTargets(targets -> targets.forEach(this::considerFavorite));
        }
        plugin.getWarpVisitManager().entries().forEach(this::considerVisits);
    }

    private static String favoriteKey(UUID target) {
        return "f:" + target;
    }

    // ------------------------------------------------------------------ actions de SuperiorSkyblock2 (commandes, menus)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeleteWarp(IslandDeleteWarpEvent event) {
        Island island = event.getIsland();
        UUID owner = WarpRules.ownerOf(island);
        String name = event.getIslandWarp().getName();
        if (owner != null) {
            later(() -> {
                if (island.getWarp(name) == null) {
                    warpDeleted(owner, name);
                }
            });
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCloseWarp(IslandCloseWarpEvent event) {
        UUID owner = WarpRules.ownerOf(event.getIsland());
        if (owner != null) {
            later(() -> ownerMayBeHidden(owner));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDisband(IslandDisbandEvent event) {
        UUID owner = WarpRules.ownerOf(event.getIsland());
        if (owner != null) {
            later(() -> ownerMayBeHidden(owner));
        }
    }

    /**
     * Cession de l'île (commande, menu ou staff). SuperiorSkyblock2 peut appeler l'événement deux fois pour une même
     * cession : l'ancien chef est lu sur l'île (pas dans l'événement) et le déplacement d'une cession déjà faite ne
     * change plus rien.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTransfer(IslandTransferEvent event) {
        Island island = event.getIsland();
        UUID oldOwner = WarpRules.ownerOf(island);
        UUID newOwner = event.getNewOwner() == null ? null : event.getNewOwner().getUniqueId();
        if (oldOwner != null && newOwner != null && !oldOwner.equals(newOwner)) {
            later(() -> {
                if (newOwner.equals(WarpRules.ownerOf(island))) {
                    ownerChanged(oldOwner, newOwner);
                }
            });
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRenameWarp(IslandRenameWarpEvent event) {
        Island island = event.getIsland();
        UUID owner = WarpRules.ownerOf(island);
        IslandWarp warp = event.getIslandWarp();
        String oldName = warp.getName();
        String newName = event.getWarpName();
        if (owner != null && newName != null) {
            later(() -> {
                if (island.getWarp(newName) == warp && !WarpRules.key(oldName).equals(WarpRules.key(newName))) {
                    warpRenamed(owner, oldName, newName);
                }
            });
        }
    }

    /** Au tick suivant, sur le fil principal : l'action de SuperiorSkyblock2 est alors faite (ou annulée). */
    private void later(Runnable task) {
        if (plugin.isEnabled()) {
            plugin.getServer().getScheduler().runTask(plugin, task);
        }
    }
}

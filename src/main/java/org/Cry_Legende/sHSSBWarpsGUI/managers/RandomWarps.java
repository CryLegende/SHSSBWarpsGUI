package org.Cry_Legende.sHSSBWarpsGUI.managers;

import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import com.bgsoftware.superiorskyblock.api.objects.Pair;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfigManager;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ChatUtils;
import org.Cry_Legende.sHSSBWarpsGUI.utils.SafeArrival;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpRules;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Bouton « Au hasard » : départ vers une île de la liste où le joueur n'est jamais allé. SuperiorSkyblock2 garde pour chaque île
 * ses visiteurs et l'heure de leur dernière visite, par un warp, un ami ou à pied : c'est lui qui dit où le joueur est déjà allé.
 * Quand il a tout vu, l'île visitée il y a le plus longtemps.
 * <p>
 * Les visiteurs sont lus hors du fil principal, le chunk de chaque arrivée essayée est chargé sans faire attendre le serveur, et
 * le départ passe par la même téléportation qu'un clic sur un warp ({@link SHSSBWarpsGUI#warpHere}).
 */
public final class RandomWarps {

    /** Île possible et dernière visite du joueur, en millisecondes ; 0 s'il n'y est jamais allé. */
    record Choice<T>(T island, long lastVisit) {
    }

    private final SHSSBWarpsGUI plugin;
    /** Joueurs dont une île est en train d'être cherchée : un deuxième clic n'en lance pas une autre. */
    private final Set<UUID> searching = ConcurrentHashMap.newKeySet();

    public RandomWarps(SHSSBWarpsGUI plugin) {
        this.plugin = plugin;
    }

    /** Fil principal. {@code list} : les îles que la liste montre au joueur. */
    public void go(Player player, List<WarpManager.PlayerWarpData> list) {
        SuperiorPlayer visitor = WarpRules.known(player.getUniqueId());
        if (visitor == null) {
            refuse(player);
            return;
        }
        if (!searching.add(player.getUniqueId())) {
            return;
        }
        player.closeInventory();
        List<WarpManager.PlayerWarpData> candidates = List.copyOf(list);
        try {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                List<Choice<WarpManager.PlayerWarpData>> order;
                try {
                    order = order(choices(candidates, visitor), ThreadLocalRandom.current());
                } catch (RuntimeException e) {
                    searching.remove(player.getUniqueId());
                    throw e;
                }
                onMain(player, () -> attempt(player, visitor, order, 0));
            });
        } catch (RuntimeException e) {
            searching.remove(player.getUniqueId());
            throw e;
        }
    }

    /** Îles où le joueur peut entrer, avec sa dernière visite. */
    private static List<Choice<WarpManager.PlayerWarpData>> choices(List<WarpManager.PlayerWarpData> candidates, SuperiorPlayer visitor) {
        List<Choice<WarpManager.PlayerWarpData>> choices = new ArrayList<>();
        for (WarpManager.PlayerWarpData data : candidates) {
            Island island = data.getIsland();
            if (island == null || !isOpenTo(island, visitor)) {
                continue;
            }
            long lastVisit = 0L;
            for (Pair<SuperiorPlayer, Long> visit : island.getUniqueVisitorsWithTimes()) {
                if (visit.getKey().getUniqueId().equals(visitor.getUniqueId())) {
                    lastVisit = Math.max(1L, visit.getValue());
                    break;
                }
            }
            choices.add(new Choice<>(data, lastVisit));
        }
        return choices;
    }

    /** Pas sa propre île, ni une île verrouillée, ni une île d'où il est banni. */
    private static boolean isOpenTo(Island island, SuperiorPlayer visitor) {
        return !island.isMember(visitor) && !island.isLocked() && !island.isBanned(visitor);
    }

    /** Les îles jamais visitées dans un ordre tiré au sort, puis les autres, la visite la plus ancienne d'abord. */
    static <T> List<Choice<T>> order(List<Choice<T>> choices, Random random) {
        List<Choice<T>> order = new ArrayList<>(choices);
        Collections.shuffle(order, random);
        order.sort(Comparator.comparingLong(Choice::lastVisit));
        return order;
    }

    private void attempt(Player player, SuperiorPlayer visitor, List<Choice<WarpManager.PlayerWarpData>> order, int index) {
        if (index >= order.size() || index >= Math.max(1, plugin.getConfig().getInt("random.tries", 6))) {
            searching.remove(player.getUniqueId());
            refuse(player);
            return;
        }
        WarpManager.PlayerWarpData data = order.get(index).island();
        // la liste date de l'ouverture du menu : l'île et son warp sont relus
        Island island = WarpRules.ownedIsland(data.getOwner().getUniqueId());
        IslandWarp warp = island == null || !isOpenTo(island, visitor) ? null : bestWarp(data, island);
        Location target = warp == null ? null : warp.getLocation();
        if (target == null || target.getWorld() == null) {
            attempt(player, visitor, order, index + 1);
            return;
        }
        target.getWorld().getChunkAtAsync(target.getBlockX() >> 4, target.getBlockZ() >> 4, true).whenComplete((chunk, error) ->
            onMain(player, () -> {
                if (chunk == null || !SafeArrival.isSafe(target)) {
                    attempt(player, visitor, order, index + 1);
                    return;
                }
                searching.remove(player.getUniqueId());
                depart(player, visitor, island, warp, order.get(index).lastVisit() > 0);
            }));
    }

    /** Le warp par lequel arriver : mis en avant, sinon le plus visité, parmi les warps publics que la liste montrait. */
    private IslandWarp bestWarp(WarpManager.PlayerWarpData data, Island island) {
        UUID owner = data.getOwner().getUniqueId();
        IslandWarp best = null;
        int bestScore = -1;
        for (IslandWarp shown : data.getWarps()) {
            IslandWarp warp = island.getWarp(shown.getName());
            if (warp == null || warp.hasPrivateFlag()) {
                continue;
            }
            int score = plugin.getFeaturedWarpsManager().isFeatured(owner, warp.getName()) ? Integer.MAX_VALUE
                : plugin.getWarpVisitManager().getVisitCount(owner, warp.getName());
            if (score > bestScore) {
                best = warp;
                bestScore = score;
            }
        }
        return best;
    }

    private void depart(Player player, SuperiorPlayer visitor, Island island, IslandWarp warp, boolean known) {
        ConfigManager cfg = plugin.getConfigManager();
        SuperiorPlayer owner = island.getOwner();
        ChatUtils.sendMessage(player, cfg.text(known ? "messages.random-known" : "messages.random-new")
            .replace("%owner_name%", owner == null ? cfg.text("placeholders.unknown-player") : owner.getName()));
        plugin.warpHere(visitor, island, warp, () -> {
            plugin.getWarpVisitManager().incrementVisitCount(player, warp);
            cfg.play(player, "teleportation");
        });
    }

    private void refuse(Player player) {
        ChatUtils.sendMessage(player, plugin.getConfigManager().text("messages.random-none"));
        plugin.getConfigManager().play(player, "refus");
    }

    /** Suite sur le fil principal ; rien si le joueur est parti entre-temps. */
    private void onMain(Player player, Runnable next) {
        Runnable guarded = () -> {
            if (!player.isOnline()) {
                searching.remove(player.getUniqueId());
                return;
            }
            try {
                next.run();
            } catch (RuntimeException e) {
                searching.remove(player.getUniqueId());
                throw e;
            }
        };
        if (Bukkit.isPrimaryThread()) {
            guarded.run();
        } else if (plugin.isEnabled()) {
            Bukkit.getScheduler().runTask(plugin, guarded);
        } else {
            searching.remove(player.getUniqueId());
        }
    }
}

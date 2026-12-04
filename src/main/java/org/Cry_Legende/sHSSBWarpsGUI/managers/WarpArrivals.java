package org.Cry_Legende.sHSSBWarpsGUI.managers;

import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Arrivées attendues à un warp. La téléportation de SuperiorSkyblock2 a son propre délai, annulé si le joueur bouge, et
 * ne prévient personne à la fin : le plugin attend donc la téléportation du joueur vers le warp pour compter la visite et
 * jouer le son d'arrivée. Un joueur qui bouge pendant le délai n'arrive jamais : rien n'est compté.
 * <p>
 * Les téléportations peuvent arriver sur les fils de région de DivineMC : la table est concurrente et l'action se fait
 * sur le fil principal.
 */
public final class WarpArrivals implements Listener {

    /** Écart toléré entre le point d'arrivée et l'emplacement du warp, en blocs. */
    private static final double RADIUS = 4.0;

    private record Expected(String world, double x, double y, double z, long deadline, Runnable action) {
    }

    private final SHSSBWarpsGUI plugin;
    private final Map<UUID, Expected> expected = new ConcurrentHashMap<>();

    public WarpArrivals(SHSSBWarpsGUI plugin) {
        this.plugin = plugin;
    }

    public void start() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    public void stop() {
        HandlerList.unregisterAll(this);
        expected.clear();
    }

    /**
     * Lance {@code action} quand le joueur est téléporté près de {@code target} dans les {@code withinMillis}
     * millisecondes. Remplace l'arrivée attendue avant (un seul warp à la fois, comme la téléportation elle-même).
     */
    public void expect(Player player, Location target, long withinMillis, Runnable action) {
        if (target == null) {
            return;
        }
        World world = target.getWorld();
        expected.put(player.getUniqueId(), new Expected(world == null ? null : world.getName(),
            target.getX(), target.getY(), target.getZ(), System.currentTimeMillis() + withinMillis, action));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (expected.isEmpty()) {
            return;
        }
        UUID id = event.getPlayer().getUniqueId();
        Expected wanted = expected.get(id);
        if (wanted == null) {
            return;
        }
        if (System.currentTimeMillis() > wanted.deadline()) {
            expected.remove(id, wanted);
            return;
        }
        Location to = event.getTo();
        if (to == null || !near(wanted, to) || !expected.remove(id, wanted)) {
            return;
        }
        Player player = event.getPlayer();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                wanted.action().run();
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        expected.remove(event.getPlayer().getUniqueId());
    }

    private static boolean near(Expected wanted, Location to) {
        if (wanted.world() != null && (to.getWorld() == null || !wanted.world().equals(to.getWorld().getName()))) {
            return false;
        }
        double dx = to.getX() - wanted.x();
        double dy = to.getY() - wanted.y();
        double dz = to.getZ() - wanted.z();
        return dx * dx + dy * dy + dz * dz <= RADIUS * RADIUS;
    }
}

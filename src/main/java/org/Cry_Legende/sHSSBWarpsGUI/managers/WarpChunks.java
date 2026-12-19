package org.Cry_Legende.sHSSBWarpsGUI.managers;

import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;

/**
 * Chunk d'arrivée d'un warp chargé sans bloquer le serveur. Avant de téléporter, SuperiorSkyblock2 lit les blocs de
 * l'emplacement du warp sur le fil principal pour vérifier qu'il est sûr : un chunk pas encore chargé y était chargé
 * d'un coup, et tout le serveur attendait. Le chunk est donc d'abord chargé par Paper hors du fil principal, puis la
 * téléportation part sur le fil principal. Si le joueur a un délai de téléportation, un ticket du plugin garde ce chunk
 * chargé jusqu'à la vérification de SuperiorSkyblock2, à la fin du délai.
 * <p>
 * Une seule téléportation en attente de chargement par joueur : un nouveau warp demandé entre-temps remplace l'ancien,
 * et rien ne part pour un joueur déconnecté. Les tables sont concurrentes (fils de région de DivineMC), la téléportation
 * part toujours du fil principal.
 */
public final class WarpChunks implements Listener {

    /** Chunk d'un monde. */
    private record ChunkRef(UUID world, int x, int z) {
    }

    private final SHSSBWarpsGUI plugin;
    /** Demande en attente de chargement, par joueur : le numéro de la dernière. */
    private final Map<UUID, Long> pending = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();
    /** Chunks gardés chargés par le plugin, avec le nombre de téléportations qui en ont besoin. */
    private final Map<ChunkRef, Integer> held = new ConcurrentHashMap<>();
    private volatile boolean running;

    public WarpChunks(SHSSBWarpsGUI plugin) {
        this.plugin = plugin;
    }

    public void start() {
        running = true;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    public void stop() {
        running = false;
        HandlerList.unregisterAll(this);
        pending.clear();
        for (ChunkRef ref : held.keySet()) {
            World world = Bukkit.getWorld(ref.world());
            if (world != null) {
                world.removePluginChunkTicket(ref.x(), ref.z(), plugin);
            }
        }
        held.clear();
    }

    /**
     * Lance {@code warp} sur le fil principal une fois le chunk de {@code target} chargé : tout de suite s'il l'est déjà,
     * sinon quand Paper l'a chargé hors du fil principal. Si {@code keepTicks} est positif, le chunk reste chargé ce
     * nombre de ticks après le lancement. Rien ne part si le joueur s'est déconnecté ou a demandé un autre warp entre-temps.
     */
    public void whenLoaded(Player player, Location target, long keepTicks, Runnable warp) {
        World world = target == null ? null : target.getWorld();
        if (world == null) {
            // monde de l'île pas chargé : SuperiorSkyblock2 le charge lui-même avant la vérification
            pending.remove(player.getUniqueId());
            warp.run();
            return;
        }
        int chunkX = target.getBlockX() >> 4;
        int chunkZ = target.getBlockZ() >> 4;
        UUID id = player.getUniqueId();
        long request = sequence.incrementAndGet();
        pending.put(id, request);
        if (world.isChunkLoaded(chunkX, chunkZ)) {
            launch(player, request, world, chunkX, chunkZ, keepTicks, warp);
            return;
        }
        world.getChunkAtAsync(chunkX, chunkZ, true, true).whenComplete((chunk, error) -> {
            // en cas d'échec du chargement, la téléportation part quand même : SuperiorSkyblock2 charge alors le chunk
            Runnable go = () -> launch(player, request, world, chunkX, chunkZ, keepTicks, warp);
            if (Bukkit.isPrimaryThread()) {
                go.run();
            } else if (running) {
                Bukkit.getScheduler().runTask(plugin, go);
            }
        });
    }

    private void launch(Player player, long request, World world, int chunkX, int chunkZ, long keepTicks, Runnable warp) {
        if (!running || !pending.remove(player.getUniqueId(), request) || !player.isOnline()) {
            return;
        }
        if (keepTicks > 0 && world.isChunkLoaded(chunkX, chunkZ)) {
            hold(new ChunkRef(world.getUID(), chunkX, chunkZ), world, keepTicks);
        }
        try {
            warp.run();
        } catch (RuntimeException e) {
            // lancé depuis la fin d'un chargement : sans ce relevé, l'erreur se perdrait dans le CompletableFuture
            plugin.getLogger().log(Level.WARNING, "Téléportation au warp impossible pour " + player.getName(), e);
        }
    }

    /** Garde le chunk chargé {@code ticks} ticks. Plusieurs joueurs vers le même chunk : un seul ticket, rendu au dernier. */
    private void hold(ChunkRef ref, World world, long ticks) {
        held.compute(ref, (key, count) -> {
            if (count == null) {
                world.addPluginChunkTicket(key.x(), key.z(), plugin);
                return 1;
            }
            return count + 1;
        });
        Bukkit.getScheduler().runTaskLater(plugin, () -> release(ref), ticks);
    }

    private void release(ChunkRef ref) {
        held.computeIfPresent(ref, (key, count) -> {
            if (count > 1) {
                return count - 1;
            }
            World world = Bukkit.getWorld(key.world());
            if (world != null) {
                world.removePluginChunkTicket(key.x(), key.z(), plugin);
            }
            return null;
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        pending.remove(event.getPlayer().getUniqueId());
    }
}

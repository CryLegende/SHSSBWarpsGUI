package org.Cry_Legende.sHSSBWarpsGUI.utils;

import com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI;
import com.bgsoftware.superiorskyblock.api.key.Key;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

/**
 * Le même contrôle d'arrivée que SuperiorSkyblock2 avant une téléportation à un warp : un bloc de sa liste safe_blocks.yml sous
 * les pieds, et ni bloc qui étouffe, ni lave, ni feu à la hauteur du joueur. Fait avant lui, il évite d'envoyer quelqu'un vers
 * un warp qui serait refusé, et que SuperiorSkyblock2 supprimerait alors ({@code delete-unsafe-warps}).
 */
public final class SafeArrival {

    private SafeArrival() {
    }

    /** Fil principal, chunk déjà chargé. */
    public static boolean isSafe(Location location) {
        World world = location == null ? null : location.getWorld();
        if (world == null || !world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) {
            return false;
        }
        Block feet = location.getBlock();
        return standsAt(feet) || standsAt(feet.getRelative(BlockFace.DOWN));
    }

    private static boolean standsAt(Block feet) {
        return !harms(feet) && !harms(feet.getRelative(BlockFace.UP))
            && SuperiorSkyblockAPI.getSuperiorSkyblock().getSettings().getSafeBlocks().contains(Key.of(feet.getRelative(BlockFace.DOWN)));
    }

    private static boolean harms(Block block) {
        return block.getType() == Material.LAVA || block.getType() == Material.FIRE || block.isSuffocating();
    }
}

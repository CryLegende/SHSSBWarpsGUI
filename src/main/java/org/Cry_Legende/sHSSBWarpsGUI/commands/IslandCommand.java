package org.Cry_Legende.sHSSBWarpsGUI.commands;

import com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI;
import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfigManager;
import org.Cry_Legende.sHSSBWarpsGUI.config.WarpCategory;
import org.Cry_Legende.sHSSBWarpsGUI.gui.MainWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.gui.PlayerSpecificWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.managers.WarpManager;
import org.Cry_Legende.sHSSBWarpsGUI.managers.WarpVisitManager;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ChatUtils;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpIcons;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpRules;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** /is warps, /is warp et /is editwarp, interceptées avant SuperiorSkyblock2 par {@link CommandManager}. */
public class IslandCommand {

    private final SHSSBWarpsGUI plugin;

    public IslandCommand(SHSSBWarpsGUI plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ commandes

    /** /is warps : liste des warps de tous les joueurs ; /is warps &lt;pseudo&gt; : warps de l'île de ce joueur. */
    public void handleWarpsCommand(Player player, String[] args) {
        ConfigManager cfg = plugin.getConfigManager();
        if (args.length == 0) {
            if (!player.hasPermission("shssbwarpsgui.use")) {
                ChatUtils.sendMessage(player, cfg.msgNoPermissionCommand);
                return;
            }
            openMainGui(player);
            return;
        }
        if (!player.hasPermission("shssbwarpsgui.warps.list.other")) {
            ChatUtils.sendMessage(player, cfg.msgNoPermissionCommand);
            return;
        }
        // SuperiorSkyblock2 connaît tous les joueurs : rien n'est lu sur le disque
        SuperiorPlayer target = SuperiorSkyblockAPI.getPlayers().getSuperiorPlayer(args[0]);
        if (target == null) {
            String key = Bukkit.getOfflinePlayerIfCached(args[0]) == null ? "messages.player-never-played" : "messages.player-no-island";
            ChatUtils.sendMessage(player, cfg.text(key).replace("%player%", args[0]));
            return;
        }
        Island island = target.getIsland();
        if (island == null) {
            ChatUtils.sendMessage(player, cfg.text("messages.player-no-island").replace("%player%", target.getName()));
            return;
        }
        openPlayerWarpsGui(player, island);
    }

    /** /is warp : warps de son île ; /is warp &lt;nom&gt; : téléportation à l'un d'eux. */
    public void handleWarpCommand(Player player, String[] args) {
        ConfigManager cfg = plugin.getConfigManager();
        if (!player.hasPermission(args.length == 0 ? "shssbwarpsgui.warp.self" : "shssbwarpsgui.warp.teleport")) {
            ChatUtils.sendMessage(player, cfg.msgNoPermissionCommand);
            return;
        }
        SuperiorPlayer sPlayer = WarpRules.known(player.getUniqueId());
        Island island = sPlayer == null ? null : sPlayer.getIsland();
        if (island == null) {
            ChatUtils.sendMessage(player, cfg.msgNoIsland);
            return;
        }

        if (args.length == 0) {
            if (island.getIslandWarps().isEmpty()) {
                ChatUtils.sendMessage(player, cfg.text("messages.no-warps-on-island"));
                return;
            }
            openPlayerWarpsGui(player, island);
            return;
        }
        String warpName = String.join(" ", args);
        IslandWarp targetWarp = island.getWarp(warpName);
        if (targetWarp == null) {
            ChatUtils.sendMessage(player, cfg.msgWarpNotFound.replace("%warp_name%", warpName));
            return;
        }
        // téléportation de SuperiorSkyblock2 : son délai, annulé si le joueur bouge, puis le son d'arrivée
        plugin.warpHere(sPlayer, island, targetWarp, () -> cfg.play(player, "teleportation"));
    }

    /** /is editwarp &lt;warp&gt; confirmicon | rename &lt;nom&gt; | categorie &lt;nom&gt;. */
    public void handleEditWarpCommand(Player player, String[] args) {
        ConfigManager cfg = plugin.getConfigManager();
        if (!player.hasPermission("shssbwarpsgui.warp.edit")) {
            ChatUtils.sendMessage(player, cfg.msgNoPermissionCommand);
            return;
        }
        Island island = WarpRules.islandOf(player.getUniqueId());
        if (island == null) {
            ChatUtils.sendMessage(player, cfg.msgNoIsland);
            return;
        }
        if (args.length < 2) {
            ChatUtils.sendMessage(player, cfg.text("messages.editwarp-usage"));
            return;
        }
        String warpName = args[0];
        String option = args[1].toLowerCase(Locale.ROOT);
        IslandWarp warp = island.getWarp(warpName);
        if (warp == null) {
            ChatUtils.sendMessage(player, cfg.msgWarpNotFound.replace("%warp_name%", warpName));
            return;
        }
        switch (option) {
            case "confirmicon":
                handleConfirmIcon(player, warp);
                break;
            case "rename":
                if (args.length < 3) {
                    ChatUtils.sendMessage(player, cfg.text("messages.editwarp-rename-usage").replace("%warp_name%", warp.getName()));
                    return;
                }
                handleRenameWarp(player, island, warp, String.join(" ", Arrays.copyOfRange(args, 2, args.length)));
                break;
            case "categorie":
            case "catégorie":
                WarpCategory category = args.length < 3 ? null
                    : plugin.getWarpCategories().find(String.join(" ", Arrays.copyOfRange(args, 2, args.length)));
                if (category == null) {
                    ChatUtils.sendMessage(player, cfg.text("messages.editwarp-category-usage")
                        .replace("%categories%", String.join("|", categoryIds())));
                    return;
                }
                WarpRules.setCategory(plugin, player, warp, category);
                break;
            default:
                ChatUtils.sendMessage(player, cfg.text("messages.editwarp-unknown-option").replace("%option%", option));
                break;
        }
    }

    // ------------------------------------------------------------------ complétion

    public List<String> getWarpsTabComplete(Player player, String[] args) {
        if (args.length == 1 && player.hasPermission("shssbwarpsgui.warps.list.other")) {
            String input = args[0].toLowerCase(Locale.ROOT);
            List<String> names = Bukkit.getOnlinePlayers().stream()
                .filter(player::canSee)
                .map(Player::getName)
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(input))
                .collect(Collectors.toList());
            return names;
        }
        return Collections.emptyList();
    }

    public List<String> getWarpTabComplete(Player player, String[] args) {
        if (args.length == 1 && player.hasPermission("shssbwarpsgui.warp.teleport")) {
            Island island = WarpRules.islandOf(player.getUniqueId());
            if (island != null) {
                String input = args[0].toLowerCase(Locale.ROOT);
                return island.getIslandWarps().keySet().stream()
                    .filter(warpName -> warpName.toLowerCase(Locale.ROOT).startsWith(input))
                    .collect(Collectors.toList());
            }
        }
        return Collections.emptyList();
    }

    public List<String> getEditWarpTabComplete(Player player, String[] args) {
        if (!player.hasPermission("shssbwarpsgui.warp.edit")) return Collections.emptyList();
        Island island = WarpRules.islandOf(player.getUniqueId());
        if (island == null) return Collections.emptyList();

        if (args.length == 1) {
            String input = args[0].toLowerCase(Locale.ROOT);
            return island.getIslandWarps().keySet().stream()
                .filter(warpName -> warpName.toLowerCase(Locale.ROOT).startsWith(input))
                .collect(Collectors.toList());
        }

        if (args.length == 2) {
            String input = args[1].toLowerCase(Locale.ROOT);
            return Arrays.asList("rename", "confirmicon", "categorie").stream()
                .filter(opt -> opt.startsWith(input))
                .collect(Collectors.toList());
        }

        if (args.length == 3 && args[1].equalsIgnoreCase("categorie")) {
            String input = args[2].toLowerCase(Locale.ROOT);
            return categoryIds().stream().filter(id -> id.toLowerCase(Locale.ROOT).startsWith(input)).collect(Collectors.toList());
        }

        return Collections.emptyList();
    }

    private List<String> categoryIds() {
        return plugin.getConfigManager().warpCategories.stream().map(WarpCategory::id).collect(Collectors.toList());
    }

    // ------------------------------------------------------------------ actions

    /**
     * L'objet en main devient l'icône du warp : son aspect seulement (sans sa description ni son contenu), la
     * description du warp est gardée.
     */
    private void handleConfirmIcon(Player player, IslandWarp warp) {
        ConfigManager cfgMgr = plugin.getConfigManager();
        ItemStack itemInHand = player.getInventory().getItemInMainHand();
        if (itemInHand.getType() == Material.AIR) {
            ChatUtils.sendMessage(player, cfgMgr.text("messages.icon-empty-hand"));
            return;
        }

        ItemStack newIcon = WarpIcons.clean(itemInHand);
        ItemMeta newMeta = newIcon.getItemMeta();
        if (newMeta != null) {
            ItemStack oldIcon = warp.getRawIcon();
            ItemMeta oldMeta = oldIcon == null ? null : oldIcon.getItemMeta();
            newMeta.lore(oldMeta != null && oldMeta.hasLore() ? oldMeta.lore() : null);
            newIcon.setItemMeta(newMeta);
        }

        warp.setIcon(newIcon);
        ChatUtils.sendMessage(player, cfgMgr.msgWarpIconSet.replace("%warp_name%", warp.getName()));
    }

    private void handleRenameWarp(Player player, Island island, IslandWarp warp, String newName) {
        ConfigManager cfgMgr = plugin.getConfigManager();
        WarpRules.RenameCheck check = WarpRules.checkRename(plugin, island, warp, newName);
        if (check == WarpRules.RenameCheck.INVALID) {
            ChatUtils.sendMessage(player, cfgMgr.text("messages.rename-invalid")
                .replace("%max_length%", String.valueOf(WarpRules.maxNameLength(plugin))));
            return;
        }
        if (check == WarpRules.RenameCheck.EXISTS) {
            ChatUtils.sendMessage(player, cfgMgr.text("messages.rename-exists").replace("%new_name%", newName));
            return;
        }
        String oldName = warp.getName();
        WarpRules.rename(plugin, island, warp, newName);
        ChatUtils.sendMessage(player, cfgMgr.msgWarpRenamed.replace("%old_warp_name%", oldName).replace("%new_warp_name%", newName));
    }

    /**
     * Ouvre la liste des warps de tous les joueurs : construite hors du fil principal, triée (mis en avant, chef en ligne
     * et visible, le plus visité, nom). Les favoris du joueur absents de la liste sont examinés au passage.
     */
    public void openMainGui(Player player) {
        plugin.getWarpManager().getAllWarpsSorted().thenAcceptAsync(allWarps -> {
            if (!player.isOnline()) {
                return; // parti pendant le chargement de la liste
            }
            WarpVisitManager warpVisitManager = plugin.getWarpVisitManager();

            // clés de tri calculées une fois par île : le comparateur est appelé n log n fois
            Map<WarpManager.PlayerWarpData, Boolean> visibleOnline = new IdentityHashMap<>();
            Map<WarpManager.PlayerWarpData, Integer> totalVisits = new IdentityHashMap<>();
            for (WarpManager.PlayerWarpData pwd : allWarps) {
                UUID ownerId = pwd.getOwner().getUniqueId();
                visibleOnline.put(pwd, pwd.isOnline() && plugin.isVisibleOnline(player, ownerId));
                totalVisits.put(pwd, pwd.getWarps().stream()
                    .mapToInt(w -> warpVisitManager.getVisitCount(ownerId, w.getName()))
                    .sum());
            }
            allWarps.sort(Comparator
                .comparing((WarpManager.PlayerWarpData d) -> !d.hasFeaturedWarp())
                .thenComparing(d -> !visibleOnline.get(d))
                .thenComparing(d -> -totalVisits.get(d))
                .thenComparing(WarpManager.PlayerWarpData::getOwnerName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));

            MainWarpsGUI gui = new MainWarpsGUI(plugin, player, allWarps);
            plugin.getWarpCleanup().reviewFavorites(plugin.getFavoritesManager().getFavorites(player.getUniqueId()), gui.shownOwners());
            if (allWarps.isEmpty()) {
                ChatUtils.sendMessage(player, plugin.getConfigManager().text("messages.no-warps-available"));
                return;
            }
            gui.open();
        }, runnable -> {
            if (Bukkit.isPrimaryThread()) {
                runnable.run();
            } else if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, runnable);
            }
        }).exceptionally(error -> {
            plugin.getLogger().log(java.util.logging.Level.WARNING, "Impossible de construire la liste des warps pour " + player.getName(), error);
            if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, () -> ChatUtils.sendMessage(player, plugin.getConfigManager().msgGenericError));
            }
            return null;
        });
    }

    /** Warps d'une île, ouverts au nom de son chef ; le bouton retour mène à la liste des warps de tous les joueurs. */
    private void openPlayerWarpsGui(Player viewer, Island island) {
        UUID owner = WarpRules.ownerOf(island);
        if (owner == null) {
            ChatUtils.sendMessage(viewer, plugin.getConfigManager().msgIslandNotFound);
            return;
        }
        List<IslandWarp> warps = WarpRules.visibleWarps(viewer, island);
        if (warps.isEmpty()) {
            ChatUtils.sendMessage(viewer, plugin.getConfigManager().text("messages.no-accessible-warps"));
            return;
        }
        new PlayerSpecificWarpsGUI(plugin, viewer, Bukkit.getOfflinePlayer(owner), warps, null).open();
    }
}

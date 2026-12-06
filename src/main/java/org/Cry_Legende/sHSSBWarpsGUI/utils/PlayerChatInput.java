package org.Cry_Legende.sHSSBWarpsGUI.utils;

import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import io.papermc.paper.event.player.AsyncChatEvent;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerChatInput implements Listener {

    // Lu depuis le thread du chat (asynchrone) et modifié sur le thread principal
    private static final Map<UUID, PendingWarpActionInfo> pendingActions = new ConcurrentHashMap<>();
    private final SHSSBWarpsGUI plugin;

    public enum InputType {
        RENAME_WARP,
        SET_WARP_DESCRIPTION_LINE
    }

    private static class PendingWarpActionInfo {
        InputType type;
        IslandWarp warp;
        List<String> currentLoreInput;

        PendingWarpActionInfo(InputType type, IslandWarp warp) {
            this.type = type;
            this.warp = warp;
            if (type == InputType.SET_WARP_DESCRIPTION_LINE) {
                this.currentLoreInput = new ArrayList<>();
            }
        }
    }

    public PlayerChatInput(SHSSBWarpsGUI plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public static void requestPlayerInput(Player player, InputType type, IslandWarp warp) {
        pendingActions.put(player.getUniqueId(), new PendingWarpActionInfo(type, warp));
    }

    public static boolean hasPendingAction(Player player) {
        return pendingActions.containsKey(player.getUniqueId());
    }

    public static void clearPendingAction(Player player) {
        pendingActions.remove(player.getUniqueId());
    }

    public static void clearAllPendingActions() {
        pendingActions.clear();
    }


    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        pendingActions.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();

        PendingWarpActionInfo actionInfo = pendingActions.get(playerId);
        if (actionInfo != null) {
            event.setCancelled(true);
            // le texte comme le joueur l'a tapé, codes & compris : message() est déjà passé par la décoration du chat des autres plugins
            String input = event.signedMessage().message();

            Bukkit.getScheduler().runTask(plugin, () -> {
                ConfigManager cfgMgr = plugin.getConfigManager();
                Island island = actionInfo.warp.getIsland();

                if (island == null) {
                    ChatUtils.sendMessage(player, cfgMgr.msgIslandNotFound);
                    pendingActions.remove(playerId);
                    return;
                }
                IslandWarp currentWarp = island.getWarp(actionInfo.warp.getName());
                if (currentWarp == null) {
                    String msg = cfgMgr.msgWarpNotFound.replace("%warp_name%", actionInfo.warp.getName());
                    ChatUtils.sendMessage(player, msg);
                    pendingActions.remove(playerId);
                    return;
                }
                actionInfo.warp = currentWarp;

                String messageToSend;

                if (input.equalsIgnoreCase("annuler") || input.equalsIgnoreCase("cancel")) {
                    pendingActions.remove(playerId);
                    ChatUtils.sendMessage(player, cfgMgr.msgActionCancelled);
                    return;
                }

                switch (actionInfo.type) {
                    case RENAME_WARP:
                        int maxLength = WarpRules.maxNameLength(plugin);
                        WarpRules.RenameCheck renameCheck = WarpRules.checkRename(plugin, island, actionInfo.warp, input);

                        if (renameCheck == WarpRules.RenameCheck.INVALID) {
                            ChatUtils.sendMessage(player, cfgMgr.text("messages.chat-rename-invalid").replace("%max_length%", String.valueOf(maxLength)));
                            return;
                        }
                        if (renameCheck == WarpRules.RenameCheck.EXISTS) {
                            ChatUtils.sendMessage(player, cfgMgr.text("messages.chat-rename-exists").replace("%new_name%", input));
                            return;
                        }

                        String oldName = actionInfo.warp.getName();
                        WarpRules.rename(plugin, island, actionInfo.warp, input);

                        messageToSend = cfgMgr.msgWarpRenamed
                            .replace("%old_warp_name%", oldName)
                            .replace("%new_warp_name%", input);
                        ChatUtils.sendMessage(player, messageToSend);
                        pendingActions.remove(playerId);
                        break;

                    case SET_WARP_DESCRIPTION_LINE:
                        int maxLoreLines = plugin.getConfig().getInt("manage-warp-gui.max-lore-lines", 5);

                        if (input.equalsIgnoreCase("fin")) {
                            WarpRules.applyDescription(plugin, player, actionInfo.warp, actionInfo.currentLoreInput);
                            pendingActions.remove(playerId);
                        } else if (input.equalsIgnoreCase("clear")) {
                            actionInfo.currentLoreInput.clear();
                            ChatUtils.sendMessage(player, cfgMgr.text("messages.chat-desc-cleared"));
                        } else {
                            if (actionInfo.currentLoreInput.size() >= maxLoreLines) {
                                messageToSend = cfgMgr.msgMaxLoreLinesReached.replace("%max_lines%", String.valueOf(maxLoreLines));
                                ChatUtils.sendMessage(player, messageToSend);
                                return;
                            }
                            String[] lines = input.split("//");
                            for (String line : lines) {
                                // ligne grise si elle ne commence pas par un code couleur
                                if (!line.startsWith("&")) {
                                    line = "&7" + line;
                                }

                                if (actionInfo.currentLoreInput.size() < maxLoreLines) {
                                    actionInfo.currentLoreInput.add(line);
                                } else {
                                    messageToSend = cfgMgr.msgMaxLoreLinesReached
                                        .replace("%max_lines%", String.valueOf(maxLoreLines))
                                        + cfgMgr.text("messages.chat-desc-line-ignored").replace("%line%", line);
                                    ChatUtils.sendMessage(player, messageToSend);
                                    break;
                                }
                            }
                            ChatUtils.sendMessage(player, cfgMgr.text("messages.chat-desc-lines-added")
                                .replace("%count%", String.valueOf(actionInfo.currentLoreInput.size()))
                                .replace("%max_lines%", String.valueOf(maxLoreLines)));
                        }
                        break;
                }
            });
        }
    }
}

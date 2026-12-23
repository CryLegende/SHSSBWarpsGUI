package org.Cry_Legende.sHSSBWarpsGUI.utils;

import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public class PlayerChatInput implements Listener {

    // Lu depuis le thread du chat (asynchrone) et modifié sur le thread principal
    private static final Map<UUID, PendingWarpActionInfo> pendingActions = new ConcurrentHashMap<>();
    private final SHSSBWarpsGUI plugin;

    public enum InputType {
        RENAME_WARP,
        SET_WARP_DESCRIPTION_LINE,
        SEARCH_WARPS
    }

    private static class PendingWarpActionInfo {
        InputType type;
        IslandWarp warp;
        List<String> currentLoreInput;
        // recherche : ce qu'il faut faire du texte tapé
        Consumer<String> search;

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

    /** Le prochain message du joueur est le texte à chercher dans la liste des warps ; appelé sur le fil principal. */
    public static void requestSearch(Player player, Consumer<String> search) {
        PendingWarpActionInfo info = new PendingWarpActionInfo(InputType.SEARCH_WARPS, null);
        info.search = search;
        pendingActions.put(player.getUniqueId(), info);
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

    /**
     * Saisie prise sur {@link AsyncPlayerChatEvent} en LOWEST : Paper le lance avant l'évènement de chat moderne, donc le
     * texte tapé passe avant le mute (Essentials, LiteBans), le chat d'île, les régions WorldGuard, les relais vers
     * Discord et SHChatControl ; il n'est jamais avalé, détourné ni vu par eux.
     */
    @SuppressWarnings("deprecation") // l'évènement moderne passe après tous les écouteurs de l'ancien
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();

        PendingWarpActionInfo actionInfo = pendingActions.get(playerId);
        if (actionInfo != null) {
            event.setCancelled(true);
            String input = event.getMessage();

            Bukkit.getScheduler().runTask(plugin, () -> {
                ConfigManager cfgMgr = plugin.getConfigManager();
                if (actionInfo.type == InputType.SEARCH_WARPS) {
                    pendingActions.remove(playerId, actionInfo);
                    if (input.equalsIgnoreCase("annuler") || input.equalsIgnoreCase("cancel")) {
                        ChatUtils.sendMessage(player, cfgMgr.msgActionCancelled);
                    } else if (player.isOnline()) {
                        actionInfo.search.accept(input);
                    }
                    return;
                }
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

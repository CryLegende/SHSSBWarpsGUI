package org.Cry_Legende.sHSSBWarpsGUI.managers;

import com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI;
import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfigManager;
import org.Cry_Legende.sHSSBWarpsGUI.dialog.WarpDialogs;
import org.Cry_Legende.sHSSBWarpsGUI.gui.MainWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ChatUtils;
import org.Cry_Legende.sHSSBWarpsGUI.utils.PlayerChatInput;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpIcons;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpSearch;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Bouton « Chercher un joueur » de la liste des warps : le texte est demandé dans une fenêtre (dans le chat pour un client trop
 * ancien), la recherche ({@link WarpSearch}) se fait hors du fil principal, puis la même liste montre ce qu'elle a trouvé. Un
 * seul résultat, ou le pseudo entier d'un joueur : ses warps s'ouvrent tout de suite.
 */
public final class WarpSearches {

    private final SHSSBWarpsGUI plugin;

    public WarpSearches(SHSSBWarpsGUI plugin) {
        this.plugin = plugin;
    }

    /** Demande le texte à chercher ; la fenêtre annulée, la liste revient comme elle était. */
    public void ask(Player player, MainWarpsGUI list) {
        ask(player, list, null, null);
    }

    private void ask(Player player, MainWarpsGUI list, String typed, String error) {
        WarpDialogs dialogs = plugin.getWarpDialogs();
        if (dialogs != null && dialogs.supported(player)) {
            if (error == null) {
                player.closeInventory();
            }
            if (dialogs.askSearch(player, typed, error, (p, text) -> {
                if (text == null) {
                    list.open();
                } else {
                    search(p, list, text, true);
                }
            }, () -> askInChat(player, list))) {
                return;
            }
        }
        askInChat(player, list);
    }

    private void askInChat(Player player, MainWarpsGUI list) {
        player.closeInventory();
        ChatUtils.sendMessage(player, plugin.getConfigManager().text("messages.instruction-search"));
        PlayerChatInput.requestSearch(player, text -> search(player, list, text, false));
    }

    private void search(Player player, MainWarpsGUI list, String raw, boolean dialog) {
        int max = Math.max(1, plugin.getConfig().getInt("dialogues.recherche.longueur-max", 32));
        String typed = raw.length() > max ? raw.substring(0, max).strip() : raw.strip();
        if (WarpSearch.fold(typed).isEmpty()) {
            nothing(player, list, typed, "recherche-vide", dialog);
            return;
        }
        if (dialog) {
            plugin.getWarpDialogs().awaitReply(player);
        }
        WarpSearch search = new WarpSearch(plugin.getConfig().getInt("search.one-typo-from", 4), plugin.getConfig().getInt("search.two-typos-from", 7));
        List<WarpManager.PlayerWarpData> everything = list.everything();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            List<WarpSearch.Hit<UUID>> found = null;
            String reason = null;
            try {
                List<WarpSearch.Entry<UUID>> entries = entries(everything);
                found = search.find(typed, entries);
                if (found.isEmpty()) {
                    // un vrai pseudo sans warp public : le dire, plutôt que de proposer ceux qui lui ressemblent
                    reason = playerReason(typed);
                    if (reason == null) {
                        found = search.findNear(typed, entries);
                        reason = "recherche-rien";
                    }
                }
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Recherche « " + typed + " » impossible pour " + player.getName(), e);
                found = null;
            }
            List<WarpSearch.Hit<UUID>> hits = found;
            String empty = reason;
            if (plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, () -> show(player, list, typed, hits, empty, dialog));
            }
        });
    }

    /** Tous les textes de la liste où chercher : pseudos de l'île, son nom, ses warps publics et leur description. */
    private static List<WarpSearch.Entry<UUID>> entries(List<WarpManager.PlayerWarpData> everything) {
        List<WarpSearch.Entry<UUID>> entries = new ArrayList<>(everything.size());
        for (WarpManager.PlayerWarpData data : everything) {
            Island island = data.getIsland();
            if (island == null) {
                continue;
            }
            List<String> members = new ArrayList<>();
            for (SuperiorPlayer member : island.getIslandMembers(false)) {
                members.add(member.getName());
            }
            List<WarpSearch.WarpText> warps = new ArrayList<>(data.getWarps().size());
            for (IslandWarp warp : data.getWarps()) {
                warps.add(new WarpSearch.WarpText(warp.getName(), ChatUtils.plain(warp.getName()), WarpIcons.description(warp)));
            }
            entries.add(new WarpSearch.Entry<>(data.getOwner().getUniqueId(), data.getOwnerName() == null ? "" : data.getOwnerName(),
                members, ChatUtils.plain(island.getRawName()), warps));
        }
        return entries;
    }

    /** @param hits null si la recherche a échoué ; vide, {@code empty} dit pourquoi */
    private void show(Player player, MainWarpsGUI list, String typed, List<WarpSearch.Hit<UUID>> hits, String empty, boolean dialog) {
        if (!player.isOnline()) {
            return;
        }
        ConfigManager cfg = plugin.getConfigManager();
        if (hits == null) {
            if (dialog) {
                plugin.getWarpDialogs().close(player);
            }
            ChatUtils.sendMessage(player, cfg.msgGenericError);
            return;
        }
        if (hits.isEmpty()) {
            nothing(player, list, typed, empty, dialog);
            return;
        }
        WarpSearch.Hit<UUID> best = hits.get(0);
        boolean only = hits.size() == 1;
        if (only) {
            list.showEverything();
        } else {
            list.showSearch(typed, hits);
        }
        if (only || best.exactPlayer()) {
            if (plugin.getGuiListener().openPlayerWarps(player, best.value(), list)) {
                if (best.field() == WarpSearch.Field.MEMBER) {
                    ChatUtils.sendMessage(player, cfg.text("messages.search-member").replace("%member%", best.text())
                        .replace("%player%", ownerName(list, best.value())));
                }
                return;
            }
            // ses warps viennent d'être fermés : la liste reste
        } else {
            cfg.play(player, "navigation");
        }
        list.open();
    }

    private static String ownerName(MainWarpsGUI list, UUID owner) {
        for (WarpManager.PlayerWarpData data : list.everything()) {
            if (data.getOwner().getUniqueId().equals(owner) && data.getOwnerName() != null) {
                return data.getOwnerName();
            }
        }
        return "";
    }

    /** Pourquoi un joueur connu, au pseudo tapé en entier, n'est pas dans la liste ; null si personne n'a ce pseudo. */
    private static String playerReason(String typed) {
        for (String name : List.of(typed, "." + typed)) {
            SuperiorPlayer known = name.contains(" ") ? null : SuperiorSkyblockAPI.getPlayers().getSuperiorPlayer(name);
            if (known != null) {
                return known.getIsland() == null ? "recherche-sans-ile" : "recherche-sans-warp";
            }
        }
        return null;
    }

    /** Rien à montrer : la fenêtre revient avec le texte et la raison ; dans le chat, la raison puis la liste. */
    private void nothing(Player player, MainWarpsGUI list, String typed, String reason, boolean dialog) {
        ConfigManager cfg = plugin.getConfigManager();
        cfg.play(player, "refus");
        String shown = ChatUtils.plain(typed);
        if (dialog) {
            ask(player, list, typed, plugin.getWarpDialogs().error(reason, "%query%", shown));
        } else {
            ChatUtils.sendMessage(player, cfg.text("messages." + reason).replace("%query%", shown));
            list.open();
        }
    }
}

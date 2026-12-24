package org.Cry_Legende.sHSSBWarpsGUI.utils;

import com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI;
import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.IslandPrivilege;
import com.bgsoftware.superiorskyblock.api.island.warps.IslandWarp;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.Cry_Legende.sHSSBWarpsGUI.config.ConfigManager;
import org.Cry_Legende.sHSSBWarpsGUI.config.WarpCategory;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Règles partagées par la saisie dans le chat ({@link PlayerChatInput}), la saisie par dialogue, les commandes et les
 * menus : un seul endroit pour les validations et pour savoir qui voit quoi, afin que tous les chemins acceptent et
 * refusent exactement les mêmes choses.
 * <p>
 * Les joueurs sont toujours cherchés dans la mémoire de SuperiorSkyblock2 sans jamais y être créés : une recherche par
 * UUID de l'API crée sinon un joueur inconnu dans sa base.
 */
public final class WarpRules {

    /** Longueur maximale d'un nom de warp pour SuperiorSkyblock2, codes couleur compris. */
    public static final int SSB_MAX_NAME_LENGTH = 255;

    private WarpRules() {
    }

    public enum RenameCheck {OK, INVALID, EXISTS}

    /**
     * Droits d'île demandés pour toucher aux warps, les mêmes que /is setwarp et /is delwarp : le chef les donne à un rang
     * dans /is permissions.
     */
    public enum Right {
        /** Nom, icône, description, catégorie, position et visibilité. */
        EDIT("SET_WARP", "messages.no-right-edit"),
        /** Suppression. */
        DELETE("DELETE_WARP", "messages.no-right-delete");

        private final String privilege;
        private final String refusal;

        Right(String privilege, String refusal) {
            this.privilege = privilege;
            this.refusal = refusal;
        }
    }

    /**
     * Longueur maximale (en caractères visibles) d'un nom de warp : celle des noms d'île de SuperiorSkyblock2.
     */
    public static int maxNameLength(SHSSBWarpsGUI plugin) {
        return plugin.getSuperiorSkyblock().getSettings().getIslandNames().getMaxLength();
    }

    /** Clé d'un nom de warp dans SuperiorSkyblock2 : deux noms de même clé sont le même warp. */
    public static String key(String warpName) {
        return warpName.toLowerCase(Locale.ENGLISH);
    }

    /**
     * Nom vide, trop long (en caractères visibles, ou au-delà de ce que SuperiorSkyblock2 accepte), ou déjà pris par un
     * autre warp de l'île. Changer seulement les majuscules du nom actuel est permis.
     */
    public static RenameCheck checkRename(SHSSBWarpsGUI plugin, Island island, IslandWarp warp, String input) {
        if (input == null || input.isEmpty() || input.length() > SSB_MAX_NAME_LENGTH) {
            return RenameCheck.INVALID;
        }
        String visible = ChatUtils.strip(ChatUtils.color(input));
        if (visible.isBlank() || visible.length() > maxNameLength(plugin)) {
            return RenameCheck.INVALID;
        }
        if (!key(input).equals(key(warp.getName())) && island.getWarp(input) != null) {
            return RenameCheck.EXISTS;
        }
        return RenameCheck.OK;
    }

    // ------------------------------------------------------------------ textes tapés par un joueur

    /**
     * Nom saisi dans une fenêtre ou dans le chat, déjà validé par {@link #checkRename}. Il repart dans la commande
     * /is editwarp du joueur : les filtres de texte du serveur le lisent, comme celui d'un /is setwarp, et peuvent le refuser.
     */
    public static void submitName(SHSSBWarpsGUI plugin, Player player, IslandWarp warp, String newName) {
        if (!retype(player, warp, "rename", newName)) {
            rename(plugin, player, warp, newName);
        }
    }

    /** Description saisie dans une fenêtre ou dans le chat, lignes déjà validées : même chemin que {@link #submitName}. */
    public static void submitDescription(SHSSBWarpsGUI plugin, Player player, IslandWarp warp, List<String> lines) {
        if (lines.isEmpty() || !retype(player, warp, "description", String.join("//", lines))) {
            applyDescription(plugin, player, warp, lines);
        }
    }

    /** Faux si le joueur n'est pas de l'île du warp : /is editwarp ne la vise pas, le staff la modifie directement. */
    private static boolean retype(Player player, IslandWarp warp, String option, String text) {
        Island own = islandOf(player.getUniqueId());
        if (own == null || !own.getUniqueId().equals(warp.getIsland().getUniqueId())) {
            return false;
        }
        player.chat("/is editwarp " + typed(warp.getName()) + " " + option + " " + typed(text));
        return true;
    }

    /** Le texte tel qu'un joueur peut le taper : le jeu déconnecte celui qui envoie un « § » ou un caractère de contrôle. */
    static String typed(String text) {
        StringBuilder typed = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            if (c == '§') {
                typed.append('&');
            } else if (c >= 32 && c != 127) {
                typed.append(c);
            }
        }
        return typed.toString();
    }

    /** Warp de l'île dont le nom s'écrit ainsi dans une commande, ou null. */
    public static IslandWarp find(Island island, String written) {
        IslandWarp warp = island.getWarp(written);
        if (warp != null) {
            return warp;
        }
        for (IslandWarp other : island.getIslandWarps().values()) {
            if (key(typed(other.getName())).equals(key(written))) {
                return other;
            }
        }
        return null;
    }

    /**
     * Nombre de mots que prend le nom du warp au début de {@code args} : un nom peut avoir des espaces, et l'un peut être le
     * début de l'autre. C'est le plus long nom connu suivi d'une option, sinon le plus long nom connu, sinon 0.
     */
    public static int nameWords(String[] args, Predicate<String> known, Collection<String> options) {
        int longest = 0;
        int followed = 0;
        StringBuilder name = new StringBuilder();
        for (int words = 1; words <= args.length && name.length() <= SSB_MAX_NAME_LENGTH; words++) {
            name.append(words == 1 ? "" : " ").append(args[words - 1]);
            if (known.test(name.toString())) {
                longest = words;
                if (words < args.length && options.contains(args[words].toLowerCase(Locale.ROOT))) {
                    followed = words;
                }
            }
        }
        return followed > 0 ? followed : longest;
    }

    /** Renomme le warp (nom déjà validé par {@link #checkRename}) et le dit au joueur. */
    public static void rename(SHSSBWarpsGUI plugin, Player player, IslandWarp warp, String newName) {
        String oldName = warp.getName();
        rename(plugin, warp.getIsland(), warp, newName);
        ChatUtils.sendMessage(player, plugin.getConfigManager().msgWarpRenamed
            .replace("%old_warp_name%", oldName).replace("%new_warp_name%", newName));
    }

    /**
     * Un simple changement de majuscules garde la même clé : SuperiorSkyblock2 refuserait de renommer le warp vers un nom
     * qu'il porte déjà. Les visites et la mise en avant du warp suivent son nouveau nom.
     */
    private static void rename(SHSSBWarpsGUI plugin, Island island, IslandWarp warp, String newName) {
        String oldName = warp.getName();
        if (key(oldName).equals(key(newName))) {
            warp.setName(newName);
        } else {
            island.renameWarp(warp, newName);
        }
        UUID owner = ownerOf(island);
        if (owner != null) {
            plugin.getWarpCleanup().warpRenamed(owner, oldName, newName);
        }
    }

    public static int maxLoreLines(SHSSBWarpsGUI plugin) {
        return Math.max(1, plugin.getConfig().getInt("manage-warp-gui.max-lore-lines", 5));
    }

    /** Longueur maximale d'une ligne de description, codes couleur compris. */
    public static int maxLoreLineLength(SHSSBWarpsGUI plugin) {
        return Math.max(1, plugin.getConfig().getInt("dialogues.description.longueur-ligne-max", 256));
    }

    /**
     * Conversion d'une saisie en lignes de description, la même que dans le chat : « // » sépare deux lignes (un retour
     * à la ligne aussi, dans un champ multiligne) et une ligne qui ne commence pas par un code couleur est grise (&amp;7).
     * Les retours à la ligne en fin de texte sont ignorés ; un texte vide donne une description vide.
     */
    public static List<String> toLoreLines(String input) {
        List<String> lines = new ArrayList<>();
        String text = input.replace("\r\n", "\n").replace('\r', '\n');
        if (text.isBlank()) {
            return lines;
        }
        while (text.endsWith("\n")) {
            text = text.substring(0, text.length() - 1);
        }
        for (String segment : text.split("\n", -1)) {
            for (String line : segment.split("//")) {
                lines.add(line.startsWith("&") ? line : "&7" + line);
            }
        }
        return lines;
    }

    /**
     * Enregistre la description (lore de l'icône) du warp, en gardant l'icône actuelle, ou un papier si elle n'en a pas.
     * Une liste vide efface la description. Les lignes utilisent les codes &amp;.
     */
    public static void applyDescription(SHSSBWarpsGUI plugin, Player player, IslandWarp warp, List<String> lines) {
        ItemStack currentIcon = warp.getRawIcon();
        if (currentIcon == null || currentIcon.getType() == Material.AIR) {
            currentIcon = new ItemStack(Material.PAPER);
            ItemMeta tempMeta = currentIcon.getItemMeta();
            if (tempMeta != null) {
                tempMeta.displayName(ChatUtils.name(plugin.getConfigManager().text("placeholders.default-icon-name").replace("%warp_name%", warp.getName())));
                currentIcon.setItemMeta(tempMeta);
            }
        } else {
            currentIcon = WarpIcons.clean(currentIcon);
        }
        ItemMeta meta = currentIcon.getItemMeta();
        if (meta != null) {
            if (lines.isEmpty()) {
                meta.lore(null);
            } else {
                meta.lore(ChatUtils.components(lines));
            }
            currentIcon.setItemMeta(meta);
            warp.setIcon(currentIcon);

            String messageToSend = plugin.getConfigManager().msgWarpDescSet.replace("%warp_name%", warp.getName());
            ChatUtils.sendMessage(player, messageToSend);
        }
    }

    /** Nom de la catégorie du warp, avec ses couleurs ; vide si config.yml n'en a aucune. */
    public static String categoryName(SHSSBWarpsGUI plugin, UUID owner, IslandWarp warp) {
        WarpCategory category = plugin.getWarpCategories().of(owner, warp);
        return category == null ? "" : category.name();
    }

    /** Range le warp dans cette catégorie (warp et droit déjà vérifiés par {@link #resolveForEdit}) et le dit au joueur. */
    public static void setCategory(SHSSBWarpsGUI plugin, Player player, IslandWarp warp, WarpCategory category) {
        UUID owner = ownerOf(warp.getIsland());
        if (owner == null) {
            return;
        }
        plugin.getWarpCategories().set(owner, warp.getName(), category);
        ConfigManager cfgMgr = plugin.getConfigManager();
        ChatUtils.sendMessage(player, cfgMgr.text("manage-warp-messages.category-set")
            .replace("%category%", category.name()).replace("%warp_name%", warp.getName()));
        cfgMgr.play(player, "validation");
    }

    /**
     * L'objet en main devient l'icône du warp (bouton du menu et /is editwarp ... confirmicon) : son aspect seulement
     * (sans sa description ni son contenu), la description du warp est gardée. Dit le résultat au joueur.
     *
     * @return false si le joueur n'a rien en main
     */
    public static boolean setIconFromHand(SHSSBWarpsGUI plugin, Player player, IslandWarp warp) {
        ConfigManager cfgMgr = plugin.getConfigManager();
        ItemStack itemInHand = player.getInventory().getItemInMainHand();
        if (itemInHand.getType() == Material.AIR) {
            ChatUtils.sendMessage(player, cfgMgr.text("messages.icon-empty-hand"));
            return false;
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
        return true;
    }

    // ------------------------------------------------------------------ îles et chefs d'île

    /** Joueur connu de SuperiorSkyblock2, ou null ; ne crée jamais de joueur. */
    public static SuperiorPlayer known(UUID player) {
        return SuperiorSkyblockAPI.getPlayers().getPlayersContainer().getSuperiorPlayer(player);
    }

    /** Chef de l'île, ou null. */
    public static UUID ownerOf(Island island) {
        SuperiorPlayer owner = island.getOwner();
        return owner == null ? null : owner.getUniqueId();
    }

    /** Île de ce joueur (qu'il en soit le chef ou un membre), ou null. */
    public static Island islandOf(UUID player) {
        SuperiorPlayer superiorPlayer = known(player);
        return superiorPlayer == null ? null : superiorPlayer.getIsland();
    }

    /** Île dont ce joueur est le chef, ou null. */
    public static Island ownedIsland(UUID owner) {
        Island island = islandOf(owner);
        return island != null && owner.equals(ownerOf(island)) ? island : null;
    }

    /**
     * Vrai si le joueur est le chef d'une île qui a au moins un warp public : c'est la règle de la liste des warps, celle
     * d'un favori encore valable.
     */
    public static boolean hasPublicWarps(UUID owner) {
        Island island = ownedIsland(owner);
        if (island == null) {
            return false;
        }
        for (IslandWarp warp : island.getIslandWarps().values()) {
            if (!warp.hasPrivateFlag()) {
                return true;
            }
        }
        return false;
    }

    /** Vrai si l'île dont ce joueur est le chef a un warp de ce nom (majuscules indifférentes). */
    public static boolean warpExists(UUID owner, String warpName) {
        Island island = ownedIsland(owner);
        return island != null && island.getWarp(warpName) != null;
    }

    /**
     * Le joueur voit les warps privés de cette île : il en est membre (comme dans SuperiorSkyblock2), ou il gère les
     * warps des autres.
     */
    public static boolean seesPrivate(Player viewer, Island island) {
        if (viewer.hasPermission("shssbwarpsgui.admin.editothers")) {
            return true;
        }
        SuperiorPlayer superiorPlayer = known(viewer.getUniqueId());
        return superiorPlayer != null && island.isMember(superiorPlayer);
    }

    /**
     * Le joueur entre sur cette île même verrouillée : il en est membre, ou son rang (ami, coop) a le droit d'entrer sur une
     * île fermée, comme le veut SuperiorSkyblock2.
     */
    public static boolean entersLocked(SuperiorPlayer visitor, Island island) {
        return island.isMember(visitor) || island.hasPermission(visitor, IslandPrivilege.getByName("CLOSE_BYPASS"));
    }

    /** Warps de l'île que le joueur peut voir : tous s'il voit les warps privés, les warps publics sinon. */
    public static List<IslandWarp> visibleWarps(Player viewer, Island island) {
        List<IslandWarp> warps = new ArrayList<>(island.getIslandWarps().values());
        if (!seesPrivate(viewer, island)) {
            warps.removeIf(IslandWarp::hasPrivateFlag);
        }
        return warps;
    }

    /** Le joueur est de cette île, ou il a la permission du staff. */
    public static boolean belongs(Player player, Island island) {
        if (player.hasPermission("shssbwarpsgui.admin.editothers")) {
            return true;
        }
        Island own = islandOf(player.getUniqueId());
        return own != null && own.getUniqueId().equals(island.getUniqueId());
    }

    /** Le joueur est de cette île et son rang y a ce droit, ou il a la permission du staff. */
    public static boolean canManage(Player player, Island island, Right right) {
        if (player.hasPermission("shssbwarpsgui.admin.editothers")) {
            return true;
        }
        SuperiorPlayer superiorPlayer = known(player.getUniqueId());
        return superiorPlayer != null && belongs(player, island)
            && island.hasPermission(superiorPlayer, IslandPrivilege.getByName(right.privilege));
    }

    /** Comme {@link #canManage} ; un joueur de l'île à qui il manque ce droit lit quel rang il faut. */
    public static boolean checkRight(SHSSBWarpsGUI plugin, Player player, Island island, Right right) {
        if (canManage(player, island, right)) {
            return true;
        }
        String role = island.getRequiredPlayerRole(IslandPrivilege.getByName(right.privilege)).getDisplayName();
        ChatUtils.sendMessage(player, plugin.getConfigManager().text(right.refusal).replace("%role%", role));
        return false;
    }

    /**
     * Revérifie, au moment d'agir, que le warp existe toujours sur son île, que le joueur en est encore membre et que son
     * rang a ce droit. Dit pourquoi au joueur et renvoie null sinon ; renvoie le warp à jour sinon.
     *
     * @param right droit demandé, ou null si être de l'île suffit
     */
    public static IslandWarp resolveForEdit(SHSSBWarpsGUI plugin, Player player, IslandWarp warp, Right right) {
        ConfigManager cfgMgr = plugin.getConfigManager();
        Island island = warp.getIsland();
        if (island == null) {
            ChatUtils.sendMessage(player, cfgMgr.msgIslandNotFound);
            return null;
        }
        IslandWarp current = island.getWarp(warp.getName());
        if (current == null) {
            ChatUtils.sendMessage(player, cfgMgr.msgWarpNotFound.replace("%warp_name%", warp.getName()));
            return null;
        }
        if (!belongs(player, island)) {
            ChatUtils.sendMessage(player, cfgMgr.msgNotYourWarp.replace("%warp_name%", warp.getName()));
            return null;
        }
        return right == null || checkRight(plugin, player, island, right) ? current : null;
    }
}

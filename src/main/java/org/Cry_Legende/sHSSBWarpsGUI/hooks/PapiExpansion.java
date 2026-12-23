package org.Cry_Legende.sHSSBWarpsGUI.hooks;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.bukkit.OfflinePlayer;

/**
 * Placeholder %shssbwarpsgui_absence% : les îles en favori qui ont ouvert un nouveau warp pendant l'absence du joueur, en une
 * ligne courte, vide s'il n'y en a pas. Tout se lit en mémoire. Seule classe qui déclare des placeholders : jamais chargée sans
 * PlaceholderAPI.
 */
public final class PapiExpansion extends PlaceholderExpansion {

    private final SHSSBWarpsGUI plugin;

    private PapiExpansion(SHSSBWarpsGUI plugin) {
        this.plugin = plugin;
    }

    /**
     * Déclare les placeholders.
     *
     * @return ce qui les retire (à l'arrêt du plugin)
     */
    public static Runnable enable(SHSSBWarpsGUI plugin) {
        PapiExpansion expansion = new PapiExpansion(plugin);
        expansion.register();
        return expansion::unregister;
    }

    @Override
    public String getIdentifier() {
        return "shssbwarpsgui";
    }

    @Override
    public String getAuthor() {
        return "Cry_Legende";
    }

    @Override
    public String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (!params.equalsIgnoreCase("absence")) {
            return null;
        }
        return player == null ? "" : plugin.getNewWarps().absence(player.getUniqueId());
    }
}

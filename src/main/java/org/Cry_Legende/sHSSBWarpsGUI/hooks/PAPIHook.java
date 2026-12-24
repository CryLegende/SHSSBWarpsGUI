package org.Cry_Legende.sHSSBWarpsGUI.hooks;

import me.clip.placeholderapi.PlaceholderAPI;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.bukkit.OfflinePlayer;

public class PAPIHook {

    private final boolean papiEnabled;

    public PAPIHook() {
        this.papiEnabled = SHSSBWarpsGUI.getInstance().getServer().getPluginManager().getPlugin("PlaceholderAPI") != null;
    }

    public String setPlaceholders(OfflinePlayer player, String text) {
        if (papiEnabled && text != null) {
            return PlaceholderAPI.setPlaceholders(player, text);
        }
        return text;
    }

    public boolean isEnabled() {
        return papiEnabled;
    }
}

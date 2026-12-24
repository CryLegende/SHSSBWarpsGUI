package org.Cry_Legende.sHSSBWarpsGUI.config;

import java.util.List;
import java.util.Locale;

public class ItemConfig {
    public final String materialString;
    public final String nameTemplate;
    public final List<String> loreTemplate;
    public final String action;
    public final String command;
    public final int customModelData;
    public final boolean glow;
    public final SoundConfig clickSound;

    public ItemConfig(String materialString, String nameTemplate, List<String> loreTemplate, String action, String command,
                      int customModelData, boolean glow, SoundConfig clickSound) {
        this.materialString = (materialString == null || materialString.isEmpty()) ? "STONE" : materialString;
        this.nameTemplate = nameTemplate;
        this.loreTemplate = loreTemplate;
        this.action = (action == null || action.isEmpty()) ? "NONE" : action.toUpperCase(Locale.ROOT);
        this.command = command;
        this.customModelData = customModelData;
        this.glow = glow;
        this.clickSound = clickSound;
    }
}

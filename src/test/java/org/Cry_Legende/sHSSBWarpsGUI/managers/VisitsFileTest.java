package org.Cry_Legende.sHSSBWarpsGUI.managers;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VisitsFileTest {

    private static final String OWNER = "ccc2729a-7517-3c37-884b-d27c45257c62";

    @Test
    void dottedWarpNameKeepsItsCounter() throws InvalidConfigurationException {
        // un point dans le nom d'un warp était lu comme un sous-chemin : « spawn.v2: 12 » devenait « spawn: v2: 12 »
        YamlConfiguration broken = new YamlConfiguration();
        broken.createSection("visits").createSection(OWNER).set("spawn.v2", 12);
        YamlConfiguration brokenReread = new YamlConfiguration();
        brokenReread.loadFromString(broken.saveToString());
        assertEquals(0, brokenReread.getConfigurationSection("visits." + OWNER).getInt("spawn"));

        YamlConfiguration out = WarpVisitManager.visitsYaml();
        ConfigurationSection warps = out.createSection("visits").createSection(OWNER);
        warps.set("spawn.v2", 12);
        warps.set("shop", 3);
        YamlConfiguration in = WarpVisitManager.visitsYaml();
        in.loadFromString(out.saveToString());
        ConfigurationSection read = in.getConfigurationSection("visits").getConfigurationSection(OWNER);
        assertEquals(Set.of("spawn.v2", "shop"), read.getKeys(false));
        assertEquals(12, read.getInt("spawn.v2"));
        assertEquals(3, read.getInt("shop"));
    }

    @Test
    void existingFileReadsTheSame() throws InvalidConfigurationException {
        // extrait de warp_visits.yml de production
        String prod = "visits:\n  " + OWNER + ":\n    shop abime: 454\n    nether: 160\n    '[farm]': 173\n    nouveau warp: 321\n";
        YamlConfiguration in = WarpVisitManager.visitsYaml();
        in.loadFromString(prod);
        ConfigurationSection read = in.getConfigurationSection("visits").getConfigurationSection(OWNER);
        assertEquals(Set.of("shop abime", "nether", "[farm]", "nouveau warp"), read.getKeys(false));
        assertEquals(454, read.getInt("shop abime"));
        assertEquals(173, read.getInt("[farm]"));
    }
}

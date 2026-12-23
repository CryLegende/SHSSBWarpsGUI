package org.Cry_Legende.sHSSBWarpsGUI.managers;

import org.Cry_Legende.sHSSBWarpsGUI.config.WarpCategory;
import org.Cry_Legende.sHSSBWarpsGUI.utils.ChatUtils;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpSearch;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Les mots du config.yml du jar, sur de vrais noms de warps. */
class WarpCategoriesTest {

    private static List<WarpCategory> categories() {
        InputStream in = WarpCategoriesTest.class.getResourceAsStream("/config.yml");
        assertNotNull(in);
        ConfigurationSection list = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8))
            .getConfigurationSection("warp-categories.list");
        List<WarpCategory> categories = new ArrayList<>();
        for (String id : list.getKeys(false)) {
            ConfigurationSection section = list.getConfigurationSection(id);
            categories.add(new WarpCategory(id, section.getString("name"), section.getString("icon"), section.getStringList("lore"),
                section.getStringList("words").stream().map(WarpSearch::fold).toList()));
        }
        return categories;
    }

    private static String guess(String warp) {
        WarpCategory category = WarpCategories.guess(categories(), ChatUtils.plain(warp));
        return category == null ? null : category.id();
    }

    @Test
    void realWarpNames() {
        for (String shop : List.of("shop", "Shopping", "&4shop &cdes &4enfers", "&3sh&bop", "shoprevente", "bloopyshop", "shop/spawners",
            "Boutique", "MAGASIN", "bazar_de_terry", "achat-block-d'os!", "vente d'xp", "&4 shop + mob")) {
            assertEquals("shop", guess(shop), shop);
        }
        for (String farm : List.of("spawner libre", "Spawners!", "pêche", "péche", "mob", "[farm]", "farmamob", "cactus-à-gogo", "bois",
            "araignées", "champi", "Arbres", "xp")) {
            assertEquals("ferme", guess(farm), farm);
        }
        for (String casino : List.of("casino", "&elucky blocks", "game", "Jeux")) {
            assertEquals("casino", guess(casino), casino);
        }
        for (String decor : List.of("ville", "la-ville", "Village", "décoration", "build", "castle", "zoo", "plage")) {
            assertEquals("decor", guess(decor), decor);
        }
        for (String other : List.of("a", "1", "monfleur", "&kback", "nouveau warp", "ile", "spawn", "expert", "jeudi", "", "???")) {
            assertEquals(null, guess(other), other);
        }
    }
}

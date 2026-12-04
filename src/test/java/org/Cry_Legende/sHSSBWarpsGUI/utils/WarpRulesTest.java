package org.Cry_Legende.sHSSBWarpsGUI.utils;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class WarpRulesTest {

    @Test
    void sameKeyIgnoresCase() {
        assertEquals(WarpRules.key("Shop"), WarpRules.key("sHOP"));
        assertNotEquals(WarpRules.key("Shop"), WarpRules.key("Shop2"));
    }

    @Test
    void descriptionLines() {
        assertEquals(List.of("&7Bienvenue", "&aau shop"), WarpRules.toLoreLines("Bienvenue//&aau shop"));
        assertEquals(List.of("&7ligne 1", "&7ligne 2"), WarpRules.toLoreLines("ligne 1\r\nligne 2\n\n"));
        assertEquals(List.of(), WarpRules.toLoreLines("   "));
    }
}

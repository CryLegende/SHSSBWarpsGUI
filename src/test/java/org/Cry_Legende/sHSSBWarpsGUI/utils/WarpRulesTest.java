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

    /** Une description saisie dans une fenêtre et renvoyée dans la commande donne les mêmes lignes, vides comprises. */
    @Test
    void descriptionSentThroughCommand() {
        for (String typed : List.of("Bienvenue\n&aau shop", "un\n\ntrois", "\ndeux", "  espaces  gardés \nfin", "a//b\nc")) {
            List<String> lines = WarpRules.toLoreLines(typed);
            assertEquals(lines, WarpRules.toLoreLines(WarpRules.typed(String.join("//", lines))), typed);
        }
    }

    /** Un « § » ou un caractère de contrôle dans une commande ferait déconnecter le joueur. */
    @Test
    void typedTextNeverKicks() {
        assertEquals("&aShop & Cie", WarpRules.typed("§aShop & \u0007Cie\n\u007f"));
    }

    private static int words(String command, String... warps) {
        return WarpRules.nameWords(command.split(" "), name -> List.of(warps).contains(name), List.of("rename", "description"));
    }

    /** Un nom de warp peut avoir des espaces, contenir le mot d'une option ou commencer comme un autre. */
    @Test
    void warpNameInCommand() {
        assertEquals(1, words("shop rename Ma ferme", "shop"));
        assertEquals(2, words("Ma ferme rename shop", "Ma ferme", "shop"));
        assertEquals(2, words("Ma ferme rename x", "Ma", "Ma ferme"));
        assertEquals(1, words("Ma rename ferme", "Ma", "Ma ferme"));
        assertEquals(3, words("a rename b rename c", "a", "a rename b"));
        assertEquals(1, words("a rename b c", "a", "a rename b"));
        assertEquals(1, words("shop inconnu", "shop"));
        assertEquals(2, words("Ma ferme", "Ma ferme"));
        assertEquals(0, words("absent rename x", "shop"));
    }
}

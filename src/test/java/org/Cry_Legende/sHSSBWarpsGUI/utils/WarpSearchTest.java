package org.Cry_Legende.sHSSBWarpsGUI.utils;

import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpSearch.Entry;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpSearch.Field;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpSearch.Hit;
import org.Cry_Legende.sHSSBWarpsGUI.utils.WarpSearch.WarpText;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WarpSearchTest {

    private static final WarpSearch SEARCH = new WarpSearch(4, 7);

    private static WarpText warp(String name, String description) {
        return new WarpText(name, name, description);
    }

    private static final List<Entry<String>> ILES = List.of(
        new Entry<>("luchu", "Luchu_u", List.of("Kruvasan", ".BedrockGuy"), "", List.of(warp("Shop", "Spawners et cactus pas chers"))),
        new Entry<>("cry", "Cry_Legende", List.of(), "Île d'Élysée", List.of(warp("Pêche", ""), warp("Shop/Spawners", ""))),
        new Entry<>("shopeur", "Shopeur12", List.of("Lapin"), "", List.of(warp("Ville", "Venez voir les châteaux"))),
        new Entry<>("vide", "Zorro", List.of("Cryptide"), "", List.of(warp("a", ""))));

    /** Comme le menu : sans faute d'abord, sinon à une ou deux fautes près. */
    private static List<String> values(String typed) {
        List<Hit<String>> hits = SEARCH.find(typed, ILES);
        return (hits.isEmpty() ? SEARCH.findNear(typed, ILES) : hits).stream().map(Hit::value).toList();
    }

    @Test
    void pseudoWithoutCaseSignsOrAccents() {
        for (String typed : List.of("Cry_Legende", "crylegende", "CRY LEGENDE", "cry_légende", "  crylegende ")) {
            Hit<String> best = SEARCH.find(typed, ILES).get(0);
            assertEquals("cry", best.value(), typed);
            assertTrue(best.exactPlayer(), typed);
        }
    }

    @Test
    void startThenPart() {
        // « cry » commence deux pseudos : le chef passe avant le membre
        assertEquals(List.of("cry", "vide"), values("cry"));
        assertEquals(List.of("cry"), values("legende"));
        assertFalse(SEARCH.find("legende", ILES).get(0).exactPlayer());
    }

    @Test
    void memberAndBedrockPlayer() {
        Hit<String> member = SEARCH.find("kruvasan", ILES).get(0);
        assertEquals("luchu", member.value());
        assertEquals(Field.MEMBER, member.field());
        assertEquals("Kruvasan", member.text());
        assertTrue(member.exactPlayer());
        assertEquals(".BedrockGuy", SEARCH.find("BedrockGuy", ILES).get(0).text());
        assertEquals(".BedrockGuy", SEARCH.find(".bedrockguy", ILES).get(0).text());
    }

    @Test
    void playersBeforeWarps() {
        List<Hit<String>> hits = SEARCH.find("shop", ILES);
        assertEquals(List.of("shopeur", "luchu", "cry"), hits.stream().map(Hit::value).toList());
        assertEquals(Field.OWNER, hits.get(0).field());
        assertEquals(List.of("Shop"), hits.get(1).warps());
        assertEquals(List.of("Shop/Spawners"), hits.get(2).warps());
    }

    @Test
    void warpDescriptionAndIslandName() {
        assertEquals(List.of("cry"), values("peche"));
        assertEquals(List.of("luchu"), values("cactus"));
        assertEquals(Field.DESCRIPTION, SEARCH.find("cactus", ILES).get(0).field());
        // chaque mot tapé doit être là, dans le nom ou la description
        assertEquals(List.of("luchu"), values("shop cactus"));
        assertEquals(List.of("shopeur"), values("chateau"));
        assertEquals(Field.ISLAND, SEARCH.find("elysee", ILES).get(0).field());
    }

    @Test
    void typosOnlyWhenNothingMatches() {
        assertEquals(List.of("luchu"), values("lucuh"));      // deux lettres inversées
        assertEquals(List.of("luchu"), values("luchuuu"));    // une lettre en trop, le signe ne compte pas
        assertEquals(List.of("luchu"), values("kruvassen"));  // deux fautes sur un membre
        assertEquals(List.of("cry"), values("kry_legende"));  // la première lettre aussi
        assertEquals(List.of("shopeur"), values("vile"));     // un nom de warp
        // trop court pour une faute, ou trop loin
        assertEquals(List.of(), values("lix"));
        assertEquals(List.of(), values("introuvable"));
        // un vrai résultat n'est jamais accompagné d'à-peu-près
        assertEquals(List.of("vide"), values("zorro"));
        assertEquals(0, SEARCH.find("cry", ILES).get(0).typos());
    }

    @Test
    void emptyOrSignsOnly() {
        assertEquals(List.of(), values(""));
        assertEquals(List.of(), values("  _!? "));
        assertEquals("", WarpSearch.fold("...") );
        assertEquals("creme brulee 2", WarpSearch.fold("Crème-Brûlée  #2"));
    }

    @Test
    void damerauLevenshteinAgainstAStart() {
        assertEquals(0, WarpSearch.typos("abc", "abcdef", 1));
        assertEquals(1, WarpSearch.typos("acb", "abcdef", 1));
        assertEquals(1, WarpSearch.typos("abxc", "abcdef", 1));
        assertEquals(1, WarpSearch.typos("abd", "abcdef", 1));
        assertEquals(Integer.MAX_VALUE, WarpSearch.typos("xyz", "abcdef", 1));
    }
}

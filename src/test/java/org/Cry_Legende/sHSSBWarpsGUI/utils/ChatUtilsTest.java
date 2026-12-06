package org.Cry_Legende.sHSSBWarpsGUI.utils;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ChatUtilsTest {

    @SuppressWarnings("deprecation")
    private static String bukkitColor(String text) {
        return org.bukkit.ChatColor.translateAlternateColorCodes('&', text);
    }

    @SuppressWarnings("deprecation")
    private static String bukkitStrip(String text) {
        return org.bukkit.ChatColor.stripColor(text);
    }

    @Test
    void colorMatchesBukkitOnKnownCases() {
        for (String text : List.of("", "&", "&&a", "&a", "&A", "&k&l&m&n&o&r", "a&", "&zx", "&x&1&2&3&4&5&6Texte", "%warp_name% &7(&e3&7)",
            "§a déjà converti", "&&&a&&", "&#123456", "&gtest")) {
            assertEquals(bukkitColor(text), ChatUtils.color(text), text);
        }
    }

    @Test
    void colorMatchesBukkitOnRandomText() {
        Random random = new Random(42);
        String alphabet = "&&&§abcdefxkKlLmMnNoOrR0123459zZ _%#";
        for (int round = 0; round < 5_000; round++) {
            StringBuilder text = new StringBuilder();
            int length = random.nextInt(24);
            for (int i = 0; i < length; i++) {
                text.append(alphabet.charAt(random.nextInt(alphabet.length())));
            }
            String value = text.toString();
            assertEquals(bukkitColor(value), ChatUtils.color(value), value);
            assertEquals(bukkitStrip(bukkitColor(value)), ChatUtils.strip(ChatUtils.color(value)), value);
        }
    }

    @Test
    void stripKeepsPlainTextAndNull() {
        assertEquals("Mon warp", ChatUtils.strip(ChatUtils.color("&a&lMon &r&7warp")));
        assertEquals("", ChatUtils.strip(ChatUtils.color("&x&1&2&3&4&5&6")));
        assertNull(ChatUtils.strip(null));
        assertNull(ChatUtils.color((String) null));
    }

    @Test
    void colorListKeepsOrder() {
        assertEquals(List.of("§aun", "deux"), ChatUtils.color(List.of("&aun", "deux")));
    }

    @Test
    void componentReadsColorsAndDecorations() {
        Component component = ChatUtils.component("&c&lAlerte");
        // la couleur remet les styles à zéro, le gras vient après : un seul enfant rouge et gras
        String plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(component);
        assertEquals("Alerte", plain);
        assertEquals("§c§lAlerte", ChatUtils.legacy(component));
        assertEquals("", net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(ChatUtils.component("")));
        assertEquals("", net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(ChatUtils.component(null)));
    }

    @Test
    void hexColorsInBungeeFormatAreKept() {
        Component component = ChatUtils.component("&x&f&f&0&0&0&0Rouge");
        TextComponent text = firstText(component);
        assertEquals(TextColor.fromHexString("#ff0000"), text.color());
        assertEquals("Rouge", text.content());
        // et se relisent pareil
        assertEquals("§x§f§f§0§0§0§0Rouge", ChatUtils.legacy(component));
    }

    @Test
    void italicFollowsBukkitLegacyTexts() {
        // Bukkit (setDisplayName / setLore en texte) : droit à partir du premier code de couleur ou « &r », italique du
        // client (NOT_SET) avant lui ; « &o » remet l'italique là où il est écrit
        assertEquals(List.of("Texte doré=false"), italics(ChatUtils.component("&6Texte doré")));
        assertEquals(List.of("Rouge=false", "Bleu=false"), italics(ChatUtils.component("&cRouge&9Bleu")));
        assertEquals(List.of("Remis=false"), italics(ChatUtils.component("&rRemis")));
        assertEquals(List.of("Hex=false"), italics(ChatUtils.component("&x&f&f&0&0&0&0Hex")));
        assertEquals(List.of("Texte simple=not_set"), italics(ChatUtils.component("Texte simple")));
        assertEquals(List.of("Gras=not_set"), italics(ChatUtils.component("&lGras")));
        assertEquals(List.of("Gras =not_set", "doré=false"), italics(ChatUtils.component("&lGras &6doré")));
        assertEquals(List.of("droit =not_set", " penché=true"), italics(ChatUtils.component("droit &o penché")));
        assertEquals(List.of("Couleur=false", "penché=true"), italics(ChatUtils.component("&7Couleur&openché")));
        assertEquals(List.of("& co=not_set"), italics(ChatUtils.component("& co")));
    }

    @Test
    void emptyNameGivesNoName() {
        // setDisplayName("") ne posait aucun nom : le nom du jeu restait affiché
        assertNull(ChatUtils.name(""));
        assertNull(ChatUtils.name(null));
        // « &r » (cadres des menus) reste un nom posé, vide à l'écran
        assertEquals("", net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(ChatUtils.name("&r")));
        assertEquals(" ", net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(ChatUtils.name(" ")));
    }

    /** Textes visibles du composant avec leur italique effectif (hérité des parents), dans l'ordre d'affichage. */
    private static List<String> italics(Component component) {
        List<String> out = new java.util.ArrayList<>();
        collect(component, TextDecoration.State.NOT_SET, out);
        return out;
    }

    private static void collect(Component component, TextDecoration.State inherited, List<String> out) {
        TextDecoration.State own = component.decoration(TextDecoration.ITALIC);
        TextDecoration.State state = own == TextDecoration.State.NOT_SET ? inherited : own;
        if (component instanceof TextComponent text && !text.content().isEmpty()) {
            out.add(text.content() + "=" + state.name().toLowerCase(java.util.Locale.ROOT));
        }
        for (Component child : component.children()) {
            collect(child, state, out);
        }
    }

    private static TextComponent firstText(Component component) {
        if (component instanceof TextComponent text && !text.content().isEmpty()) {
            return text;
        }
        for (Component child : component.children()) {
            TextComponent found = firstText(child);
            if (found != null) {
                return found;
            }
        }
        return null;
    }
}

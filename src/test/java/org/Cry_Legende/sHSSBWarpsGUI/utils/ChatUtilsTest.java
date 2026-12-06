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
    void textIsNotItalicUnlessAskedTo() {
        // le client met en italique un nom ou une description d'objet qui n'en dit rien
        assertEquals(TextDecoration.State.FALSE, ChatUtils.component("Texte simple").decoration(TextDecoration.ITALIC));
        assertEquals(TextDecoration.State.FALSE, ChatUtils.component("&6Texte doré").decoration(TextDecoration.ITALIC));
        assertEquals(TextDecoration.State.FALSE, ChatUtils.component("").decoration(TextDecoration.ITALIC));
        // « &o » le demande à l'endroit voulu seulement
        Component partial = ChatUtils.component("droit &o penché");
        assertEquals(TextDecoration.State.FALSE, partial.decoration(TextDecoration.ITALIC));
        assertEquals(TextDecoration.State.TRUE, partial.children().get(0).decoration(TextDecoration.ITALIC));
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

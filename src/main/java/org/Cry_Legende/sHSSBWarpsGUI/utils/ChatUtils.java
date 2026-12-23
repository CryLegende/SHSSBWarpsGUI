package org.Cry_Legende.sHSSBWarpsGUI.utils;

import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.Cry_Legende.sHSSBWarpsGUI.SHSSBWarpsGUI;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ChatUtils {

    private static final char SECTION = '§';
    /** Caractères qui suivent un « & » ou un « § » pour former un code de couleur ou de style (hexadécimal « &x » compris). */
    private static final String CODES = "0123456789AaBbCcDdEeFfKkLlMmNnOoRrXx";
    private static final Pattern COMMAND = Pattern.compile("\\[(/[^\\[\\]]+)]");
    private static final Pattern STRIP = Pattern.compile("(?i)" + SECTION + "[0-9A-FK-ORX]");
    // « §x§r§r§g§g§b§b » (hexadécimal écrit « &x&r&r&g&g&b&b ») est lu comme une couleur
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
        .character(SECTION).hexColors().useUnusualXRepeatedCharacterHexFormat().build();

    /** Remplace les codes « &amp;x » par des codes « §x » (les « &amp; » qui ne précèdent pas un code restent tels quels). */
    public static String color(String message) {
        if (message == null || message.indexOf('&') < 0) {
            return message;
        }
        char[] chars = message.toCharArray();
        for (int i = 0; i < chars.length - 1; i++) {
            if (chars[i] == '&' && CODES.indexOf(chars[i + 1]) > -1) {
                chars[i] = SECTION;
                chars[i + 1] = Character.toLowerCase(chars[i + 1]);
            }
        }
        return new String(chars);
    }

    public static List<String> color(List<String> messages) {
        List<String> colored = new ArrayList<>(messages.size());
        for (String message : messages) {
            colored.add(color(message));
        }
        return colored;
    }

    /** Texte sans ses codes de couleur ni de style (« § »). */
    public static String strip(String text) {
        return text == null ? null : STRIP.matcher(text).replaceAll("");
    }

    /** Texte écrit par un joueur, sans ses codes « &amp; » ni « § ». */
    public static String plain(String text) {
        return text == null ? "" : strip(color(text));
    }

    /**
     * Texte écrit par un joueur, à mettre dans un message de {@link #sendClickable} : ses crochets deviennent des parenthèses, sinon un warp
     * nommé « [/is coop Pseudo] » ferait lancer cette commande à celui qui clique.
     */
    public static String unclickable(String text) {
        return text == null ? "" : text.replace('[', '(').replace(']', ')');
    }

    /** {@link #plain}, coupé à ce nombre de lettres et fini par « … » s'il est plus long. */
    public static String plain(String text, int maxLength) {
        String plain = plain(text).strip();
        int max = Math.max(1, maxLength);
        if (plain.codePointCount(0, plain.length()) <= max) {
            return plain;
        }
        return plain.substring(0, plain.offsetByCodePoints(0, max)).stripTrailing() + "…";
    }

    /**
     * Texte aux codes « &amp; » (ou « § ») en composant : nom d'objet, description, titre de menu. Rendu identique aux
     * anciens textes de Bukkit : à partir du premier code de couleur (ou « &amp;r »), le texte est droit sauf « &amp;o » ;
     * avant lui (texte sans couleur, ou qui commence par un style comme « &amp;l »), le client garde son italique par défaut
     * des noms et descriptions d'objets.
     */
    public static Component component(String text) {
        String colored = color(text == null ? "" : text);
        int start = firstColor(colored);
        if (start < 0) {
            return LEGACY.deserialize(colored);
        }
        Component upright = LEGACY.deserialize(colored.substring(start)).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
        return start == 0 ? upright : Component.text().append(LEGACY.deserialize(colored.substring(0, start)), upright).build();
    }

    /** Nom d'objet : un texte vide n'en donne aucun (le nom du jeu reste affiché), comme avant. */
    public static Component name(String text) {
        return text == null || text.isEmpty() ? null : component(text);
    }

    /** Position du premier code de couleur, « §r » ou « §x » (hexadécimal), ou -1. */
    private static int firstColor(String text) {
        for (int i = text.indexOf(SECTION); i >= 0 && i < text.length() - 1; i = text.indexOf(SECTION, i + 1)) {
            char code = Character.toLowerCase(text.charAt(i + 1));
            if ((code >= '0' && code <= '9') || (code >= 'a' && code <= 'f') || code == 'r' || code == 'x') {
                return i;
            }
        }
        return -1;
    }

    public static List<Component> components(List<String> texts) {
        List<Component> components = new ArrayList<>(texts.size());
        for (String text : texts) {
            components.add(component(text));
        }
        return components;
    }

    /** Composant d'un objet relu en texte à codes « § » (description d'une icône de warp à modifier ou à recopier). */
    public static String legacy(Component component) {
        return LEGACY.serialize(component);
    }

    public static String setPlaceholders(OfflinePlayer player, String text) {
        if (text == null) return null;
        if (SHSSBWarpsGUI.getInstance().getPapiHook() != null && Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            return PlaceholderAPI.setPlaceholders(player, text);
        }
        return text;
    }

    public static List<String> setPlaceholders(OfflinePlayer player, List<String> texts) {
        if (texts == null) return null;
        List<String> result = new ArrayList<>(texts.size());
        for (String line : texts) {
            result.add(setPlaceholders(player, line));
        }
        return result;
    }

    /**
     * Comme {@link #sendMessage} ; une commande écrite entre crochets, « [/is warps Pseudo] », se clique, avec ce texte au
     * passage de la souris.
     */
    public static void sendClickable(CommandSender sender, String message, String hover) {
        if (message == null || message.isEmpty()) return;
        Component text = LEGACY.deserialize(color(message));
        Matcher command = COMMAND.matcher(strip(color(message)));
        while (command.find()) {
            ClickEvent click = ClickEvent.runCommand(command.group(1));
            text = text.replaceText(TextReplacementConfig.builder().matchLiteral(command.group())
                .replacement(found -> hover == null || hover.isEmpty() ? found.clickEvent(click)
                    : found.clickEvent(click).hoverEvent(HoverEvent.showText(LEGACY.deserialize(color(hover))))).build());
        }
        sender.sendMessage(text);
    }

    /**
     * Envoie un message déjà complété (codes &amp;). Il ne passe pas par PlaceholderAPI : il contient souvent un nom de warp
     * ou un texte saisi par un joueur, qui ne doit jamais être lu comme un placeholder.
     */
    public static void sendMessage(CommandSender sender, String message) {
        if (message == null || message.isEmpty()) return;
        sender.sendMessage(color(message));
    }
}

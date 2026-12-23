package org.Cry_Legende.sHSSBWarpsGUI.utils;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/**
 * Recherche dans la liste des warps : un pseudo d'abord (chef d'île, puis membres), sinon le nom de l'île, le nom d'un warp ou
 * sa description.
 * <p>
 * Le texte tapé et les noms sont comparés sans majuscules, sans accents et sans signes : « crylegende » trouve
 * « Cry_Legende », « pseudo » trouve le joueur Bedrock « .Pseudo ». Un début ou un morceau de pseudo suffit. Quand rien ne
 * correspond, {@link #findNear} accepte une ou deux fautes selon la longueur du texte : lettre en trop, en moins, changée, ou
 * deux lettres inversées.
 * <p>
 * Ne touche ni au serveur ni à SuperiorSkyblock2 : s'utilise hors du fil principal, sur des textes déjà lus.
 */
public final class WarpSearch {

    /** Ce qui a fait trouver une île, du plus attendu au moins attendu. */
    public enum Field {OWNER, MEMBER, ISLAND, WARP, DESCRIPTION}

    /** Un warp : {@code id} son vrai nom, puis ce nom et sa description sans codes de couleur. */
    public record WarpText(String id, String name, String description) {
    }

    /** Une île de la liste et tous les textes qui peuvent la faire trouver ; {@code islandName} vide si elle n'en a pas. */
    public record Entry<T>(T value, String owner, List<String> members, String islandName, List<WarpText> warps) {
    }

    /**
     * Une île trouvée. {@code text} : le pseudo, le nom d'île ou le nom de warp qui correspond ; {@code warps} : les warps
     * (leur {@code id}) qui correspondent aussi ; {@code quality} : 0 exact, 1 début, 2 morceau ; {@code typos} : fautes acceptées.
     */
    public record Hit<T>(T value, Field field, String text, List<String> warps, int quality, int typos) {

        /** Le texte tapé est le pseudo entier de quelqu'un de cette île. */
        public boolean exactPlayer() {
            return typos == 0 && quality == EXACT && (field == Field.OWNER || field == Field.MEMBER);
        }
    }

    private static final int EXACT = 0;
    private static final int START = 1;
    private static final int PART = 2;
    private static final int NONE = 9;

    private final int oneTypoFrom;
    private final int twoTyposFrom;

    /**
     * @param oneTypoFrom  longueur du texte à partir de laquelle une faute est acceptée
     * @param twoTyposFrom longueur du texte à partir de laquelle deux fautes sont acceptées
     */
    public WarpSearch(int oneTypoFrom, int twoTyposFrom) {
        this.oneTypoFrom = Math.max(2, oneTypoFrom);
        this.twoTyposFrom = Math.max(this.oneTypoFrom, twoTyposFrom);
    }

    // ------------------------------------------------------------------ textes

    /** Minuscules sans accents ; tout ce qui n'est ni lettre ni chiffre devient une espace, espaces simples. */
    public static String fold(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String plain = Normalizer.normalize(text, Normalizer.Form.NFKD);
        StringBuilder out = new StringBuilder(plain.length());
        boolean space = false;
        for (int i = 0; i < plain.length(); i++) {
            char c = plain.charAt(i);
            int type = Character.getType(c);
            if (type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK || type == Character.COMBINING_SPACING_MARK) {
                continue;
            }
            if (!Character.isLetterOrDigit(c)) {
                space = true;
                continue;
            }
            if (space && !out.isEmpty()) {
                out.append(' ');
            }
            space = false;
            out.append(Character.toLowerCase(c));
        }
        return out.toString();
    }

    /** {@link #fold} sans aucune espace : un pseudo ou un nom se compare d'un bloc. */
    public static String joined(String text) {
        return fold(text).replace(" ", "");
    }

    // ------------------------------------------------------------------ recherche

    /**
     * Les îles qui correspondent, de la meilleure à la moins bonne : les pseudos d'abord, un nom entier avant un début, un début
     * avant un morceau, le chef avant un membre, puis l'ordre de la liste donnée. Une île n'y est qu'une fois.
     */
    public <T> List<Hit<T>> find(String typed, List<Entry<T>> entries) {
        String query = joined(typed);
        String[] words = fold(typed).split(" ");
        return query.isEmpty() ? List.of() : sorted(entries, entry -> match(entry, query, words));
    }

    /** Quand {@link #find} ne trouve rien : les îles qui correspondent à une ou deux fautes de frappe près, la plus proche d'abord. */
    public <T> List<Hit<T>> findNear(String typed, List<Entry<T>> entries) {
        String query = joined(typed);
        String[] words = fold(typed).split(" ");
        int allowed = typosAllowed(query.length());
        return allowed == 0 ? List.of() : sorted(entries, entry -> near(entry, query, words, allowed));
    }

    private static <T> List<Hit<T>> sorted(List<Entry<T>> entries, Function<Entry<T>, Hit<T>> match) {
        List<Hit<T>> hits = new ArrayList<>();
        for (Entry<T> entry : entries) {
            Hit<T> hit = match.apply(entry);
            if (hit != null) {
                hits.add(hit);
            }
        }
        // tri stable : à égalité, l'ordre de la liste (mis en avant, en ligne, les plus visités)
        hits.sort(Comparator.<Hit<T>>comparingInt(Hit::typos)
            .thenComparingInt(hit -> hit.field() == Field.OWNER || hit.field() == Field.MEMBER ? 0 : 1)
            .thenComparingInt(Hit::quality)
            .thenComparing(Hit::field));
        return hits;
    }

    int typosAllowed(int length) {
        return length >= twoTyposFrom ? 2 : length >= oneTypoFrom ? 1 : 0;
    }

    private static <T> Hit<T> match(Entry<T> entry, String query, String[] words) {
        List<String> warps = new ArrayList<>();
        int bestWarp = NONE;
        Field warpField = Field.WARP;
        String warpText = "";
        for (WarpText warp : entry.warps()) {
            int quality = quality(joined(warp.name()), query);
            Field field = Field.WARP;
            if (quality == NONE && !warp.description().isEmpty()
                && containsWords(fold(warp.name()) + " " + fold(warp.description()), words)) {
                quality = PART;
                field = Field.DESCRIPTION;
            }
            if (quality == NONE) {
                continue;
            }
            warps.add(warp.id());
            if (quality < bestWarp || quality == bestWarp && field.compareTo(warpField) < 0) {
                bestWarp = quality;
                warpField = field;
                warpText = warp.name();
            }
        }

        int best = quality(joined(entry.owner()), query);
        Field field = Field.OWNER;
        String text = entry.owner();
        for (String member : entry.members()) {
            int quality = quality(joined(member), query);
            if (quality < best) {
                best = quality;
                field = Field.MEMBER;
                text = member;
            }
        }
        if (best == NONE) {
            best = quality(joined(entry.islandName()), query);
            field = Field.ISLAND;
            text = entry.islandName();
        }
        if (best == NONE) {
            best = bestWarp;
            field = warpField;
            text = warpText;
        }
        return best == NONE ? null : new Hit<>(entry.value(), field, text, warps, best, 0);
    }

    /** Le texte entier, un début, un morceau (deux lettres au moins), ou {@link #NONE}. */
    private static int quality(String name, String query) {
        if (name.isEmpty()) {
            return NONE;
        }
        if (name.equals(query)) {
            return EXACT;
        }
        if (name.startsWith(query)) {
            return START;
        }
        return query.length() >= 2 && name.contains(query) ? PART : NONE;
    }

    /** Chaque mot tapé est le début d'un mot du texte. */
    private static boolean containsWords(String text, String[] words) {
        String spaced = " " + text;
        for (String word : words) {
            if (!spaced.contains(" " + word)) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ fautes de frappe

    private static <T> Hit<T> near(Entry<T> entry, String query, String[] words, int allowed) {
        int best = distance(entry.owner(), query, allowed);
        Field field = Field.OWNER;
        String text = entry.owner();
        for (String member : entry.members()) {
            int distance = distance(member, query, allowed);
            if (distance < best) {
                best = distance;
                field = Field.MEMBER;
                text = member;
            }
        }
        List<String> warps = new ArrayList<>();
        for (WarpText warp : entry.warps()) {
            String name = warp.name();
            int distance = distance(name, query, allowed);
            if (words.length == 1) {
                for (String word : fold(name).split(" ")) {
                    distance = Math.min(distance, distance(word, query, allowed));
                }
            }
            if (distance > allowed) {
                continue;
            }
            warps.add(warp.id());
            if (distance < best) {
                best = distance;
                field = Field.WARP;
                text = name;
            }
        }
        return best > allowed ? null : new Hit<>(entry.value(), field, text, warps, PART, best);
    }

    /** Fautes entre le texte tapé et ce nom, ou son début ; plus que {@code max} s'il est trop loin. */
    private static int distance(String name, String query, int max) {
        String folded = joined(name);
        // un nom plus court que le texte tapé, même avec les fautes, ne peut pas correspondre
        return folded.length() < query.length() - max ? Integer.MAX_VALUE : typos(query, folded, max);
    }

    /**
     * Distance de Damerau-Levenshtein (lettre en trop, en moins, changée, deux lettres inversées) entre {@code query} et le
     * meilleur début de {@code name}, le nom entier compris. Entier le plus grand au-delà de {@code max} : le calcul s'arrête
     * dès que toute une ligne le dépasse.
     */
    static int typos(String query, String name, int max) {
        int rows = query.length();
        int columns = Math.min(name.length(), rows + max);
        int[] beforeLast = new int[columns + 1];
        int[] last = new int[columns + 1];
        int[] row = new int[columns + 1];
        for (int j = 0; j <= columns; j++) {
            last[j] = j;
        }
        for (int i = 1; i <= rows; i++) {
            row[0] = i;
            int smallest = i;
            for (int j = 1; j <= columns; j++) {
                int cost = query.charAt(i - 1) == name.charAt(j - 1) ? 0 : 1;
                int value = Math.min(Math.min(last[j] + 1, row[j - 1] + 1), last[j - 1] + cost);
                if (i > 1 && j > 1 && query.charAt(i - 1) == name.charAt(j - 2) && query.charAt(i - 2) == name.charAt(j - 1)) {
                    value = Math.min(value, beforeLast[j - 2] + 1);
                }
                row[j] = value;
                smallest = Math.min(smallest, value);
            }
            if (smallest > max) {
                return Integer.MAX_VALUE;
            }
            int[] free = beforeLast;
            beforeLast = last;
            last = row;
            row = free;
        }
        int best = Integer.MAX_VALUE;
        for (int j = Math.max(0, rows - max); j <= columns; j++) {
            best = Math.min(best, last[j]);
        }
        return best <= max ? best : Integer.MAX_VALUE;
    }
}

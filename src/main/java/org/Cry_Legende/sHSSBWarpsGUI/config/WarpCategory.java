package org.Cry_Legende.sHSSBWarpsGUI.config;

import java.util.List;

/**
 * Catégorie de warps de config.yml (warp-categories). {@code words} : mots simples (minuscules, sans accents) qui y rangent un
 * warp que son chef n'a pas rangé lui-même.
 */
public record WarpCategory(String id, String name, String icon, List<String> lore, List<String> words) {

    /** Vrai si un mot de la catégorie est dans ce texte déjà simplifié : n'importe où à partir de 4 lettres, entier sinon. */
    public boolean matches(String foldedText) {
        String spaced = " " + foldedText + " ";
        for (String word : words) {
            if (word.length() >= 4 ? foldedText.contains(word) : spaced.contains(" " + word + " ")) {
                return true;
            }
        }
        return false;
    }
}

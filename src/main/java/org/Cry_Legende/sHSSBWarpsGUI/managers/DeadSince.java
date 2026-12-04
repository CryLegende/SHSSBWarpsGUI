package org.Cry_Legende.sHSSBWarpsGUI.managers;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Données vues mortes et heure de la première fois. Une donnée n'est retirée que vue morte deux fois, à au moins
 * {@code graceMillis} d'écart : un état passager (île pas encore chargée, tout juste créée sur un autre serveur) n'efface
 * rien. Utilisable depuis plusieurs fils.
 */
final class DeadSince {

    private final long graceMillis;
    private final Map<String, Long> firstSeen = new ConcurrentHashMap<>();

    DeadSince(long graceMillis) {
        this.graceMillis = graceMillis;
    }

    /** La donnée est vue morte maintenant : vrai si elle l'avait déjà été il y a au moins le délai (elle est alors oubliée). */
    boolean seenDead(String key, long now) {
        Long first = firstSeen.putIfAbsent(key, now);
        if (first == null || now - first < graceMillis) {
            return false;
        }
        firstSeen.remove(key);
        return true;
    }

    /** La donnée est vivante, ou vient d'être retirée autrement : plus rien à attendre. */
    void forget(String key) {
        firstSeen.remove(key);
    }

    /** Oublie ce qui a été vu mort une fois puis plus jamais examiné depuis {@code maxAgeMillis}. */
    void prune(long now, long maxAgeMillis) {
        firstSeen.values().removeIf(first -> now - first > maxAgeMillis);
    }

    void clear() {
        firstSeen.clear();
    }

    int size() {
        return firstSeen.size();
    }
}

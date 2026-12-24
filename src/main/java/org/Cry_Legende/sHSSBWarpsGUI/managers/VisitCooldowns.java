package org.Cry_Legende.sHSSBWarpsGUI.managers;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

/**
 * Délais avant qu'un même joueur compte à nouveau une visite du même warp. Utilisable depuis plusieurs fils : chaque joueur
 * a sa table, lue et écrite seulement sous le verrou de son entrée ({@code compute}), donc un délai posé ne se perd jamais
 * pendant que le nettoyage retire les tables vides.
 */
final class VisitCooldowns {

    private final Map<UUID, Map<String, Long>> expiries = new ConcurrentHashMap<>();

    /**
     * Vrai si la visite compte (aucun délai en cours pour ce joueur et ce warp) ; le délai démarre alors.
     */
    boolean tryStart(UUID visitor, String warpId, long now, long cooldownMillis) {
        boolean[] started = new boolean[1];
        expiries.compute(visitor, (id, warps) -> {
            Map<String, Long> table = warps == null ? new HashMap<>() : warps;
            Long expiry = table.get(warpId);
            if (expiry == null || now >= expiry) {
                table.put(warpId, now + cooldownMillis);
                started[0] = true;
            }
            return table;
        });
        return started[0];
    }

    /**
     * Des warps ont changé de nom ou de chef : leurs délais en cours suivent, sinon renommer un warp laisserait ses visiteurs
     * du jour compter à nouveau. {@code newId} rend le nouvel identifiant d'un warp, ou le même s'il n'a pas changé.
     */
    void rename(UnaryOperator<String> newId) {
        for (UUID visitor : expiries.keySet()) {
            expiries.computeIfPresent(visitor, (id, warps) -> {
                Map<String, Long> table = new HashMap<>();
                warps.forEach((warp, expiry) -> table.merge(newId.apply(warp), expiry, Math::max));
                return table;
            });
        }
    }

    /** Oublie les délais expirés : sans cela, la table grossirait avec chaque couple visiteur/warp. */
    void prune(long now) {
        for (UUID visitor : expiries.keySet()) {
            expiries.computeIfPresent(visitor, (id, warps) -> {
                warps.values().removeIf(expiry -> now >= expiry);
                return warps.isEmpty() ? null : warps;
            });
        }
    }

    int size() {
        return expiries.size();
    }
}

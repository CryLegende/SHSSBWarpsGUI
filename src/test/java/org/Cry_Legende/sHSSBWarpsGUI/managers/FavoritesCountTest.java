package org.Cry_Legende.sHSSBWarpsGUI.managers;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FavoritesCountTest {

    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID C = UUID.fromString("00000000-0000-0000-0000-00000000000c");
    private static final UUID D = UUID.fromString("00000000-0000-0000-0000-00000000000d");
    private static final UUID DEAD = UUID.fromString("00000000-0000-0000-0000-0000000000de");

    @Test
    void onlyShownFavoritesCount() {
        // le cas signalé : 5 favoris dont un dont les warps ont été supprimés, 4 affichés
        List<UUID> favorites = List.of(A, B, DEAD, C, D);
        Set<UUID> shown = Set.of(A, B, C, D);
        assertEquals(4, FavoritesManager.countShown(favorites, shown::contains));
    }

    @Test
    void noFavorites() {
        assertEquals(0, FavoritesManager.countShown(null, target -> true));
        assertEquals(0, FavoritesManager.countShown(List.of(), target -> true));
    }
}

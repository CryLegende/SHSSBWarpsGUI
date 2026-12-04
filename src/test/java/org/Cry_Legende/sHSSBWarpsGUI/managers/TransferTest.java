package org.Cry_Legende.sHSSBWarpsGUI.managers;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransferTest {

    private static final UUID OLD = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID NEW = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
    private static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-0000000000c3");
    private static final UUID VIEWER = UUID.fromString("00000000-0000-0000-0000-0000000000d4");

    @Test
    void favoriteFollowsTheIslandAtTheSamePlace() {
        List<UUID> favorites = new ArrayList<>(List.of(OTHER, OLD));
        assertTrue(FavoritesManager.swapIn(VIEWER, favorites, OLD, NEW));
        assertEquals(List.of(OTHER, NEW), favorites);
    }

    @Test
    void bothChiefsInFavoritesGiveOneFavorite() {
        List<UUID> favorites = new ArrayList<>(List.of(OLD, OTHER, NEW));
        assertTrue(FavoritesManager.swapIn(VIEWER, favorites, OLD, NEW));
        assertEquals(List.of(OTHER, NEW), favorites);
    }

    @Test
    void newChiefNeverKeepsHisOwnIsland() {
        List<UUID> favorites = new ArrayList<>(List.of(OLD, OTHER));
        assertTrue(FavoritesManager.swapIn(NEW, favorites, OLD, NEW));
        assertEquals(List.of(OTHER), favorites);
    }

    @Test
    void untouchedWithoutTheOldChief() {
        List<UUID> favorites = new ArrayList<>(List.of(OTHER));
        assertFalse(FavoritesManager.swapIn(VIEWER, favorites, OLD, NEW));
        assertEquals(List.of(OTHER), favorites);
    }

    @Test
    void neverMoreFavoritesThanBefore() {
        List<UUID> favorites = new ArrayList<>(List.of(OLD, NEW, OTHER, VIEWER));
        int before = favorites.size();
        FavoritesManager.swapIn(VIEWER, favorites, OLD, NEW);
        assertTrue(favorites.size() <= before);
    }

    @Test
    void featuredMovesWithTheLatestExpiry() {
        Set<FeaturedWarpsManager.FeaturedWarpEntry> after = FeaturedWarpsManager.movedEntries(List.of(
            new FeaturedWarpsManager.FeaturedWarpEntry(OLD, "Shop", 2_000L),
            new FeaturedWarpsManager.FeaturedWarpEntry(NEW, "shop", 1_000L),
            new FeaturedWarpsManager.FeaturedWarpEntry(OLD, "Ferme", 3_000L),
            new FeaturedWarpsManager.FeaturedWarpEntry(OTHER, "Mine", 500L)), OLD, NEW);
        assertEquals(3, after.size());
        assertFalse(after.stream().anyMatch(e -> e.ownerUUID.equals(OLD)));
        FeaturedWarpsManager.FeaturedWarpEntry shop = after.stream().filter(e -> e.warpName.equalsIgnoreCase("shop")).findFirst().orElseThrow();
        assertEquals(NEW, shop.ownerUUID);
        assertEquals("Shop", shop.warpName);
        assertEquals(2_000L, shop.expiryTimestamp);
        assertTrue(after.stream().anyMatch(e -> e.ownerUUID.equals(NEW) && e.warpName.equals("Ferme") && e.expiryTimestamp == 3_000L));
        assertTrue(after.stream().anyMatch(e -> e.ownerUUID.equals(OTHER) && e.expiryTimestamp == 500L));
    }
}

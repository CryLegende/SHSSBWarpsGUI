package org.Cry_Legende.sHSSBWarpsGUI.managers;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class FeaturedEntryTest {

    @Test
    void warpNameMayContainColons() {
        UUID owner = UUID.fromString("932c5f93-a831-366d-b57a-5b9b7689dab3");
        FeaturedWarpsManager.FeaturedWarpEntry entry = FeaturedWarpsManager.FeaturedWarpEntry.fromSaveString(owner + ":Shop: ventes:1796471544886");
        assertNotNull(entry);
        assertEquals(owner, entry.ownerUUID);
        assertEquals("Shop: ventes", entry.warpName);
        assertEquals(1796471544886L, entry.expiryTimestamp);
    }

    @Test
    void roundTrip() {
        UUID owner = UUID.randomUUID();
        FeaturedWarpsManager.FeaturedWarpEntry entry = new FeaturedWarpsManager.FeaturedWarpEntry(owner, "Spawners!", 42L);
        FeaturedWarpsManager.FeaturedWarpEntry back = FeaturedWarpsManager.FeaturedWarpEntry.fromSaveString(entry.toSaveString());
        assertEquals(entry, back);
        assertEquals(42L, back.expiryTimestamp);
    }

    @Test
    void namesCompareWithoutCase() {
        UUID owner = UUID.randomUUID();
        assertEquals(new FeaturedWarpsManager.FeaturedWarpEntry(owner, "Shop", 1L), new FeaturedWarpsManager.FeaturedWarpEntry(owner, "shop", 2L));
    }
}

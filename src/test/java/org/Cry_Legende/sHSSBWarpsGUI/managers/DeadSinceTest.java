package org.Cry_Legende.sHSSBWarpsGUI.managers;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeadSinceTest {

    @Test
    void firstSightingNeverPurges() {
        DeadSince dead = new DeadSince(120_000L);
        assertFalse(dead.seenDead("f:a", 1_000L));
    }

    @Test
    void secondSightingBeforeGraceKeepsWaiting() {
        DeadSince dead = new DeadSince(120_000L);
        dead.seenDead("f:a", 1_000L);
        assertFalse(dead.seenDead("f:a", 1_000L + 119_999L));
    }

    @Test
    void secondSightingAfterGracePurgesOnce() {
        DeadSince dead = new DeadSince(120_000L);
        dead.seenDead("f:a", 1_000L);
        assertTrue(dead.seenDead("f:a", 1_000L + 120_000L));
        // oubliée après le retrait : une nouvelle mort repart de zéro
        assertFalse(dead.seenDead("f:a", 1_000L + 120_001L));
    }

    @Test
    void aliveResetsTheClock() {
        DeadSince dead = new DeadSince(120_000L);
        dead.seenDead("f:a", 1_000L);
        dead.forget("f:a");
        assertFalse(dead.seenDead("f:a", 500_000L));
        assertTrue(dead.seenDead("f:a", 620_000L));
    }

    @Test
    void keysAreIndependent() {
        DeadSince dead = new DeadSince(120_000L);
        dead.seenDead("f:a", 0L);
        assertFalse(dead.seenDead("f:b", 200_000L));
        assertTrue(dead.seenDead("f:a", 200_000L));
    }

    @Test
    void pruneForgetsOldSightings() {
        DeadSince dead = new DeadSince(120_000L);
        dead.seenDead("f:old", 0L);
        dead.seenDead("f:new", 3_000_000L);
        dead.prune(3_700_000L, 3_600_000L);
        assertEquals(1, dead.size());
        assertFalse(dead.seenDead("f:old", 3_700_000L));
    }
}

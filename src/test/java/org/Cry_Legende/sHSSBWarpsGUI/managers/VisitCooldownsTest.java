package org.Cry_Legende.sHSSBWarpsGUI.managers;

import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VisitCooldownsTest {

    private static final UUID VISITOR = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Test
    void secondVisitInsideTheDelayIsRefused() {
        VisitCooldowns cooldowns = new VisitCooldowns();
        assertTrue(cooldowns.tryStart(VISITOR, "chef:warp", 1_000, 60_000));
        assertFalse(cooldowns.tryStart(VISITOR, "chef:warp", 30_000, 60_000));
        assertFalse(cooldowns.tryStart(VISITOR, "chef:warp", 60_999, 60_000));
    }

    @Test
    void visitCountsAgainOnceTheDelayIsOver() {
        VisitCooldowns cooldowns = new VisitCooldowns();
        assertTrue(cooldowns.tryStart(VISITOR, "chef:warp", 1_000, 60_000));
        assertTrue(cooldowns.tryStart(VISITOR, "chef:warp", 61_000, 60_000));
    }

    @Test
    void anotherWarpOrAnotherVisitorIsIndependent() {
        VisitCooldowns cooldowns = new VisitCooldowns();
        assertTrue(cooldowns.tryStart(VISITOR, "chef:a", 0, 60_000));
        assertTrue(cooldowns.tryStart(VISITOR, "chef:b", 0, 60_000));
        assertTrue(cooldowns.tryStart(UUID.randomUUID(), "chef:a", 0, 60_000));
    }

    @Test
    void zeroDelayAlwaysCounts() {
        VisitCooldowns cooldowns = new VisitCooldowns();
        assertTrue(cooldowns.tryStart(VISITOR, "chef:warp", 5, 0));
        assertTrue(cooldowns.tryStart(VISITOR, "chef:warp", 5, 0));
    }

    @Test
    void pruneForgetsExpiredDelaysAndEmptyTables() {
        VisitCooldowns cooldowns = new VisitCooldowns();
        cooldowns.tryStart(VISITOR, "chef:a", 0, 1_000);
        cooldowns.tryStart(UUID.randomUUID(), "chef:b", 0, 5_000);
        assertEquals(2, cooldowns.size());
        cooldowns.prune(2_000);
        assertEquals(1, cooldowns.size());
        cooldowns.prune(6_000);
        assertEquals(0, cooldowns.size());
    }

    /** Un jour de délai : une visite par joueur, la table ne garde que celles des dernières 24 heures. */
    @Test
    void oneVisitADayAndNothingOlderIsKept() {
        long day = 86_400_000L;
        VisitCooldowns cooldowns = new VisitCooldowns();
        int counted = 0;
        for (long now = 0; now < 3 * day; now += 60_000) {
            if (cooldowns.tryStart(VISITOR, "chef:warp", now, day)) {
                counted++;
            }
            cooldowns.tryStart(new UUID(1, now / 60_000), "chef:warp", now, day);
            cooldowns.prune(now);
            assertTrue(cooldowns.size() <= 1 + 1_440, cooldowns.size() + " visiteurs gardés");
        }
        assertEquals(3, counted);
        cooldowns.prune(4 * day);
        assertEquals(0, cooldowns.size());
    }

    /** Renommer un warp ne laisse pas ses visiteurs du jour compter à nouveau. */
    @Test
    void delayFollowsARenamedWarp() {
        UUID owner = UUID.randomUUID();
        VisitCooldowns cooldowns = new VisitCooldowns();
        String shop = WarpVisitManager.cooldownId(owner, "shop");
        String market = WarpVisitManager.cooldownId(owner, "market");
        assertTrue(cooldowns.tryStart(VISITOR, shop, 0, 60_000));
        cooldowns.rename(id -> id.equals(shop) ? market : id);
        assertFalse(cooldowns.tryStart(VISITOR, market, 1_000, 60_000));
        assertTrue(cooldowns.tryStart(VISITOR, market, 60_000, 60_000));
        assertTrue(cooldowns.tryStart(VISITOR, shop, 1_000, 60_000), "un autre warp peut prendre l'ancien nom");
    }

    /** Céder l'île non plus ; les warps des autres îles gardent leur délai. */
    @Test
    void delayFollowsATransferredIsland() {
        UUID oldOwner = UUID.randomUUID();
        UUID newOwner = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        VisitCooldowns cooldowns = new VisitCooldowns();
        assertTrue(cooldowns.tryStart(VISITOR, WarpVisitManager.cooldownId(oldOwner, "a:b"), 0, 60_000));
        assertTrue(cooldowns.tryStart(VISITOR, WarpVisitManager.cooldownId(other, "a:b"), 0, 60_000));
        cooldowns.rename(id -> WarpVisitManager.movedId(id, oldOwner, newOwner));
        assertFalse(cooldowns.tryStart(VISITOR, WarpVisitManager.cooldownId(newOwner, "a:b"), 1_000, 60_000));
        assertFalse(cooldowns.tryStart(VISITOR, WarpVisitManager.cooldownId(other, "a:b"), 1_000, 60_000));
        assertTrue(cooldowns.tryStart(VISITOR, WarpVisitManager.cooldownId(oldOwner, "a:b"), 1_000, 60_000));
    }

    @Test
    void manyThreadsStartingTheSameVisitCountItOnce() throws Exception {
        for (int round = 0; round < 200; round++) {
            VisitCooldowns cooldowns = new VisitCooldowns();
            int threads = 8;
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            CountDownLatch start = new CountDownLatch(1);
            AtomicInteger counted = new AtomicInteger();
            for (int i = 0; i < threads; i++) {
                pool.execute(() -> {
                    try {
                        start.await();
                    } catch (InterruptedException e) {
                        return;
                    }
                    if (cooldowns.tryStart(VISITOR, "chef:warp", 100, 60_000)) {
                        counted.incrementAndGet();
                    }
                });
            }
            start.countDown();
            pool.shutdown();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
            assertEquals(1, counted.get(), "round " + round);
        }
    }

    @Test
    void cleanupRunningAtTheSameTimeNeverLosesAFreshDelay() throws Exception {
        // le nettoyage retire les tables vides pendant que des visites posent leur délai : un délai posé tient toujours
        VisitCooldowns cooldowns = new VisitCooldowns();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        AtomicInteger lost = new AtomicInteger();
        CountDownLatch done = new CountDownLatch(1);
        pool.execute(() -> {
            while (done.getCount() > 0) {
                cooldowns.prune(1_000_000);
            }
        });
        pool.execute(() -> {
            for (int i = 0; i < 200_000; i++) {
                UUID visitor = new UUID(0, i % 50);
                String warp = "chef:" + i;
                // l'heure 1 000 000 est la plus tardive vue par le nettoyage : un délai qui expire plus tard doit survivre
                if (!cooldowns.tryStart(visitor, warp, 2_000_000, 10_000_000)) {
                    lost.incrementAndGet();
                }
                if (cooldowns.tryStart(visitor, warp, 2_000_001, 10_000_000)) {
                    lost.incrementAndGet();
                }
            }
            done.countDown();
        });
        pool.shutdown();
        assertTrue(pool.awaitTermination(60, TimeUnit.SECONDS));
        assertEquals(0, lost.get());
    }
}

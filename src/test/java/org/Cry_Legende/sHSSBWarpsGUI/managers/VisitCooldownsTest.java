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

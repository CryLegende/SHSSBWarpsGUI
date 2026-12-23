package org.Cry_Legende.sHSSBWarpsGUI.managers;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RandomOrderTest {

    private static RandomWarps.Choice<String> choice(String island, long lastVisit) {
        return new RandomWarps.Choice<>(island, lastVisit);
    }

    @Test
    void neverVisitedFirstThenTheOldestVisit() {
        List<RandomWarps.Choice<String>> choices = List.of(choice("hier", 900L), choice("neuve1", 0L), choice("ancienne", 100L),
            choice("neuve2", 0L), choice("neuve3", 0L));
        Set<String> firsts = new HashSet<>();
        for (int seed = 0; seed < 200; seed++) {
            List<String> order = RandomWarps.order(choices, new Random(seed)).stream().map(RandomWarps.Choice::island).toList();
            assertEquals(5, order.size());
            assertTrue(order.subList(0, 3).containsAll(List.of("neuve1", "neuve2", "neuve3")));
            assertEquals(List.of("ancienne", "hier"), order.subList(3, 5));
            firsts.add(order.get(0));
        }
        // chacune des îles jamais visitées sort au premier rang
        assertEquals(Set.of("neuve1", "neuve2", "neuve3"), firsts);
    }
}

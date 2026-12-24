package org.Cry_Legende.sHSSBWarpsGUI.config;

import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormatsTest {

    @Test
    void moneyLikeTheRestOfTheServer() {
        assertEquals("50 000", ConfigManager.money(50_000.0));
        assertEquals("1 000", ConfigManager.money(1_000.0));
        assertEquals("999", ConfigManager.money(999.0));
        assertEquals("1 500,50", ConfigManager.money(1_500.5));
        assertEquals("0", ConfigManager.money(0.0));
        assertEquals("1 234 567,05", ConfigManager.money(1_234_567.05));
        assertEquals("-2 500", ConfigManager.money(-2_500.0));
    }

    @Test
    void durations() {
        assertEquals(TimeUnit.DAYS.toMillis(3), ConfigManager.parseDuration("3d"));
        assertEquals(TimeUnit.DAYS.toMillis(7) + TimeUnit.HOURS.toMillis(12), ConfigManager.parseDuration("1w12h"));
        assertEquals(Long.MAX_VALUE / 2, ConfigManager.parseDuration("permanent"));
    }

    /** Une faute de frappe dans la durée ne vend jamais une mise en avant sans fin. */
    @Test
    void unreadableDurationIsNotPermanent() {
        for (String typo : new String[]{"", "3 jours", "3j", "0d", "abc", "99999999999999999999d x"}) {
            long millis = ConfigManager.parseDuration(typo);
            assertTrue(millis < Long.MAX_VALUE / 2, typo);
        }
        assertEquals(0, ConfigManager.parseDuration(null));
        assertEquals(0, ConfigManager.parseDuration("3 jours"));
        assertEquals(0, ConfigManager.parseDuration(""));
    }

    @Test
    void menuSizes() {
        assertEquals(27, ConfigManager.validMenuSize(27));
        assertEquals(54, ConfigManager.validMenuSize(50));
        assertEquals(54, ConfigManager.validMenuSize(60));
        assertEquals(9, ConfigManager.validMenuSize(0));
        assertEquals(9, ConfigManager.validMenuSize(-12));
        assertEquals(36, ConfigManager.validMenuSize(28));
    }

    @Test
    void durationFormat() {
        long millis = TimeUnit.DAYS.toMillis(3) + TimeUnit.HOURS.toMillis(2) + TimeUnit.MINUTES.toMillis(5);
        assertEquals("3 jours, 2h, 5m", ConfigManager.formatDuration(millis, "%d% %j, %h%h, %m%m"));
        assertEquals("1 jour, 0h, 0m", ConfigManager.formatDuration(TimeUnit.DAYS.toMillis(1), "%d% %j, %h%h, %m%m"));
        assertEquals("Permanent", ConfigManager.formatDuration(Long.MAX_VALUE / 2, "%d% %j"));
        assertEquals("Expiré", ConfigManager.formatDuration(0, "%d% %j"));
    }
}

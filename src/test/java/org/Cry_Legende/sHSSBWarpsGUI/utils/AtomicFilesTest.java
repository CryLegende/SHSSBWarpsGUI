package org.Cry_Legende.sHSSBWarpsGUI.utils;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AtomicFilesTest {

    @TempDir
    File dir;

    @Test
    void writesAndReplacesWithoutLeavingATemporaryFile() throws Exception {
        File target = new File(dir, "donnees/featured_warps.yml");
        AtomicFiles.write(target, "featured-list:\n- a\n");
        assertEquals("featured-list:\n- a\n", Files.readString(target.toPath(), StandardCharsets.UTF_8));

        AtomicFiles.write(target, "featured-list: []\n");
        assertEquals("featured-list: []\n", Files.readString(target.toPath(), StandardCharsets.UTF_8));
        assertFalse(new File(target.getParentFile(), "featured_warps.yml.tmp").exists());
    }

    @Test
    void keepsAccentsAndLongContent() throws Exception {
        File target = new File(dir, "favorites.yml");
        String content = "é à ü « » ★\n".repeat(5_000);
        AtomicFiles.write(target, content);
        assertEquals(content, Files.readString(target.toPath(), StandardCharsets.UTF_8));
    }

    /** Un fichier abîmé à la main n'est jamais perdu : la sauvegarde qui suit écrit à côté. */
    @Test
    void unreadableFileIsSetAside() throws Exception {
        Logger log = Logger.getAnonymousLogger();
        log.setUseParentHandlers(false);
        File target = new File(dir, "featured_warps.yml");
        String broken = "featured-list:\n- a: [oubli\n";
        for (String aside : new String[]{"featured_warps.yml.illisible", "featured_warps.yml.illisible-2"}) {
            Files.writeString(target.toPath(), broken, StandardCharsets.UTF_8);
            assertTrue(AtomicFiles.read(target, new YamlConfiguration(), log).getKeys(false).isEmpty());
            AtomicFiles.write(target, "featured-list: []\n");
            assertEquals(broken, Files.readString(new File(dir, aside).toPath(), StandardCharsets.UTF_8));
        }

        assertTrue(AtomicFiles.read(target, new YamlConfiguration(), log).contains("featured-list"));
        assertTrue(target.exists());
        assertTrue(AtomicFiles.read(new File(dir, "absent.yml"), new YamlConfiguration(), log).getKeys(false).isEmpty());
        assertFalse(new File(dir, "absent.yml.illisible").exists());
    }

    /** Le staff lit à quelle ligne regarder. */
    @Test
    void unreadableFileNamesTheLine() {
        YamlConfiguration yaml = new YamlConfiguration();
        Exception broken = assertThrows(InvalidConfigurationException.class,
            () -> yaml.loadFromString("a: 1\nb: 2\nfeatured-list:\n- a: [oubli\n"));
        assertTrue(AtomicFiles.reason(broken).matches("ligne [45]"), AtomicFiles.reason(broken));
        assertEquals("disque plein", AtomicFiles.reason(new java.io.IOException("disque plein")));
    }

    @Test
    void relativeFileNameWorks() throws Exception {
        File target = new File(dir, "seul.yml");
        AtomicFiles.write(target, "x: 1\n");
        assertEquals("x: 1\n", Files.readString(target.toPath(), StandardCharsets.UTF_8));
    }
}

package org.Cry_Legende.sHSSBWarpsGUI.utils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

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

    @Test
    void relativeFileNameWorks() throws Exception {
        File target = new File(dir, "seul.yml");
        AtomicFiles.write(target, "x: 1\n");
        assertEquals("x: 1\n", Files.readString(target.toPath(), StandardCharsets.UTF_8));
    }
}

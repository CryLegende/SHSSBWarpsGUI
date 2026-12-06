package org.Cry_Legende.sHSSBWarpsGUI.utils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** Écriture d'un fichier de données : fichier temporaire puis remplacement, un arrêt brutal ne laisse jamais un fichier à moitié écrit. */
public final class AtomicFiles {

    private AtomicFiles() {
    }

    /** Écrit {@code content} en UTF-8 dans {@code target} (le dossier est créé s'il manque). Un seul appel à la fois par fichier. */
    public static void write(File target, String content) throws IOException {
        File parent = target.getAbsoluteFile().getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        File tmp = new File(parent, target.getName() + ".tmp");
        Files.writeString(tmp.toPath(), content, StandardCharsets.UTF_8);
        try {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }
}

package org.Cry_Legende.sHSSBWarpsGUI.utils;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fichiers de données du plugin. Écriture : fichier temporaire puis remplacement, un arrêt brutal ne laisse jamais un fichier
 * à moitié écrit. Lecture : un fichier illisible est mis de côté, jamais effacé.
 */
public final class AtomicFiles {

    /** « line 3, column 6 » dans l'erreur du lecteur YAML. */
    private static final Pattern LINE = Pattern.compile("line (\\d+)");

    private AtomicFiles() {
    }

    /**
     * Lit {@code file} dans {@code yaml}, qui reste vide si le fichier n'existe pas. Un fichier illisible (faute de frappe en le
     * modifiant à la main, disque) est mis de côté sous le nom « xxx.illisible » et la console le dit : sinon la prochaine
     * sauvegarde l'écraserait avec des données vides, favoris et mises en avant payées compris.
     */
    public static YamlConfiguration read(File file, YamlConfiguration yaml, Logger log) {
        if (!file.isFile()) {
            return yaml;
        }
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            File aside = new File(file.getPath() + ".illisible");
            for (int i = 2; aside.exists(); i++) {
                aside = new File(file.getPath() + ".illisible-" + i);
            }
            String reason = reason(e);
            try {
                Files.move(file.toPath(), aside.toPath());
                log.severe(file.getName() + " est illisible (" + reason + ") : gardé sous le nom " + aside.getName()
                    + ", le plugin repart sans ces données. Pour les retrouver : corrigez ce fichier, arrêtez le serveur, puis redonnez-lui son nom.");
            } catch (IOException move) {
                log.severe(file.getName() + " est illisible (" + reason + ") et n'a pas pu être mis de côté : copiez-le avant la prochaine "
                    + "sauvegarde, qui l'écrasera (" + move.getMessage() + ").");
            }
        }
        return yaml;
    }

    /** La ligne où la lecture s'est arrêtée, sinon le début de l'erreur. */
    static String reason(Exception e) {
        String message = String.valueOf(e.getMessage());
        Matcher line = LINE.matcher(message);
        String last = null;
        while (line.find()) {
            last = line.group(1);
        }
        return last != null ? "ligne " + last : message.lines().findFirst().orElse("");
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

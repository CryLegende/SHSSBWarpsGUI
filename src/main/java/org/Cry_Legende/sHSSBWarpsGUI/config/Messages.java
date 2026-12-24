package org.Cry_Legende.sHSSBWarpsGUI.config;

import org.Cry_Legende.socle.FichierConfig;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Textes de messages.yml ; une clé absente du fichier prend le texte du jar. */
public final class Messages {

    private Messages() {
    }

    /**
     * Lit messages.yml (créé depuis le jar s'il manque, les textes nouveaux y sont ajoutés) ; lève l'erreur YAML telle quelle
     * pour que l'appelant garde l'ancien état.
     */
    public static YamlConfiguration load(JavaPlugin plugin) throws IOException, InvalidConfigurationException {
        return FichierConfig.charger(plugin, "messages.yml");
    }

    /** Textes du jar seuls, quand messages.yml est illisible au démarrage. */
    public static YamlConfiguration defaults(JavaPlugin plugin) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.setDefaults(jarDefaults(plugin));
        return yaml;
    }

    private static YamlConfiguration jarDefaults(JavaPlugin plugin) {
        try (InputStream in = plugin.getResource("messages.yml")) {
            return in == null ? new YamlConfiguration()
                    : YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            return new YamlConfiguration();
        }
    }
}

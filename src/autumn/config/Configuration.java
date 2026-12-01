package autumn.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.stream.Collectors;

/** Configuration immuable, indépendante du serveur web. */
public final class Configuration {
    private final String source;
    private final Map<String, String> values;

    private Configuration(String source, Properties properties) {
        this.source = source;
        this.values = Map.copyOf(properties.stringPropertyNames().stream()
            .collect(Collectors.toMap(key -> key, properties::getProperty)));
    }

    /** Charge uniquement la ressource indiquée, depuis le classpath. */
    public static Configuration loadResource(String resource) {
        Objects.requireNonNull(resource, "resource");
        String source = "classpath:" + resource;
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader == null) {
            loader = Configuration.class.getClassLoader();
        }
        try (InputStream input = loader.getResourceAsStream(resource)) {
            if (input == null) {
                throw new ConfigurationException("Ressource introuvable : " + source);
            }
            try (Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                return read(source, reader);
            }
        } catch (IOException | IllegalArgumentException | SecurityException e) {
            throw new ConfigurationException("Impossible de charger la configuration : " + source);
        }
    }

    /** Charge uniquement le fichier indiqué, en UTF-8. */
    public static Configuration loadFile(Path path) {
        Objects.requireNonNull(path, "path");
        String source = path.toString();
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return read(source, reader);
        } catch (IOException | IllegalArgumentException | SecurityException e) {
            throw new ConfigurationException("Impossible de charger la configuration : " + source);
        }
    }

    private static Configuration read(String source, Reader reader) throws IOException {
        Properties properties = new Properties();
        properties.load(reader);
        return new Configuration(source, properties);
    }

    public String getRequired(String key) {
        String value = values.get(Objects.requireNonNull(key, "key"));
        if (value == null || value.isBlank()) {
            throw error(key, "valeur obligatoire absente ou vide");
        }
        return value;
    }

    /** Le défaut s'applique seulement aux clés absentes ; le texte est préservé. */
    public String get(String key, String defaultValue) {
        return values.getOrDefault(Objects.requireNonNull(key, "key"), defaultValue);
    }

    public int getInt(String key, int defaultValue) {
        String value = values.get(Objects.requireNonNull(key, "key"));
        if (value == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.strip());
        } catch (NumberFormatException e) {
            throw error(key, "entier invalide ou hors limites");
        }
    }

    /** Accepte uniquement true et false en minuscules, entourés éventuellement d'espaces. */
    public boolean getBoolean(String key, boolean defaultValue) {
        String value = values.get(Objects.requireNonNull(key, "key"));
        if (value == null) {
            return defaultValue;
        }
        switch (value.strip()) {
            case "true": return true;
            case "false": return false;
            default: throw error(key, "booléen invalide (true ou false attendu)");
        }
    }

    private ConfigurationException error(String key, String reason) {
        return new ConfigurationException("Configuration " + source + ", clé '" + key + "' : " + reason);
    }
}

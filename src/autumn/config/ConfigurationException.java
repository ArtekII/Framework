package autumn.config;

/** Erreur de chargement ou de lecture, sans exposition des valeurs. */
public final class ConfigurationException extends RuntimeException {
    public ConfigurationException(String message) {
        super(message);
    }
}

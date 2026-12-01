package autumn.config;

import java.io.IOException;
import java.nio.file.Path;

public final class AppConfig {
    private static Path uploadPath;
    private static boolean initialized;

    private AppConfig() {}

    public static synchronized void load() throws IOException {
        Configuration configuration;
        try {
            configuration = Configuration.loadResource("autumn.properties");
        } catch (ConfigurationException e) {
            throw new IOException(e.getMessage(), e);
        }

        String value = configuration.get("upload_path", null);

        uploadPath = value == null || value.isBlank()
            ? null : Path.of(value.trim());
        initialized = true;
    }

    public static synchronized Path getUploadPath() {
        if (!initialized) {
            throw new IllegalStateException(
                "AppConfig n'a pas encore été initialisée"
            );
        }

        if (uploadPath == null) {
            throw new IllegalStateException(
                "Configurez upload_path dans autumn.properties pour sauvegarder un fichier"
            );
        }

        return uploadPath;
    }
}

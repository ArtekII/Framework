import autumn.config.AppConfig;
import autumn.config.Configuration;
import autumn.config.ConfigurationException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class ConfigurationTest {
    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("autumn-config-test");
        Path file = directory.resolve("application.properties");
        Path autumn = directory.resolve("autumn.properties");
        ClassLoader original = Thread.currentThread().getContextClassLoader();
        try {
            Files.writeString(file, "name=Santé\nport= 8080 \nenabled=true\ndisabled=false\n"
                + "empty=\nblank=   \ninvalid=secret-sensitive\noverflow=2147483648\n"
                + "uppercase=TRUE\nspaced= false \n", StandardCharsets.UTF_8);
            Configuration config = Configuration.loadFile(file);
            check(config.getRequired("name").equals("Santé"), "UTF-8");
            check(config.get("missing", "Patient").equals("Patient"), "Défaut texte");
            check(config.get("empty", "fallback").isEmpty(), "Vide préservé");
            check(config.getInt("port", 1) == 8080, "Entier");
            check(config.getInt("missing", 42) == 42, "Défaut entier");
            check(config.getBoolean("enabled", false), "true");
            check(!config.getBoolean("disabled", true), "false");
            check(!config.getBoolean("spaced", true), "Espaces booléen");
            check(config.getBoolean("missing", true), "Défaut booléen");
            for (String key : new String[] {"missing", "empty", "blank"}) {
                fails(() -> config.getRequired(key), file.toString(), key);
            }
            for (String key : new String[] {"invalid", "overflow", "empty"}) {
                fails(() -> config.getInt(key, 42), file.toString(), key);
            }
            for (String key : new String[] {"invalid", "uppercase", "empty"}) {
                fails(() -> config.getBoolean(key, false), file.toString(), key);
            }
            fails(() -> Configuration.loadFile(directory.resolve("missing.properties")),
                "missing.properties", null);
            try (URLClassLoader loader = new URLClassLoader(
                    new java.net.URL[] {directory.toUri().toURL()}, null)) {
                Thread.currentThread().setContextClassLoader(loader);
                check(Configuration.loadResource("application.properties").getRequired("name")
                    .equals("Santé"), "Ressource UTF-8");
                fails(() -> Configuration.loadResource("missing.properties"), "missing.properties", null);
                Files.writeString(autumn, "upload_path=documents\n");
                AppConfig.load();
                check(AppConfig.getUploadPath().equals(Path.of("documents")), "Compatibilité AppConfig");
            }
            Files.writeString(file, "name=changed\n");
            check(config.getRequired("name").equals("Santé"), "Instance immuable");
            check(Configuration.loadFile(file).getRequired("name").equals("changed"), "Chargement indépendant");
            Files.writeString(file, "invalid=\\uZZZZsecret-sensitive\n");
            fails(() -> Configuration.loadFile(file), file.toString(), null);
        } finally {
            Thread.currentThread().setContextClassLoader(original);
            Files.deleteIfExists(autumn);
            Files.deleteIfExists(file);
            Files.deleteIfExists(directory);
        }
        System.out.println("ConfigurationTest: OK");
    }

    private static void fails(Runnable action, String source, String key) {
        try {
            action.run();
            throw new AssertionError("ConfigurationException attendue");
        } catch (ConfigurationException e) {
            check(e.getMessage().contains(source), "Source dans l'erreur");
            if (key != null) check(e.getMessage().contains("'" + key + "'"), "Clé dans l'erreur");
            StringWriter trace = new StringWriter();
            e.printStackTrace(new PrintWriter(trace));
            check(!trace.toString().contains("secret-sensitive"), "Valeur confidentielle masquée");
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}

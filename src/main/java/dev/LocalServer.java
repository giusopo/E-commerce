package dev;

import java.io.Reader;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apache.catalina.Context;
import org.apache.catalina.startup.Tomcat;
import org.apache.catalina.webresources.DirResourceSet;
import org.apache.catalina.webresources.StandardRoot;

/** Launcher di sviluppo: eseguire dalla radice del repository. */
public final class LocalServer {
    /** Gli errori vanno nel log, non sulla console come con printStackTrace (regola S4507 di SonarQube). */
    private static final Logger LOG = Logger.getLogger(LocalServer.class.getName());

    private LocalServer() {
    }

    public static void main(String[] args) throws Exception {
        Path root = Path.of("").toAbsolutePath();
        // Precedenza: variabili d'ambiente, poi dev.properties (database esterno),
        // poi le credenziali generate da scripts/Start-Database.ps1 per il database locale.
        // Nessuna credenziale ha un valore predefinito nel codice.
        Properties generated = load(root.resolve(".local-db/credentials.properties"), new Properties());
        Properties local = load(root.resolve("dev.properties"), generated);

        String url = setting(local, "DB_URL",
                "jdbc:mysql://127.0.0.1:3307/ecommerce?serverTimezone=UTC&connectTimeout=5000");
        String user = setting(local, "DB_USER", null);
        String password = setting(local, "DB_PASSWORD", null);
        int port = Integer.parseInt(setting(local, "HTTP_PORT", "8080"));
        if (user == null || user.isBlank() || password == null || password.isBlank()) {
            throw new IllegalStateException("Credenziali del database assenti. Eseguire il task VS Code "
                    + "'BeautyBlind: avvia database locale' oppure impostare DB_USER e DB_PASSWORD "
                    + "in dev.properties o come variabili d'ambiente.");
        }

        // Verifica prima del deploy per rendere leggibili gli errori di configurazione.
        Class.forName("com.mysql.cj.jdbc.Driver");
        try (Connection connection = DriverManager.getConnection(url, user, password);
             ResultSet tables = connection.getMetaData().getTables(null, null, "prodotto", null)) {
            if (!tables.next()) {
                throw new SQLException("Tabella prodotto assente: importare src/main/db/ecommerce.sql.");
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Database non disponibile. Eseguire il task VS Code "
                    + "'BeautyBlind: avvia database locale' oppure configurare dev.properties.", exception);
        }

        Path webapp = root.resolve("src/main/webapp");
        // Usa anche l'output del compilatore Java di VS Code quando differisce da target/classes.
        Path classes = Path.of(LocalServer.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        if (!Files.isDirectory(webapp) || !Files.isDirectory(classes)) {
            throw new IllegalStateException("Avviare dalla radice del repository dopo la compilazione Maven.");
        }

        System.setProperty("db.url", url);
        System.setProperty("db.user", user);
        System.setProperty("db.password", password);

        Tomcat tomcat = new Tomcat();
        tomcat.setBaseDir(root.resolve("target/tomcat").toString());
        tomcat.setPort(port);
        tomcat.getConnector().setProperty("address", InetAddress.getLoopbackAddress().getHostAddress());
        tomcat.enableNaming();

        // La radice e' necessaria per i link /Cart, /User, /img e /javascript esistenti.
        Context context = tomcat.addWebapp("", webapp.toString());
        context.setParentClassLoader(LocalServer.class.getClassLoader());
        StandardRoot resources = new StandardRoot(context);
        resources.addPreResources(new DirResourceSet(resources, "/WEB-INF/classes", classes.toString(), "/"));
        context.setResources(resources);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                tomcat.stop();
                tomcat.destroy();
            } catch (Exception exception) {
                LOG.log(Level.SEVERE, "Arresto di Tomcat non riuscito", exception);
            }
        }, "beautyblind-shutdown"));

        tomcat.start();
        if (!context.getState().isAvailable()) {
            throw new IllegalStateException("Deploy fallito: consultare gli errori Tomcat precedenti.");
        }
        System.out.println("BeautyBlind pronto: http://localhost:" + port + "/");
        tomcat.getServer().await();
    }

    private static Properties load(Path file, Properties defaults) throws java.io.IOException {
        Properties properties = new Properties(defaults);
        if (Files.isRegularFile(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
        }
        return properties;
    }

    private static String setting(Properties local, String name, String fallback) {
        String environment = System.getenv(name);
        return environment != null ? environment : local.getProperty(name, fallback);
    }
}

package com.ershein;

import com.ershein.api.Api;
import com.ershein.db.Database;
import com.ershein.service.Bank;
import com.ershein.service.Seeder;
import com.ershein.service.LocalSecrets;
import com.ershein.web.WebServer;

/**
 * Starts Ershein: database → core services → REST API → web app.
 * <p>
 * Optional environment variables:
 * <ul>
 *   <li>PORT – HTTP port (default 7070)</li>
 *   <li>ERSHEIN_DB – JDBC URL (default jdbc:sqlite:ershein.db)</li>
 *   <li>ERSHEIN_DEMO_DATA – create demo customers on first start (default true)</li>
 *   <li>GEMINI_API_KEY / GROQ_API_KEY – turn on the AI coach and receipt reading (optional)</li>
 *   <li>ERSHEIN_ALLOWED_ORIGIN – web app origin when the frontend is hosted elsewhere (for deploy)</li>
 * </ul>
 */
public final class App {

    private App() {
    }

    public static void main(String[] args) throws Exception {
        boolean fixedPort = com.ershein.util.Env.get("PORT") != null && !com.ershein.util.Env.get("PORT").isBlank();
        int port = Integer.parseInt(env("PORT", "7070"));
        boolean openBrowser = java.util.Arrays.asList(args).contains("--open");
        String dbUrl = env("ERSHEIN_DB", "jdbc:sqlite:ershein.db");
        boolean demo = Boolean.parseBoolean(env("ERSHEIN_DEMO_DATA", "true"));

        keepOldDatabase(dbUrl);
        Bank bank = new Bank(Database.init(dbUrl));
        bank.push.start();
        Seeder.seed(bank, demo);
        bank.settings.upgradeLimits();
        bank.pins.seedDemoPins();

        WebServer server = startOnFreePort(bank, port, fixedPort, com.ershein.util.Env.get("ERSHEIN_ALLOWED_ORIGIN"));
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));

        System.out.println();
        System.out.println("  Ershein is running: http://localhost:" + server.port());
        System.out.println("  Passwords: " + (LocalSecrets.fromEnv("ERSHEIN_TEAM_PASSWORD")
                ? "from the server's environment variables" : "made for this machine in " + LocalSecrets.file()));
        System.out.println();

        if (openBrowser) {
            openBrowser("http://localhost:" + server.port());
        }
    }

    /**
     * Starts on the requested port. If that port is taken by another program and the port
     * was not set explicitly, tries the next 20 ports so the app still starts.
     */
    private static WebServer startOnFreePort(Bank bank, int port, boolean fixed, String origin) throws Exception {
        int attempts = fixed ? 1 : 20;
        for (int i = 0; i < attempts; i++) {
            try {
                return start(bank, port + i, origin);
            } catch (java.net.BindException e) {
                if (i == attempts - 1) {
                    throw e;
                }
                System.out.println("  Port " + (port + i) + " is busy, trying " + (port + i + 1) + "...");
            }
        }
        throw new IllegalStateException("unreachable");
    }

    private static void openBrowser(String url) {
        try {
            String os = System.getProperty("os.name").toLowerCase();
            if (os.contains("win")) {
                new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
            } else if (os.contains("mac")) {
                new ProcessBuilder("open", url).start();
            } else {
                new ProcessBuilder("xdg-open", url).start();
            }
        } catch (Exception e) {
            System.out.println("  Open " + url + " in your browser.");
        }
    }

    public static WebServer start(Bank bank, int port, String allowedOrigin) throws Exception {
        WebServer server = new WebServer(allowedOrigin);
        new Api(bank).register(server);
        server.start(port);
        return server;
    }

    /**
     * Database files were named after the old app name (ershak.db, ershak-v3.db). When the new file
     * (ershein.db, ershein-v3.db) isn't there yet but the old one is, rename it (with its -wal and -shm journals)
     * so no data is lost.
     */
    static void keepOldDatabase(String dbUrl) {
        if (!dbUrl.startsWith("jdbc:sqlite:")) {
            return;
        }
        java.io.File db = new java.io.File(dbUrl.substring("jdbc:sqlite:".length()));
        if (db.exists() || !db.getName().startsWith("ershein")) {
            return;
        }
        java.io.File old = new java.io.File(db.getAbsoluteFile().getParentFile(),
                "ershak" + db.getName().substring("ershein".length()));
        if (!old.exists()) {
            return;
        }
        for (String ext : new String[] {"", "-wal", "-shm"}) {
            java.io.File from = new java.io.File(old.getPath() + ext);
            if (from.exists() && !from.renameTo(new java.io.File(db.getPath() + ext))) {
                throw new IllegalStateException("Could not rename " + from + " to the new database name.");
            }
        }
        System.out.println("  Database renamed: " + old + " -> " + db);
    }

    private static String env(String key, String fallback) {
        String v = com.ershein.util.Env.get(key);
        return v == null || v.isBlank() ? fallback : v;
    }
}

package utils;

/**
 * Settings from -D flags (mvn test -DbaseUrl=... -Dheadless=true).
 * Default: the app on your own laptop, started with run-for-automation.bat.
 */
public final class Config {
    private Config() {
    }

    private static String found;

    /**
     * -DbaseUrl=... if given. Otherwise finds Ershein on this laptop: it starts on 7070, but if another
     * program already uses 7070 it moves to 7071, 7072... (the black window says which one).
     */
    public static String baseUrl() {
        String set = System.getProperty("baseUrl");
        if (set != null && !set.isBlank()) {
            return set.replaceAll("/$", "");
        }
        if (found == null) {
            found = findLocalApp();
        }
        return found;
    }

    private static String findLocalApp() {
        java.net.http.HttpClient http = java.net.http.HttpClient.newBuilder()
                .connectTimeout(java.time.Duration.ofMillis(800)).build();
        for (int port = 7070; port < 7090; port++) {
            String url = "http://localhost:" + port;
            try {
                java.net.http.HttpResponse<String> r = http.send(java.net.http.HttpRequest.newBuilder(
                        java.net.URI.create(url + "/api/config")).timeout(java.time.Duration.ofSeconds(2)).build(),
                        java.net.http.HttpResponse.BodyHandlers.ofString());
                if (r.statusCode() == 200 && r.body().contains("demoLogin")) {
                    return url; // this is Ershein
                }
            } catch (Exception notErshein) {
                // nothing here or another program: try the next port
            }
        }
        return "http://localhost:7070";
    }

    public static boolean headless() {
        return Boolean.parseBoolean(System.getProperty("headless", "false"));
    }

    /** Optional: attach to a Chrome you already opened with --remote-debugging-port (e.g. 127.0.0.1:9222). */
    public static String debuggerAddress() {
        return System.getProperty("debuggerAddress", "");
    }

    /** The seeded officer. Accounts are private: pass them with -D or put them in automation/qa.properties (never committed). */
    public static String officerUser() {
        return required("officerUser");
    }

    public static String officerPassword() {
        return required("officerPassword");
    }

    private static java.util.Properties local;

    private static String required(String key) {
        String v = System.getProperty(key);
        if (v == null || v.isBlank()) {
            if (local == null) {
                local = new java.util.Properties();
                java.nio.file.Path f = java.nio.file.Path.of("qa.properties");
                if (java.nio.file.Files.exists(f)) {
                    try (var r = java.nio.file.Files.newBufferedReader(f)) {
                        local.load(r);
                    } catch (java.io.IOException e) {
                        throw new IllegalStateException(e);
                    }
                }
            }
            v = local.getProperty(key);
        }
        if (v == null || v.isBlank()) {
            v = fromAppFile(key);
        }
        if (v == null || v.isBlank()) {
            throw new IllegalStateException("Start the app with run-for-automation.bat first (it makes ershein-local.properties), or set " + key + " in automation/qa.properties");
        }
        return v;
    }

    private static java.util.Properties app;

    /**
     * No qa.properties? Read the passwords the app made on this laptop (ershein-local.properties,
     * next to ershein-test.db when you start it with run-for-automation.bat). Nothing is typed by hand.
     */
    private static String fromAppFile(String key) {
        if ("officerUser".equals(key)) {
            return "demo.admin";
        }
        String appKey = switch (key) {
            case "officerPassword" -> "officer.password";
            case "teamPassword" -> "team.password";
            case "teamPin" -> "demo.pin";
            default -> null;
        };
        if (appKey == null) {
            return null;
        }
        if (app == null) {
            app = new java.util.Properties();
            for (String f : new String[] {"../ershein-local.properties", "ershein-local.properties", "../data/ershein-local.properties"}) {
                java.nio.file.Path path = java.nio.file.Path.of(f);
                if (java.nio.file.Files.exists(path)) {
                    try (var r = java.nio.file.Files.newBufferedReader(path)) {
                        app.load(r);
                    } catch (java.io.IOException e) {
                        throw new IllegalStateException(e);
                    }
                    break;
                }
            }
        }
        return app.getProperty(appKey);
    }

    /** Password of the ready-made customers (demo, qa.*, sc.*). From qa.properties, never committed. */
    public static String teamPassword() {
        return required("teamPassword");
    }

    /** PIN of the ready-made customers. */
    public static String teamPin() {
        return required("teamPin");
    }

    /** Extra Chrome switches, comma separated (e.g. -DchromeArgs=--no-sandbox on a Linux server). */
    public static String[] chromeArgs() {
        String v = System.getProperty("chromeArgs", "").trim();
        return v.isEmpty() ? new String[0] : v.split(",");
    }

    public static String testerName() {
        return System.getProperty("tester", "Status 404");
    }
}

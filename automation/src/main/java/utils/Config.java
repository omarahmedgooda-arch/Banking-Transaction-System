package utils;

/**
 * Settings from -D flags (mvn test -DbaseUrl=... -Dheadless=true).
 * Default: the app on your own laptop, started with run-for-automation.bat.
 */
public final class Config {
    private Config() {
    }

    public static String baseUrl() {
        return System.getProperty("baseUrl", "http://localhost:7070").replaceAll("/$", "");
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
            throw new IllegalStateException("Start the app with run-for-automation.bat first (it makes ershak-local.properties), or set " + key + " in automation/qa.properties");
        }
        return v;
    }

    private static java.util.Properties app;

    /**
     * No qa.properties? Read the passwords the app made on this laptop (ershak-local.properties,
     * next to ershak-test.db when you start it with run-for-automation.bat). Nothing is typed by hand.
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
            for (String f : new String[] {"../ershak-local.properties", "ershak-local.properties", "../data/ershak-local.properties"}) {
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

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
            throw new IllegalStateException("Set " + key + " with -D" + key + "=... or in automation/qa.properties");
        }
        return v;
    }

    public static String testerName() {
        return System.getProperty("tester", "Status 404");
    }
}

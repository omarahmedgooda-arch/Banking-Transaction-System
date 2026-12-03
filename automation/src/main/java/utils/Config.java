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

    /** The seeded officer (no forced password change). Locally the password is the published demo one. */
    public static String officerUser() {
        return System.getProperty("officerUser", "auto.officer");
    }

    public static String officerPassword() {
        return System.getProperty("officerPassword", "Admin@2026");
    }

    public static String testerName() {
        return System.getProperty("tester", "Status 404");
    }
}

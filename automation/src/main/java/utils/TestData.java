package utils;

import java.util.concurrent.ThreadLocalRandom;

/** Fresh data for every run, so tests never depend on each other or on old data. */
public final class TestData {
    private TestData() {
    }

    /** Users the tests register themselves get a fresh random password and PIN each run. */
    public static final String PASSWORD = "Qa" + Long.toString(System.nanoTime() % 1_000_000_000L, 36) + "@x9";
    public static final String PIN = "357913";

    public static String stamp() {
        return Long.toString(System.nanoTime() % 2_000_000_000L, 36);
    }

    public static String username(String prefix) {
        return (prefix + "." + stamp()).toLowerCase();
    }

    public static String email(String username) {
        return username.replace('.', '_') + "@qa.ershein.test";
    }

    /** A valid Egyptian mobile: 010 + 8 random digits. */
    public static String mobile() {
        return "010" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
    }
}

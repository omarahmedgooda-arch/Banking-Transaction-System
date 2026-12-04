package utils;

import java.util.concurrent.ThreadLocalRandom;

/** Fresh data for every run, so tests never depend on each other or on old data. */
public final class TestData {
    private TestData() {
    }

    public static final String PASSWORD = "Ershak2026x";
    public static final String PIN = "246810";

    public static String stamp() {
        return Long.toString(System.nanoTime() % 2_000_000_000L, 36);
    }

    public static String username(String prefix) {
        return (prefix + "." + stamp()).toLowerCase();
    }

    public static String email(String username) {
        return username.replace('.', '_') + "@qa.ershak.test";
    }

    /** A valid Egyptian mobile: 010 + 8 random digits. */
    public static String mobile() {
        return "010" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
    }
}

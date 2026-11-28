package com.ershak.qa.utils;

import java.util.concurrent.ThreadLocalRandom;

/** Fresh, unique data for every run so tests never depend on each other. */
public final class TestData {
    private TestData() {}

    public static String stamp() { return Long.toString(System.currentTimeMillis() % 1_000_000_000L, 36); }

    public static String username(String prefix) { return (prefix + "." + stamp()).toLowerCase(); }

    public static String email(String username) { return username + "@qa.ershak.test"; }

    /** Valid Egyptian mobile: 010 + 8 random digits. */
    public static String mobile() {
        return "010" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
    }

    public static final String STRONG_PASSWORD = "Ershak2026";
}

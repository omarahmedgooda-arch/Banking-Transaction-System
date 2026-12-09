package com.ershein.util;

/**
 * Reads server settings from environment variables. Settings saved on the server before the app was renamed
 * (قرشك → قِرشين) still have the old prefix, so an ERSHEIN_ name that isn't set falls back to it.
 */
public final class Env {

    private static final String PREFIX = "ERSHEIN_";
    private static final String OLD_PREFIX = "ERSHAK_";

    private Env() {
    }

    public static String get(String name) {
        String v = System.getenv(name);
        if ((v == null || v.isBlank()) && name.startsWith(PREFIX)) {
            v = System.getenv(OLD_PREFIX + name.substring(PREFIX.length()));
        }
        return v;
    }
}

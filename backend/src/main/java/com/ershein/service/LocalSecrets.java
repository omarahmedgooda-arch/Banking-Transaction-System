package com.ershein.service;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Properties;

/**
 * Passwords and the seeded PIN never live in the code or on GitHub.
 * On a server they come from environment variables (ERSHEIN_ADMIN_PASSWORD, ERSHEIN_TEAM_PASSWORD, ERSHEIN_DEMO_PIN).
 * On a laptop without them, random ones are made once and kept in ershein-local.properties next to the app
 * (ignored by git), so they stay the same between runs.
 */
public final class LocalSecrets {

    private static final Path FILE = location();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static Properties props;

    private LocalSecrets() {
    }

    public static synchronized String get(String env, String key, boolean pin) {
        String v = com.ershein.util.Env.get(env);
        if (v != null && !v.isBlank()) {
            return v.trim();
        }
        if (props == null) {
            props = new Properties();
            if (Files.exists(FILE)) {
                try (Reader r = Files.newBufferedReader(FILE)) {
                    props.load(r);
                } catch (IOException e) {
                    System.err.println("[secrets] " + e.getMessage());
                }
            }
        }
        String stored = props.getProperty(key);
        if (stored == null) {
            stored = pin ? randomPin() : randomPassword();
            props.setProperty(key, stored);
            try (Writer w = Files.newBufferedWriter(FILE)) {
                props.store(w, "Ershein local passwords (made on this machine, never commit this file)");
            } catch (IOException e) {
                System.err.println("[secrets] " + e.getMessage());
            }
        }
        return stored;
    }

    /** True when this value came from the environment (a server), false when it is a local file one. */
    public static boolean fromEnv(String env) {
        String v = com.ershein.util.Env.get(env);
        return v != null && !v.isBlank();
    }

    /** Next to the SQLite database when there is one (so it survives redeploys on a volume), else the working folder. */
    private static Path location() {
        String override = System.getProperty("ershein.local");
        if (override != null) {
            return Path.of(override);
        }
        String db = com.ershein.util.Env.get("ERSHEIN_DB");
        if (db != null && db.startsWith("jdbc:sqlite:") && !db.contains(":memory:")) {
            Path parent = Path.of(db.substring("jdbc:sqlite:".length())).toAbsolutePath().getParent();
            if (parent != null) {
                return parent.resolve("ershein-local.properties");
            }
        }
        return Path.of("ershein-local.properties");
    }

    public static String file() {
        return FILE.toAbsolutePath().toString();
    }

    private static String randomPassword() {
        String up = "ABCDEFGHJKLMNPQRSTUVWXYZ";
        String low = "abcdefghijkmnpqrstuvwxyz";
        String dig = "23456789";
        StringBuilder sb = new StringBuilder();
        sb.append(up.charAt(RANDOM.nextInt(up.length())));
        for (int i = 0; i < 7; i++) {
            sb.append(low.charAt(RANDOM.nextInt(low.length())));
        }
        sb.append('@');
        for (int i = 0; i < 4; i++) {
            sb.append(dig.charAt(RANDOM.nextInt(dig.length())));
        }
        return sb.toString();
    }

    private static String randomPin() {
        while (true) {
            String p = String.format("%06d", RANDOM.nextInt(1_000_000));
            if (PinService.acceptable(p)) {
                return p;
            }
        }
    }
}

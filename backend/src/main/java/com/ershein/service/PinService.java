package com.ershein.service;

import com.ershein.db.Database;
import com.ershein.exception.NotFoundException;
import com.ershein.exception.ValidationException;
import com.ershein.model.User;
import com.ershein.security.PasswordHasher;
import com.ershein.util.BankClock;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The 6-digit transfer PIN (like InstaPay's IPN). Every transfer to another person asks for it.
 * Stored salted with PBKDF2, never in plain text. 3 wrong tries lock the PIN for 15 minutes.
 */
public class PinService {

    public static final int MAX_TRIES = 3;
    public static final long LOCK_MILLIS = 15 * 60_000L;

    private final Database db;
    private final Repositories repos;
    private final AuditService audit;
    private final NotificationService notifications;

    public PinService(Database db, Repositories repos, AuditService audit, NotificationService notifications) {
        this.db = db;
        this.repos = repos;
        this.audit = audit;
        this.notifications = notifications;
        db.inTransaction(c -> {
            try (var st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS user_pins (user_id INTEGER PRIMARY KEY REFERENCES users (id), "
                        + "pin_hash TEXT NOT NULL, salt TEXT NOT NULL, failed INTEGER NOT NULL DEFAULT 0, "
                        + "locked_until INTEGER NOT NULL DEFAULT 0, updated_at INTEGER NOT NULL)");
            }
            return null;
        });
    }

    private record Row(String hash, String salt, int failed, long lockedUntil) {
    }

    private static Row find(Connection c, long userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT pin_hash, salt, failed, locked_until FROM user_pins WHERE user_id = ?")) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new Row(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getLong(4)) : null;
            }
        }
    }

    public Map<String, Object> status(long userId) {
        return db.read(c -> {
            Row r = find(c, userId);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("set", r != null);
            m.put("lockedUntil", r != null && r.lockedUntil() > BankClock.nowMillis() ? r.lockedUntil() : 0);
            return m;
        });
    }

    public boolean hasPin(long userId) {
        return db.read(c -> find(c, userId) != null);
    }

    /** Creates or changes the PIN. Needs the login password, so a thief with an open phone can't change it. */
    public void set(long userId, String password, String pin) {
        validate(pin);
        db.inTransaction(c -> {
            User u = repos.users().findById(c, userId).orElseThrow(() -> new NotFoundException("User"));
            if (password == null || !PasswordHasher.verify(password, u.getSalt(), u.getPasswordHash())) {
                throw new ValidationException("WRONG_PASSWORD", "Your password is not correct.");
            }
            boolean existed = find(c, userId) != null;
            String salt = PasswordHasher.newSalt();
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO user_pins (user_id, pin_hash, salt, failed, locked_until, updated_at) VALUES (?, ?, ?, 0, 0, ?) "
                            + "ON CONFLICT(user_id) DO UPDATE SET pin_hash = excluded.pin_hash, salt = excluded.salt, "
                            + "failed = 0, locked_until = 0, updated_at = excluded.updated_at")) {
                ps.setLong(1, userId);
                ps.setString(2, PasswordHasher.hash(pin, salt));
                ps.setString(3, salt);
                ps.setLong(4, BankClock.nowMillis());
                ps.executeUpdate();
            }
            audit.append(c, u.getUsername(), existed ? "PIN_CHANGED" : "PIN_SET", "Transfer PIN " + (existed ? "changed" : "created"));
            notifications.notify(c, userId, "LOCK", existed ? "PIN changed" : "PIN created",
                    existed ? "Your transfer PIN was changed. If it wasn't you, call the bank now."
                            : "Your 6-digit transfer PIN is ready. Never share it with anyone.");
            return null;
        });
    }

    /** Throws if the PIN is missing, locked or wrong. A wrong try is saved even though the transfer stops. */
    public void check(long userId, String pin) {
        String outcome = db.inTransaction(c -> {
            Row r = find(c, userId);
            if (r == null) {
                return "NOT_SET";
            }
            long now = BankClock.nowMillis();
            if (r.lockedUntil() > now) {
                return "LOCKED";
            }
            if (pin != null && pin.matches("\\d{6}") && PasswordHasher.verify(pin, r.salt(), r.hash())) {
                if (r.failed() > 0) {
                    update(c, userId, 0, 0);
                }
                return "OK";
            }
            int failed = r.failed() + 1;
            String who = repos.users().findById(c, userId).map(User::getUsername).orElse("user " + userId);
            if (failed >= MAX_TRIES) {
                update(c, userId, 0, now + LOCK_MILLIS);
                audit.append(c, who, "PIN_LOCKED", "Wrong PIN " + MAX_TRIES + " times");
                notifications.notify(c, userId, "LOCK", "الحرص واجب",
                        "Wrong PIN 3 times. Transfers are paused for 15 minutes. If it wasn't you, change your password.");
                return "LOCKED_NOW";
            }
            update(c, userId, failed, 0);
            audit.append(c, who, "PIN_FAILED", (MAX_TRIES - failed) + " tries left");
            return "WRONG:" + (MAX_TRIES - failed);
        });
        switch (outcome) {
            case "OK" -> { }
            case "NOT_SET" -> throw new ValidationException("PIN_NOT_SET", "Create your 6-digit transfer PIN first.");
            case "LOCKED", "LOCKED_NOW" -> throw new ValidationException("PIN_LOCKED",
                    "Wrong PIN 3 times. Transfers are paused for 15 minutes.");
            default -> {
                int left = Integer.parseInt(outcome.substring(6));
                throw new ValidationException("PIN_WRONG", "Wrong PIN. " + left + (left == 1 ? " try" : " tries") + " left.");
            }
        }
    }

    /** The PIN seeded customers start with: ERSHEIN_DEMO_PIN on a server, a random local one otherwise. Never in the code. */
    public static String demoPin() {
        return LocalSecrets.get("ERSHEIN_DEMO_PIN", "demo.pin", true);
    }

    static boolean acceptable(String pin) {
        try {
            validate(pin);
            return true;
        } catch (ValidationException e) {
            return false;
        }
    }

    /** Gives seeded customers (e-mail at example.com) the demo PIN if they don't have one yet. */
    public void seedDemoPins() {
        db.inTransaction(c -> {
            // Once: the PIN used to be written in the code, so every seeded customer gets the private one instead.
            try (var st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS migrations (name TEXT PRIMARY KEY, ran_at INTEGER NOT NULL)");
                if (st.executeUpdate("INSERT OR IGNORE INTO migrations (name, ran_at) VALUES ('2026-12-private-demo-pin', "
                        + BankClock.nowMillis() + ")") == 1) {
                    st.executeUpdate("DELETE FROM user_pins WHERE user_id IN (SELECT id FROM users WHERE role = 'CUSTOMER' "
                            + "AND email LIKE '%@example.com')");
                }
            }
            // Once: a real person must choose their own PIN. Anyone who is not a seeded test account
            // (e-mail at example.com) but still has the seeded demo PIN gets it removed and creates their own.
            try (var st = c.createStatement()) {
                if (st.executeUpdate("INSERT OR IGNORE INTO migrations (name, ran_at) VALUES ('2026-12-own-pin', "
                        + BankClock.nowMillis() + ")") == 1) {
                    java.util.List<Long> drop = new java.util.ArrayList<>();
                    try (ResultSet rs = st.executeQuery("SELECT p.user_id, p.pin_hash, p.salt FROM user_pins p JOIN users u ON u.id = p.user_id "
                            + "WHERE u.role = 'CUSTOMER' AND u.email NOT LIKE '%@example.com'")) {
                        while (rs.next()) {
                            if (PasswordHasher.verify(demoPin(), rs.getString(3), rs.getString(2))) {
                                drop.add(rs.getLong(1));
                            }
                        }
                    }
                    for (long id : drop) {
                        st.executeUpdate("DELETE FROM user_pins WHERE user_id = " + id);
                    }
                    // Ready-made accounts not claimed yet: their person sets the PIN after the first login.
                    try (ResultSet t = c.createStatement().executeQuery(
                            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'profile_claims'")) {
                        if (t.next()) {
                            st.executeUpdate("DELETE FROM user_pins WHERE user_id IN (SELECT user_id FROM profile_claims WHERE done_at IS NULL)");
                        }
                    }
                }
            }
            // Ready-made accounts still waiting for their person (profile claim) get no PIN: the person sets it.
            boolean claims;
            try (ResultSet rs = c.createStatement().executeQuery(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'profile_claims'")) {
                claims = rs.next();
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT id FROM users WHERE role = 'CUSTOMER' AND email LIKE '%@example.com' "
                            + "AND id NOT IN (SELECT user_id FROM user_pins)"
                            + (claims ? " AND id NOT IN (SELECT user_id FROM profile_claims WHERE done_at IS NULL)" : ""));
                 ResultSet rs = ps.executeQuery()) {
                java.util.List<Long> ids = new java.util.ArrayList<>();
                while (rs.next()) {
                    ids.add(rs.getLong(1));
                }
                for (long id : ids) {
                    String salt = PasswordHasher.newSalt();
                    try (PreparedStatement ins = c.prepareStatement(
                            "INSERT INTO user_pins (user_id, pin_hash, salt, failed, locked_until, updated_at) VALUES (?, ?, ?, 0, 0, ?)")) {
                        ins.setLong(1, id);
                        ins.setString(2, PasswordHasher.hash(demoPin(), salt));
                        ins.setString(3, salt);
                        ins.setLong(4, BankClock.nowMillis());
                        ins.executeUpdate();
                    }
                }
            }
            return null;
        });
    }

    /** A ready-made account was just claimed by its person: they choose their own PIN. */
    public void clearForNewOwner(long userId) {
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM user_pins WHERE user_id = ?")) {
                ps.setLong(1, userId);
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** Officer reset (the customer forgot it): removes the PIN so the customer creates a new one. */
    public void reset(String adminName, long userId) {
        db.inTransaction(c -> {
            User u = repos.users().findById(c, userId).filter(x -> !x.isAdmin())
                    .orElseThrow(() -> new NotFoundException("Customer"));
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM user_pins WHERE user_id = ?")) {
                ps.setLong(1, userId);
                ps.executeUpdate();
            }
            audit.append(c, adminName, "PIN_RESET", u.getUsername() + " by officer");
            notifications.notify(c, userId, "LOCK", "PIN reset",
                    "A bank officer reset your transfer PIN. Create a new one before your next transfer.");
            return null;
        });
    }

    private static void update(Connection c, long userId, int failed, long lockedUntil) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE user_pins SET failed = ?, locked_until = ? WHERE user_id = ?")) {
            ps.setInt(1, failed);
            ps.setLong(2, lockedUntil);
            ps.setLong(3, userId);
            ps.executeUpdate();
        }
    }

    /** 6 digits, not all the same, not a straight run like 123456 or 654321. */
    static void validate(String pin) {
        if (pin == null || !pin.matches("\\d{6}")) {
            throw new ValidationException("PIN_FORMAT", "The PIN must be exactly 6 digits.");
        }
        if (pin.chars().distinct().count() == 1) {
            throw new ValidationException("PIN_WEAK", "Don't use the same digit 6 times.");
        }
        boolean up = true;
        boolean down = true;
        for (int i = 1; i < 6; i++) {
            int d = pin.charAt(i) - pin.charAt(i - 1);
            up &= d == 1;
            down &= d == -1;
        }
        if (up || down) {
            throw new ValidationException("PIN_WEAK", "Don't use a straight run like 123456.");
        }
    }
}

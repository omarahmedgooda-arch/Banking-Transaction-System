package com.ershein.service;

import com.ershein.db.Database;
import com.ershein.exception.ValidationException;
import com.ershein.model.User;
import com.ershein.security.PasswordHasher;
import com.ershein.util.BankClock;
import com.ershein.util.Validators;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A ready-made account handed to a person (the examiners): it already has months of history, and on first login the
 * person types their own e-mail and phone. A code goes to that e-mail; once it is entered the account is theirs and every
 * code and alert reaches them from then on. Without e-mail on the server the details are saved straight away.
 */
public class ProfileClaimService {

    private static final long CODE_MILLIS = 10 * 60_000L;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Database db;
    private final Repositories repos;
    private final MailService mail;
    private final AuditService audit;

    public ProfileClaimService(Database db, Repositories repos, MailService mail, AuditService audit) {
        this.db = db;
        this.repos = repos;
        this.mail = mail;
        this.audit = audit;
        db.inTransaction(c -> {
            try (var st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS profile_claims (user_id INTEGER PRIMARY KEY REFERENCES users (id), "
                        + "pending_email TEXT, pending_phone TEXT, code_hash TEXT, salt TEXT, expires_at INTEGER, "
                        + "tries INTEGER NOT NULL DEFAULT 0, done_at INTEGER)");
            }
            return null;
        });
    }

    /** Marks an account to be completed by its person at first login (used when seeding). */
    public void require(Connection c, long userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT OR IGNORE INTO profile_claims (user_id) VALUES (?)")) {
            ps.setLong(1, userId);
            ps.executeUpdate();
        }
    }

    public boolean needed(long userId) {
        return db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM profile_claims WHERE user_id = ? AND done_at IS NULL")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            }
        });
    }

    /** Step 1: their e-mail and phone. Sends a code to the e-mail (or saves at once when e-mail is off). */
    public Map<String, Object> start(long userId, String email, String phone) {
        if (!needed(userId)) {
            throw new ValidationException("Nothing to complete on this account.");
        }
        String cleanEmail = Validators.email(email);
        String cleanPhone = Validators.phone(phone);
        db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT id, email, phone FROM users WHERE id <> ?")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    String want = AuthService.canonical(cleanEmail);
                    while (rs.next()) {
                        if (AuthService.canonical(rs.getString(2)).equals(want)) {
                            throw new ValidationException("EMAIL_TAKEN", "An account with this email already exists.");
                        }
                        if (cleanPhone.equals(rs.getString(3))) {
                            throw new ValidationException("PHONE_TAKEN", "An account with this phone number already exists.");
                        }
                    }
                }
            }
            return null;
        });
        Map<String, Object> out = new LinkedHashMap<>();
        if (!mail.enabled()) {
            apply(userId, cleanEmail, cleanPhone);
            out.put("done", true);
            return out;
        }
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        String salt = PasswordHasher.newSalt();
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE profile_claims SET pending_email = ?, pending_phone = ?, "
                    + "code_hash = ?, salt = ?, expires_at = ?, tries = 0 WHERE user_id = ?")) {
                ps.setString(1, cleanEmail);
                ps.setString(2, cleanPhone);
                ps.setString(3, PasswordHasher.hash(code, salt));
                ps.setString(4, salt);
                ps.setLong(5, BankClock.nowMillis() + CODE_MILLIS);
                ps.setLong(6, userId);
                ps.executeUpdate();
            }
            return null;
        });
        mail.send(() -> cleanEmail, "Ershein: your code " + code,
                "Your Ershein code is " + code + ". It works for 10 minutes.\nكود قِرشين بتاعك: " + code + " (صالح 10 دقايق).");
        out.put("sent", true);
        out.put("emailHint", cleanEmail.replaceAll("(^.).*(@.*$)", "$1•••$2"));
        if ("true".equalsIgnoreCase(com.ershein.util.Env.get("ERSHEIN_TEST_MODE"))) {
            out.put("devCode", code);
        }
        return out;
    }

    /** Step 2: the code from the e-mail. */
    public Map<String, Object> verify(long userId, String code) {
        String[] pending = db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT pending_email, pending_phone, code_hash, salt, expires_at, tries "
                    + "FROM profile_claims WHERE user_id = ? AND done_at IS NULL")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next() || rs.getString(3) == null) {
                        throw new ValidationException("Start again: type your e-mail and phone.");
                    }
                    return new String[] {rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                            String.valueOf(rs.getLong(5)), String.valueOf(rs.getInt(6))};
                }
            }
        });
        if (BankClock.nowMillis() > Long.parseLong(pending[4]) || Integer.parseInt(pending[5]) >= 5) {
            throw new ValidationException("CODE_EXPIRED", "The code expired. Send a new one.");
        }
        if (code == null || !PasswordHasher.verify(code.trim(), pending[3], pending[2])) {
            db.inTransaction(c -> {
                try (PreparedStatement ps = c.prepareStatement("UPDATE profile_claims SET tries = tries + 1 WHERE user_id = ?")) {
                    ps.setLong(1, userId);
                    ps.executeUpdate();
                }
                return null;
            });
            throw new ValidationException("CODE_WRONG", "Wrong code.");
        }
        apply(userId, pending[0], pending[1]);
        return Map.of("done", true);
    }

    private volatile java.util.function.LongConsumer afterClaim = id -> { };

    /** Runs after the e-mail and phone are saved, e.g. to ask for the phone check on Telegram. */
    public void afterClaim(java.util.function.LongConsumer hook) {
        this.afterClaim = hook;
    }

    private void apply(long userId, String email, String phone) {
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE users SET email = ?, phone = ? WHERE id = ?")) {
                ps.setString(1, email);
                ps.setString(2, phone);
                ps.setLong(3, userId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement("UPDATE profile_claims SET done_at = ?, code_hash = NULL WHERE user_id = ?")) {
                ps.setLong(1, BankClock.nowMillis());
                ps.setLong(2, userId);
                ps.executeUpdate();
            }
            String who = repos.users().findById(c, userId).map(User::getUsername).orElse("user " + userId);
            audit.append(c, who, "PROFILE_CLAIMED", "e-mail and phone set by the account's person");
            return null;
        });
        afterClaim.accept(userId); // the phone is confirmed on Telegram, not by the e-mail code
    }
}

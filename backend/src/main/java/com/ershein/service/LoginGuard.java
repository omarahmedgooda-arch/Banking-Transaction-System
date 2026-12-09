package com.ershein.service;

import com.ershein.db.Database;
import com.ershein.exception.AuthenticationException;
import com.ershein.exception.NotFoundException;
import com.ershein.exception.ValidationException;
import com.ershein.model.User;
import com.ershein.security.Hashing;
import com.ershein.security.PasswordHasher;
import com.ershein.security.Totp;
import com.ershein.security.WebAuthn;
import com.ershein.util.BankClock;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The second step of logging in, like serious banking apps:
 * <ul>
 *   <li>New customers confirm their e-mail with a 6-digit code before the account works.</li>
 *   <li>A device you logged in from before is remembered (a random device token, stored hashed).</li>
 *   <li>A new device needs one more proof: a code sent by e-mail, an authenticator-app code,
 *       or a passkey (Face ID, fingerprint, Windows Hello).</li>
 * </ul>
 * It only switches on when real e-mail works (BREVO_API_KEY) or in ERSHEIN_TEST_MODE, so nobody is ever locked
 * out because a code had nowhere to go. Seeded demo and team accounts (example.com, ershein.bank) are exempt.
 */
public class LoginGuard {

    public static final boolean TEST_MODE = "true".equalsIgnoreCase(com.ershein.util.Env.get("ERSHEIN_TEST_MODE"));
    private static final long CODE_MILLIS = 10 * 60_000L;
    private static final int MAX_TRIES = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Database db;
    private final Repositories repos;
    private final AuditService audit;
    private final MailService mail;
    private final java.util.function.BiConsumer<Long, String> otherChannels;
    private volatile java.util.function.LongPredicate telegramLinked = id -> false;

    private static final class Challenge {
        final String id;
        final long userId;
        final String purpose; // VERIFY_EMAIL or LOGIN
        String codeHash;
        long expiresAt;
        long sentAt;
        int tries;
        String passkeyChallenge;

        Challenge(String id, long userId, String purpose) {
            this.id = id;
            this.userId = userId;
            this.purpose = purpose;
        }
    }

    private final Map<String, Challenge> challenges = new ConcurrentHashMap<>();
    private final Map<Long, String> pendingPasskey = new ConcurrentHashMap<>();

    public LoginGuard(Database db, Repositories repos, AuditService audit, MailService mail,
                      java.util.function.BiConsumer<Long, String> otherChannels) {
        this.db = db;
        this.repos = repos;
        this.audit = audit;
        this.mail = mail;
        this.otherChannels = otherChannels;
        db.inTransaction(c -> {
            try (var st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS email_checks (user_id INTEGER PRIMARY KEY REFERENCES users (id), "
                        + "verified INTEGER NOT NULL DEFAULT 0, verified_at INTEGER)");
                st.execute("CREATE TABLE IF NOT EXISTS trusted_devices (id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "user_id INTEGER NOT NULL REFERENCES users (id), token_hash TEXT NOT NULL UNIQUE, label TEXT, "
                        + "created_at INTEGER NOT NULL, last_used_at INTEGER NOT NULL)");
                st.execute("CREATE TABLE IF NOT EXISTS totp_secrets (user_id INTEGER PRIMARY KEY REFERENCES users (id), "
                        + "secret TEXT NOT NULL, enabled INTEGER NOT NULL DEFAULT 0)");
                st.execute("CREATE TABLE IF NOT EXISTS passkeys (id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "user_id INTEGER NOT NULL REFERENCES users (id), credential_id TEXT NOT NULL UNIQUE, "
                        + "public_key TEXT NOT NULL, sign_count INTEGER NOT NULL DEFAULT 0, label TEXT, created_at INTEGER NOT NULL)");
            }
            return null;
        });
    }

    /** E-mail codes can really be delivered (or local test mode shows them). */
    public boolean active() {
        return mail.enabled() || TEST_MODE;
    }

    public void telegramLinked(java.util.function.LongPredicate p) {
        this.telegramLinked = p;
    }

    /**
     * A new device must prove it's the customer when there is a way to reach them outside this screen:
     * e-mail, a linked Telegram, an authenticator app, or a passkey. Otherwise nobody gets locked out.
     */
    public boolean needsDeviceCheck(User u) {
        return active() || telegramLinked.test(u.getId()) || totpEnabled(u.getId()) || !passkeyIds(u.getId()).isEmpty();
    }

    public static boolean exempt(User u) {
        String e = u.getEmail() == null ? "" : u.getEmail();
        return u.isAdmin() || e.endsWith("@example.com") || e.endsWith("@ershein.bank");
    }

    // ------------------------------------------------------------------ e-mail check at sign-up

    /** Called right after registering: the account waits for the e-mail code. */
    public void requireEmailCheck(Connection c, long userId) throws SQLException {
        if (!active()) {
            return;
        }
        try (PreparedStatement ps = c.prepareStatement("INSERT OR REPLACE INTO email_checks (user_id, verified) VALUES (?, 0)")) {
            ps.setLong(1, userId);
            ps.executeUpdate();
        }
    }

    public void requireEmailCheck(long userId) {
        db.inTransaction(c -> {
            requireEmailCheck(c, userId);
            return null;
        });
    }

    public boolean emailVerified(long userId) {
        return db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT verified FROM email_checks WHERE user_id = ?")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    return !rs.next() || rs.getInt(1) == 1; // no row = account from before this check existed
                }
            }
        });
    }

    // ------------------------------------------------------------------ devices

    public boolean trusted(long userId, String deviceToken) {
        if (deviceToken == null || deviceToken.isBlank()) {
            return false;
        }
        return db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE trusted_devices SET last_used_at = ? WHERE user_id = ? AND token_hash = ?")) {
                ps.setLong(1, BankClock.nowMillis());
                ps.setLong(2, userId);
                ps.setString(3, Hashing.sha256(deviceToken));
                return ps.executeUpdate() == 1;
            }
        });
    }

    /** Remembers this device; returns the raw token the browser keeps. */
    public String trust(long userId, String label) {
        byte[] b = new byte[32];
        RANDOM.nextBytes(b);
        String token = WebAuthn.b64(b);
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO trusted_devices (user_id, token_hash, label, created_at, last_used_at) VALUES (?, ?, ?, ?, ?)")) {
                long now = BankClock.nowMillis();
                ps.setLong(1, userId);
                ps.setString(2, Hashing.sha256(token));
                ps.setString(3, label == null ? "Device" : label.substring(0, Math.min(label.length(), 60)));
                ps.setLong(4, now);
                ps.setLong(5, now);
                ps.executeUpdate();
            }
            audit.append(c, username(c, userId), "DEVICE_TRUSTED", label == null ? "Device" : label);
            return null;
        });
        return token;
    }

    // ------------------------------------------------------------------ challenges (the second step)

    /** Starts a second step and e-mails the code. Returns what the login screen needs. */
    public Map<String, Object> start(User u, String purpose) {
        Challenge ch = new Challenge(WebAuthn.b64(randomBytes(18)), u.getId(), purpose);
        challenges.put(ch.id, ch);
        cleanup();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("challengeId", ch.id);
        out.put("purpose", purpose);
        out.put("emailHint", hint(u.getEmail()));
        List<String> methods = new ArrayList<>();
        if (active()) {
            methods.add("email");
        }
        if (!"VERIFY_EMAIL".equals(purpose)) {
            if (telegramLinked.test(u.getId())) {
                methods.add("telegram");
            }
            if (totpEnabled(u.getId())) {
                methods.add("totp");
            }
            if (!passkeyIds(u.getId()).isEmpty()) {
                methods.add("passkey");
            }
        }
        out.put("methods", methods);
        String code = sendCode(ch, u);
        if (TEST_MODE && !mail.enabled()) {
            out.put("devCode", code); // local automation only: no real e-mail to read the code from
        }
        return out;
    }

    public Map<String, Object> resend(String challengeId) {
        Challenge ch = find(challengeId);
        if (PASSKEY_LOGIN.equals(ch.purpose)) {
            throw new ValidationException("PASSKEY_ONLY", "Use your fingerprint or Face ID for this step.");
        }
        if (BankClock.nowMillis() - ch.sentAt < 30_000) {
            throw new ValidationException("WAIT", "Wait 30 seconds before asking for a new code.");
        }
        User u = user(ch.userId);
        String code = sendCode(ch, u);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sent", true);
        if (TEST_MODE && !mail.enabled()) {
            out.put("devCode", code);
        }
        return out;
    }

    private String sendCode(Challenge ch, User u) {
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        ch.codeHash = Hashing.sha256(ch.id + ":" + code);
        ch.expiresAt = BankClock.nowMillis() + CODE_MILLIS;
        ch.sentAt = BankClock.nowMillis();
        ch.tries = 0;
        String what = "VERIFY_EMAIL".equals(ch.purpose) ? "to confirm your e-mail" : "to log in on a new device";
        String text = "Ershein code: " + code + " " + what + ". Valid 10 minutes. Never share it with anyone.\n"
                + "كود قرشين: " + code + " — ماتقولوش لحد. الحرص واجب";
        mail.send(u::getEmail, "VERIFY_EMAIL".equals(ch.purpose) ? "Confirm your e-mail · أكّد إيميلك"
                : "New login · دخول من جهاز جديد", text);
        otherChannels.accept(u.getId(), text);
        if (!mail.enabled()) {
            System.out.println("[login code] " + u.getUsername() + " " + code);
        }
        return code;
    }

    /** Checks an e-mail or authenticator code. Returns the user on success. */
    public User verifyCode(String challengeId, String method, String code) {
        Challenge ch = find(challengeId);
        if (PASSKEY_LOGIN.equals(ch.purpose)) {
            // No password was typed for this one, so only the passkey itself may finish it.
            throw new ValidationException("PASSKEY_ONLY", "Use your fingerprint or Face ID for this step.");
        }
        if (ch.tries >= MAX_TRIES) {
            challenges.remove(ch.id);
            throw new AuthenticationException("CODE_LOCKED", "Too many wrong codes. Log in again.");
        }
        boolean ok;
        if ("totp".equals(method)) {
            String secret = totpSecret(ch.userId, true);
            ok = secret != null && Totp.verify(secret, code, BankClock.nowMillis());
        } else {
            if (BankClock.nowMillis() > ch.expiresAt) {
                throw new AuthenticationException("CODE_EXPIRED", "The code expired. Ask for a new one.");
            }
            String clean = Totp.asciiDigits(code);
            ok = clean != null && ch.codeHash != null && Hashing.sha256(ch.id + ":" + clean).equals(ch.codeHash);
        }
        if (!ok) {
            ch.tries++;
            int left = MAX_TRIES - ch.tries;
            throw new AuthenticationException("WRONG_CODE", "Wrong code. " + left + (left == 1 ? " try" : " tries") + " left.");
        }
        challenges.remove(ch.id);
        return finish(ch);
    }

    static final String PASSKEY_LOGIN = "PASSKEY_LOGIN";

    /**
     * Login without the password: Face ID / fingerprint on a device that already holds a passkey for this user.
     * One answer for an unknown user and for a user with no passkey, so nobody learns which usernames exist.
     */
    public Map<String, Object> passkeyLoginStart(String username, String rpId) {
        String clean = username == null ? "" : username.trim().toLowerCase();
        User u = clean.isEmpty() ? null : db.read(c -> repos.users().findByUsername(c, clean)).orElse(null);
        List<String> ids = u == null ? List.of() : passkeyIds(u.getId());
        if (u == null || ids.isEmpty()) {
            throw new ValidationException("NO_PASSKEY", "No fingerprint is set up for this account. Log in with your password.");
        }
        if (u.isLocked(BankClock.nowMillis())) {
            throw new com.ershein.exception.AccountLockedException(u.getLockedUntil());
        }
        if (active() && !exempt(u) && !emailVerified(u.getId())) {
            throw new ValidationException("NO_PASSKEY", "Log in with your password first to confirm your e-mail.");
        }
        Challenge ch = new Challenge(WebAuthn.b64(randomBytes(18)), u.getId(), PASSKEY_LOGIN);
        ch.expiresAt = BankClock.nowMillis();
        ch.passkeyChallenge = WebAuthn.b64(randomBytes(32));
        cleanup();
        challenges.put(ch.id, ch);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("challengeId", ch.id);
        out.put("challenge", ch.passkeyChallenge);
        out.put("rpId", rpId);
        out.put("allowCredentials", ids);
        return out;
    }

    public Map<String, Object> passkeyOptions(String challengeId, String rpId) {
        Challenge ch = find(challengeId);
        ch.passkeyChallenge = WebAuthn.b64(randomBytes(32));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("challenge", ch.passkeyChallenge);
        out.put("rpId", rpId);
        out.put("allowCredentials", passkeyIds(ch.userId));
        return out;
    }

    public User verifyPasskey(String challengeId, String credentialId, String clientData, String authData,
                              String signature, String origin, String rpId) {
        Challenge ch = find(challengeId);
        if (ch.passkeyChallenge == null) {
            throw new ValidationException("PASSKEY_FAILED", "Start the passkey step again.");
        }
        String expected = ch.passkeyChallenge;
        ch.passkeyChallenge = null;
        checkAssertion(ch.userId, credentialId, clientData, authData, signature, expected, origin, rpId);
        challenges.remove(ch.id);
        return finish(ch);
    }

    // ----- confirming a payment with Face ID / fingerprint instead of the PIN

    private final Map<Long, String> pendingConfirm = new ConcurrentHashMap<>();

    /** Options to sign a payment with a passkey; {available:false} if the customer has none. */
    public Map<String, Object> confirmOptions(long userId, String rpId) {
        List<String> ids = passkeyIds(userId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("available", !ids.isEmpty());
        if (!ids.isEmpty()) {
            String challenge = WebAuthn.b64(randomBytes(32));
            pendingConfirm.put(userId, challenge);
            out.put("challenge", challenge);
            out.put("rpId", rpId);
            out.put("allowCredentials", ids);
        }
        return out;
    }

    /** Checks a passkey signature over the last confirm challenge; each challenge works once. */
    public void confirmWithPasskey(long userId, String credentialId, String clientData, String authData, String signature,
                                   String origin, String rpId) {
        String expected = pendingConfirm.remove(userId);
        if (expected == null) {
            throw new ValidationException("PASSKEY_FAILED", "Start the fingerprint check again.");
        }
        checkAssertion(userId, credentialId, clientData, authData, signature, expected, origin, rpId);
    }

    private void checkAssertion(long userId, String credentialId, String clientData, String authData, String signature,
                                String expected, String origin, String rpId) {
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT id, public_key, sign_count FROM passkeys WHERE user_id = ? AND credential_id = ?")) {
                ps.setLong(1, userId);
                ps.setString(2, credentialId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new ValidationException("PASSKEY_FAILED", "This passkey isn't linked to your account.");
                    }
                    long count = WebAuthn.verify(WebAuthn.b64(rs.getString(2)), rs.getLong(3), clientData, authData,
                            signature, expected, origin, rpId);
                    try (PreparedStatement up = c.prepareStatement("UPDATE passkeys SET sign_count = ? WHERE id = ?")) {
                        up.setLong(1, count);
                        up.setLong(2, rs.getLong(1));
                        up.executeUpdate();
                    }
                }
            }
            return null;
        });
    }

    private User finish(Challenge ch) {
        User u = user(ch.userId);
        db.inTransaction(c -> {
            if ("VERIFY_EMAIL".equals(ch.purpose)) {
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE email_checks SET verified = 1, verified_at = ? WHERE user_id = ?")) {
                    ps.setLong(1, BankClock.nowMillis());
                    ps.setLong(2, ch.userId);
                    ps.executeUpdate();
                }
                audit.append(c, u.getUsername(), "EMAIL_VERIFIED", u.getEmail());
            } else if (PASSKEY_LOGIN.equals(ch.purpose)) {
                audit.append(c, u.getUsername(), "LOGIN", "Logged in with Face ID / fingerprint");
            } else {
                audit.append(c, u.getUsername(), "LOGIN_2FA", "Second step passed on a new device");
            }
            return null;
        });
        return u;
    }

    // ------------------------------------------------------------------ security settings

    public Map<String, Object> overview(long userId) {
        return db.read(c -> {
            Map<String, Object> out = new LinkedHashMap<>();
            List<Map<String, Object>> devices = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT id, label, created_at, last_used_at FROM trusted_devices WHERE user_id = ? ORDER BY last_used_at DESC")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        devices.add(Map.of("id", rs.getLong(1), "label", String.valueOf(rs.getString(2)),
                                "createdAt", rs.getLong(3), "lastUsedAt", rs.getLong(4)));
                    }
                }
            }
            List<Map<String, Object>> keys = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT id, label, created_at FROM passkeys WHERE user_id = ? ORDER BY id")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        keys.add(Map.of("id", rs.getLong(1), "label", String.valueOf(rs.getString(2)), "createdAt", rs.getLong(3)));
                    }
                }
            }
            out.put("active", active());
            out.put("devices", devices);
            out.put("passkeys", keys);
            out.put("totp", totpSecret(c, userId, true) != null);
            return out;
        });
    }

    /** Staff action: every remembered device of a customer is forgotten (each needs the second step again). */
    public int forgetAllDevices(String adminName, long userId) {
        return db.inTransaction(c -> {
            int n;
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM trusted_devices WHERE user_id = ?")) {
                ps.setLong(1, userId);
                n = ps.executeUpdate();
            }
            audit.append(c, adminName, "DEVICES_FORGOTTEN", username(c, userId) + ": " + n + " device(s)");
            return n;
        });
    }

    public void removeDevice(long userId, long id) {
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM trusted_devices WHERE id = ? AND user_id = ?")) {
                ps.setLong(1, id);
                ps.setLong(2, userId);
                if (ps.executeUpdate() == 0) {
                    throw new NotFoundException("Device");
                }
            }
            audit.append(c, username(c, userId), "DEVICE_REMOVED", "Device " + id);
            return null;
        });
    }

    public Map<String, Object> totpSetup(long userId) {
        String secret = Totp.newSecret();
        User u = user(userId);
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT OR REPLACE INTO totp_secrets (user_id, secret, enabled) VALUES (?, ?, 0)")) {
                ps.setLong(1, userId);
                ps.setString(2, secret);
                ps.executeUpdate();
            }
            return null;
        });
        return Map.of("secret", secret, "uri", Totp.uri(secret, u.getUsername()));
    }

    public void totpEnable(long userId, String code) {
        String secret = totpSecret(userId, false);
        if (secret == null || !Totp.verify(secret, code, BankClock.nowMillis())) {
            throw new ValidationException("WRONG_CODE", "That code doesn't match. Check the time on your phone and try again.");
        }
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE totp_secrets SET enabled = 1 WHERE user_id = ?")) {
                ps.setLong(1, userId);
                ps.executeUpdate();
            }
            audit.append(c, username(c, userId), "TOTP_ENABLED", "Authenticator app linked");
            return null;
        });
    }

    public void totpDisable(long userId, String password) {
        checkPassword(userId, password);
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM totp_secrets WHERE user_id = ?")) {
                ps.setLong(1, userId);
                ps.executeUpdate();
            }
            audit.append(c, username(c, userId), "TOTP_DISABLED", "Authenticator app removed");
            return null;
        });
    }

    public Map<String, Object> passkeyCreateOptions(long userId, String rpId) {
        User u = user(userId);
        String challenge = WebAuthn.b64(randomBytes(32));
        pendingPasskey.put(userId, challenge);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("challenge", challenge);
        out.put("rp", Map.of("id", rpId, "name", "Ershein"));
        out.put("user", Map.of("id", WebAuthn.b64(("ershein-" + userId).getBytes()), "name", u.getUsername(),
                "displayName", u.getFullName()));
        out.put("excludeCredentials", passkeyIds(userId));
        return out;
    }

    public void passkeyRegister(long userId, String clientData, String attestation, String label, String origin, String rpId) {
        String challenge = pendingPasskey.remove(userId);
        if (challenge == null) {
            throw new ValidationException("PASSKEY_FAILED", "Start adding the passkey again.");
        }
        WebAuthn.Credential cred = WebAuthn.register(clientData, attestation, challenge, origin, rpId);
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO passkeys (user_id, credential_id, public_key, sign_count, label, created_at) VALUES (?, ?, ?, ?, ?, ?)")) {
                ps.setLong(1, userId);
                ps.setString(2, cred.credentialId());
                ps.setString(3, WebAuthn.b64(cred.cosePublicKey()));
                ps.setLong(4, cred.signCount());
                ps.setString(5, label == null || label.isBlank() ? "Passkey" : label.trim().substring(0, Math.min(label.trim().length(), 40)));
                ps.setLong(6, BankClock.nowMillis());
                ps.executeUpdate();
            }
            audit.append(c, username(c, userId), "PASSKEY_ADDED", label == null ? "Passkey" : label);
            return null;
        });
    }

    public void removePasskey(long userId, long id) {
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM passkeys WHERE id = ? AND user_id = ?")) {
                ps.setLong(1, id);
                ps.setLong(2, userId);
                if (ps.executeUpdate() == 0) {
                    throw new NotFoundException("Passkey");
                }
            }
            audit.append(c, username(c, userId), "PASSKEY_REMOVED", "Passkey " + id);
            return null;
        });
    }

    // ------------------------------------------------------------------ helpers

    private boolean totpEnabled(long userId) {
        return totpSecret(userId, true) != null;
    }

    private String totpSecret(long userId, boolean enabledOnly) {
        return db.read(c -> totpSecret(c, userId, enabledOnly));
    }

    private static String totpSecret(Connection c, long userId, boolean enabledOnly) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT secret, enabled FROM totp_secrets WHERE user_id = ?")) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || (enabledOnly && rs.getInt(2) != 1)) {
                    return null;
                }
                return rs.getString(1);
            }
        }
    }

    private List<String> passkeyIds(long userId) {
        return db.read(c -> {
            List<String> ids = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT credential_id FROM passkeys WHERE user_id = ?")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        ids.add(rs.getString(1));
                    }
                }
            }
            return ids;
        });
    }

    private void checkPassword(long userId, String password) {
        User u = user(userId);
        if (password == null || !PasswordHasher.verify(password, u.getSalt(), u.getPasswordHash())) {
            throw new ValidationException("WRONG_PASSWORD", "Your password is not correct.");
        }
    }

    private Challenge find(String id) {
        Challenge ch = id == null ? null : challenges.get(id);
        if (ch == null || BankClock.nowMillis() > ch.expiresAt + CODE_MILLIS) {
            throw new AuthenticationException("CHALLENGE_EXPIRED", "This step expired. Log in again.");
        }
        return ch;
    }

    private void cleanup() {
        long now = BankClock.nowMillis();
        challenges.values().removeIf(c -> c.expiresAt != 0 && now > c.expiresAt + CODE_MILLIS);
    }

    private User user(long id) {
        return db.read(c -> repos.users().findById(c, id)).orElseThrow(() -> new NotFoundException("User"));
    }

    private String username(Connection c, long id) throws SQLException {
        return repos.users().findById(c, id).map(User::getUsername).orElse("user " + id);
    }

    private static byte[] randomBytes(int n) {
        byte[] b = new byte[n];
        RANDOM.nextBytes(b);
        return b;
    }

    /** omarahmed@gmail.com -> om*******@gmail.com */
    static String hint(String email) {
        if (email == null || !email.contains("@")) {
            return "";
        }
        String[] p = email.split("@", 2);
        String name = p[0];
        String shown = name.length() <= 2 ? name.substring(0, 1) : name.substring(0, 2);
        return shown + "*".repeat(Math.max(3, name.length() - shown.length())) + "@" + p[1];
    }
}

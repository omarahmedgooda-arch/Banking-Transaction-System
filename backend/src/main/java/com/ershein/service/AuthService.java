package com.ershein.service;

import com.ershein.db.Database;
import com.ershein.exception.AccountLockedException;
import com.ershein.exception.AuthenticationException;
import com.ershein.exception.NotFoundException;
import com.ershein.exception.ValidationException;
import com.ershein.model.Role;
import com.ershein.model.User;
import com.ershein.security.PasswordHasher;
import com.ershein.security.Session;
import com.ershein.security.SessionManager;
import com.ershein.util.BankClock;
import com.ershein.util.Validators;

/** Registration, login with lockout ("El talta tabta"), logout and password changes. */
public class AuthService {

    public record LoginResult(Session session, User user) {
    }

    private enum Outcome { SUCCESS, WRONG_PASSWORD, JUST_LOCKED, ALREADY_LOCKED, UNKNOWN_USER }

    private record Attempt(Outcome outcome, User user) {
    }

    private final Database db;
    private final Repositories repos;
    private final SettingsService settings;
    private final AuditService audit;
    private final NotificationService notifications;
    private final SessionManager sessions;

    public AuthService(Database db, Repositories repos, SettingsService settings, AuditService audit,
                       NotificationService notifications, SessionManager sessions) {
        this.db = db;
        this.repos = repos;
        this.settings = settings;
        this.audit = audit;
        this.notifications = notifications;
        this.sessions = sessions;
    }

    public User register(String fullName, String email, String phone, String username, String password) {
        String name = Validators.required(fullName, "Full name");
        String cleanEmail = Validators.email(email);
        String cleanPhone = Validators.phone(phone);
        String cleanUsername = Validators.username(username);
        Validators.password(password);

        return db.inTransaction(c -> {
            if (repos.users().existsByUsername(c, cleanUsername)) {
                throw new ValidationException("USERNAME_TAKEN", "That username is already taken. Try another.");
            }
            if (repos.users().existsByEmail(c, cleanEmail) || canonicalTaken(c, cleanEmail)) {
                throw new ValidationException("EMAIL_TAKEN", "An account with this email already exists.");
            }
            if (repos.users().existsByPhone(c, cleanPhone)) {
                throw new ValidationException("PHONE_TAKEN", "An account with this phone number already exists.");
            }
            User u = new User(name, cleanEmail, cleanPhone, cleanUsername, Role.CUSTOMER);
            setPassword(u, password);
            u.setCreatedAt(BankClock.nowMillis());
            repos.users().insert(c, u);
            audit.append(c, cleanUsername, "REGISTER", "New customer " + name);
            notifications.notify(c, u.getId(), "WELCOME", "Welcome to Ershein",
                    "Open your first account to start. Save piece by piece, and we'll keep it safe.",
                    "أهلاً بيك في قرشين", "افتح أول حساب علشان تبدأ. حط القرش عالقرش، واحنا نحرسه.");
            return u;
        });
    }

    /** Same inbox, different spelling: Gmail ignores dots, and "+anything" is an alias everywhere. */
    static String canonical(String email) {
        String[] p = email.toLowerCase().split("@", 2);
        if (p.length < 2) {
            return email;
        }
        String local = p[0];
        String domain = p[1].equals("googlemail.com") ? "gmail.com" : p[1];
        int plus = local.indexOf('+');
        if (plus >= 0) {
            local = local.substring(0, plus);
        }
        if (domain.equals("gmail.com")) {
            local = local.replace(".", "");
        }
        return local + "@" + domain;
    }

    private static boolean canonicalTaken(java.sql.Connection c, String email) throws java.sql.SQLException {
        String want = canonical(email);
        try (var ps = c.prepareStatement("SELECT email FROM users");
             var rs = ps.executeQuery()) {
            while (rs.next()) {
                if (canonical(rs.getString(1)).equals(want)) {
                    return true;
                }
            }
        }
        return false;
    }

    public LoginResult login(String username, String password) {
        User u = authenticate(username, password);
        return new LoginResult(sessions.create(u), u);
    }

    /** Checks the password (with lockout) without starting a session; a second step may follow. */
    private static final String DUMMY_SALT = PasswordHasher.newSalt();
    private static final String DUMMY_HASH = PasswordHasher.hash("not-a-real-password", DUMMY_SALT);

    public User authenticate(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            throw new AuthenticationException("INVALID_CREDENTIALS", "Enter your username and password.");
        }
        String cleanUsername = username.trim().toLowerCase();
        BankSettings s = settings.current();

        // The failed-attempt counter must be saved even when the login fails,
        // so the decision is committed first and the error is thrown afterwards.
        Attempt attempt = db.inTransaction(c -> {
            User u = repos.users().findByUsername(c, cleanUsername).orElse(null);
            long now = BankClock.nowMillis();
            if (u == null) {
                // Hash anyway, so an unknown username takes as long as a wrong password (no username probing by time).
                PasswordHasher.verify(password, DUMMY_SALT, DUMMY_HASH);
                audit.append(c, cleanUsername, "LOGIN_FAILED", "Unknown username");
                return new Attempt(Outcome.UNKNOWN_USER, null);
            }
            if (u.isLocked(now)) {
                return new Attempt(Outcome.ALREADY_LOCKED, u);
            }
            if (!PasswordHasher.verify(password, u.getSalt(), u.getPasswordHash())) {
                u.setFailedAttempts(u.getFailedAttempts() + 1);
                if (u.getFailedAttempts() >= s.maxFailedLogins()) {
                    u.setFailedAttempts(0);
                    u.setLockedUntil(now + s.lockMinutes() * 60_000L);
                    repos.users().updateLoginState(c, u);
                    audit.append(c, u.getUsername(), "USER_LOCKED",
                            s.maxFailedLogins() + " wrong passwords in a row");
                    notifications.notify(c, u.getId(), "LOCK", "التالتة تابتة",
                            "Someone typed your password wrong " + s.maxFailedLogins()
                                    + " times. We locked your login for " + s.lockMinutes() + " minutes.");
                    return new Attempt(Outcome.JUST_LOCKED, u);
                }
                repos.users().updateLoginState(c, u);
                audit.append(c, u.getUsername(), "LOGIN_FAILED", "Wrong password (" + u.getFailedAttempts() + ")");
                return new Attempt(Outcome.WRONG_PASSWORD, u);
            }
            u.setFailedAttempts(0);
            u.setLockedUntil(0);
            repos.users().updateLoginState(c, u);
            audit.append(c, u.getUsername(), "LOGIN", "Logged in");
            return new Attempt(Outcome.SUCCESS, u);
        });

        return switch (attempt.outcome()) {
            case SUCCESS -> attempt.user();
            case ALREADY_LOCKED, JUST_LOCKED -> throw new AccountLockedException(attempt.user().getLockedUntil());
            // One message for both, so nobody can tell from the answer whether a username exists (LOG-1).
            case WRONG_PASSWORD, UNKNOWN_USER -> throw new AuthenticationException("INVALID_CREDENTIALS",
                    "Wrong username or password.");
        };
    }

    public void logout(String token) {
        sessions.invalidate(token);
    }

    public User me(long userId) {
        return db.read(c -> repos.users().findById(c, userId)).orElseThrow(() -> new NotFoundException("User"));
    }

    public void changePassword(long userId, String currentPassword, String newPassword) {
        Validators.password(newPassword);
        db.inTransaction(c -> {
            User u = repos.users().findById(c, userId).orElseThrow(() -> new NotFoundException("User"));
            if (currentPassword == null || !PasswordHasher.verify(currentPassword, u.getSalt(), u.getPasswordHash())) {
                throw new ValidationException("WRONG_PASSWORD", "Your current password is not correct.");
            }
            if (currentPassword.equals(newPassword)) {
                throw new ValidationException("SAME_PASSWORD", "Choose a password different from the current one.");
            }
            setPassword(u, newPassword);
            u.setMustChangePassword(false);
            repos.users().updatePassword(c, u);
            audit.append(c, u.getUsername(), "PASSWORD_CHANGED", "Password changed");
            return null;
        });
    }

    static void setPassword(User u, String password) {
        String salt = PasswordHasher.newSalt();
        u.setSalt(salt);
        u.setPasswordHash(PasswordHasher.hash(password, salt));
    }
}

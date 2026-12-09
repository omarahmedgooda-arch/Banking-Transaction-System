package com.ershein.service;

import com.ershein.db.Database;
import com.ershein.exception.InvalidAmountException;
import com.ershein.exception.NotFoundException;
import com.ershein.exception.ValidationException;
import com.ershein.model.Transaction;
import com.ershein.model.User;
import com.ershein.security.Hashing;
import com.ershein.util.BankClock;
import com.ershein.util.Money;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Money in and out the way real banks do it, instead of a "deposit" button that makes money appear:
 * <ul>
 *   <li><b>Cash deposit</b>: the customer gets a reference, pays cash at a branch or Fawry-style outlet, and a bank
 *       teller confirms it in the officer console. Only then does the balance go up.</li>
 *   <li><b>Card top-up</b>: a (test) debit card, confirmed with a 3-D Secure code sent outside the app.</li>
 *   <li><b>Cardless ATM withdrawal</b>: the money is held and a 6-digit code (valid 30 minutes) is used at the ATM
 *       together with the customer's mobile number.</li>
 * </ul>
 * Card numbers are never stored: only the last 4 digits.
 */
public class CashService {

    private static final long CASH_DEPOSIT_MILLIS = 48 * 3600_000L;
    private static final long ATM_MILLIS = 30 * 60_000L;
    private static final long CARD_OTP_MILLIS = 5 * 60_000L;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final BigDecimal MAX_CARD = new BigDecimal("50000");
    private static final BigDecimal MAX_ATM = new BigDecimal("20000");

    private final Database db;
    private final Repositories repos;
    private final SettingsService settings;
    private final AuditService audit;
    private final NotificationService notifications;
    private final TransactionService transactions;

    public CashService(Database db, Repositories repos, SettingsService settings, AuditService audit,
                       NotificationService notifications, TransactionService transactions) {
        this.db = db;
        this.repos = repos;
        this.settings = settings;
        this.audit = audit;
        this.notifications = notifications;
        this.transactions = transactions;
        db.inTransaction(c -> {
            try (var st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS cash_requests (id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "user_id INTEGER NOT NULL REFERENCES users (id), account_id INTEGER NOT NULL REFERENCES accounts (id), "
                        + "kind TEXT NOT NULL, amount TEXT NOT NULL, reference TEXT NOT NULL UNIQUE, code_hash TEXT, "
                        + "card_last4 TEXT, status TEXT NOT NULL, created_at INTEGER NOT NULL, expires_at INTEGER NOT NULL, "
                        + "done_at INTEGER, done_by TEXT, transaction_id INTEGER)");
            }
            return null;
        });
    }

    public record Request(long id, long userId, long accountId, String kind, BigDecimal amount, String reference,
                          String cardLast4, String status, long createdAt, long expiresAt, Long transactionId) {
    }

    // ------------------------------------------------------------------ cash deposit (teller confirms)

    public Request cashDeposit(long userId, long accountId, BigDecimal raw) {
        BigDecimal amount = checkAmount(raw, settings.current().maxDeposit());
        return db.inTransaction(c -> {
            AccountService.requireOwned(c, repos, settings.current(), userId, accountId).ensureActive();
            String ref = "D" + digits(9);
            long id = insert(c, userId, accountId, "CASH_DEPOSIT", amount, ref, null, null, CASH_DEPOSIT_MILLIS);
            audit.append(c, username(c, userId), "CASH_DEPOSIT_REQUESTED", ref + " " + Money.format(amount));
            return find(c, id);
        });
    }

    /** Teller in the officer console: the customer paid this reference in cash. */
    public Request confirmCash(String officer, String reference, BigDecimal receivedAmount) {
        return db.inTransaction(c -> {
            Request r = byReference(c, reference == null ? "" : reference.trim().toUpperCase());
            if (!"CASH_DEPOSIT".equals(r.kind()) || !"PENDING".equals(r.status())) {
                throw new ValidationException("NOT_PENDING", "This reference isn't waiting for cash.");
            }
            if (BankClock.nowMillis() > r.expiresAt()) {
                setStatus(c, r.id(), "EXPIRED", officer, null);
                throw new ValidationException("EXPIRED", "This reference expired. The customer needs a new one.");
            }
            if (receivedAmount == null || receivedAmount.compareTo(r.amount()) != 0) {
                throw new ValidationException("AMOUNT_MISMATCH", "The cash must match the reference amount: " + Money.format(r.amount()) + ".");
            }
            return finishDeposit(c, r, "Cash deposit " + r.reference(), officer);
        });
    }

    // ------------------------------------------------------------------ card top-up (3-D Secure code)

    public Request cardTopUp(long userId, long accountId, BigDecimal raw, String cardNumber, String expiry, String cvv) {
        BigDecimal amount = checkAmount(raw, MAX_CARD);
        String card = cardNumber == null ? "" : cardNumber.replaceAll("[\\s-]", "");
        if (!card.matches("\\d{16}") || !luhn(card)) {
            throw new ValidationException("CARD_INVALID", "Card number is not valid.");
        }
        if (expiry == null || !expiry.matches("(0[1-9]|1[0-2])/\\d{2}") || expired(expiry)) {
            throw new ValidationException("CARD_EXPIRED", "Check the card expiry date (MM/YY).");
        }
        if (cvv == null || !cvv.matches("\\d{3}")) {
            throw new ValidationException("CARD_CVV", "CVV is the 3 digits on the back of the card.");
        }
        if (card.equals("4000000000000002")) {
            throw new ValidationException("CARD_DECLINED", "The bank declined this card. Try another card.");
        }
        if (!card.startsWith("4242") && !card.startsWith("5555")) {
            throw new ValidationException("CARD_TEST_ONLY", "Demo: use a test card like 4242 4242 4242 4242.");
        }
        return db.inTransaction(c -> {
            AccountService.requireOwned(c, repos, settings.current(), userId, accountId).ensureActive();
            String ref = "C" + digits(9);
            String code = digits(6);
            long id = insert(c, userId, accountId, "CARD_TOPUP", amount, ref, Hashing.sha256(ref + ":" + code),
                    card.substring(12), CARD_OTP_MILLIS);
            notifications.sms(c, userId, "3-D Secure code " + code + " to add " + Money.format(amount)
                    + " from card •••• " + card.substring(12) + " to Ershein. Valid 5 minutes. Never share it.");
            return find(c, id);
        });
    }

    public Request confirmCard(long userId, long requestId, String code) {
        return db.inTransaction(c -> {
            Request r = find(c, requestId);
            if (r.userId() != userId || !"CARD_TOPUP".equals(r.kind())) {
                throw new NotFoundException("Request");
            }
            if (!"PENDING".equals(r.status())) {
                throw new ValidationException("NOT_PENDING", "This top-up is not waiting for a code.");
            }
            if (BankClock.nowMillis() > r.expiresAt()) {
                setStatus(c, r.id(), "EXPIRED", null, null);
                throw new ValidationException("EXPIRED", "The code expired. Start the top-up again.");
            }
            if (code == null || !Hashing.sha256(r.reference() + ":" + code.trim()).equals(codeHash(c, r.id()))) {
                throw new ValidationException("WRONG_CODE", "Wrong code.");
            }
            return finishDeposit(c, r, "Card top-up •••• " + r.cardLast4(), null);
        });
    }

    // ------------------------------------------------------------------ cardless ATM withdrawal

    /** Set at start-up: true when the customer's mobile number is not confirmed (they went on without Telegram). */
    volatile java.util.function.LongPredicate phoneUnverified = id -> false;

    /** Returns the request plus the plain code (shown once to the customer, like bank apps do). */
    public Map<String, Object> atmCode(long userId, long accountId, BigDecimal raw) {
        if (phoneUnverified.test(userId)) {
            throw new ValidationException("PHONE_NOT_VERIFIED",
                    "The ATM uses your mobile number. Confirm it on Telegram first (Security → Link Telegram).");
        }
        BigDecimal amount = checkAmount(raw, MAX_ATM);
        if (amount.remainder(new BigDecimal("100")).signum() != 0) {
            throw new InvalidAmountException("ATMs give 100-pound notes: choose a multiple of 100.");
        }
        return db.inTransaction(c -> {
            transactions.placeAtmHold(c, userId, accountId, amount);
            String ref = "A" + digits(9);
            String code = digits(6);
            long id = insert(c, userId, accountId, "ATM_WITHDRAW", amount, ref, Hashing.sha256(ref + ":" + code), null, ATM_MILLIS);
            audit.append(c, username(c, userId), "ATM_CODE_CREATED", ref + " " + Money.format(amount));
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("request", find(c, id));
            out.put("code", code);
            return out;
        });
    }

    /** The simulated ATM: mobile number + code. Public (no login), like a real ATM. */
    public Request atmDispense(String phone, String code) {
        return db.inTransaction(c -> {
            String p = phone == null ? "" : phone.replaceAll("\\s", "");
            User u = repos.users().findByPhone(c, p)
                    .filter(x -> !phoneUnverified.test(x.getId())) // an unconfirmed number can't be used at the ATM
                    .orElseThrow(() -> new ValidationException("ATM_REFUSED", "Wrong mobile number or code."));
            for (Request r : list(c, u.getId(), "ATM_WITHDRAW", "PENDING")) {
                if (code != null && Hashing.sha256(r.reference() + ":" + code.trim()).equals(codeHash(c, r.id()))) {
                    if (BankClock.nowMillis() > r.expiresAt()) {
                        transactions.releaseAtmHold(c, r.accountId(), r.amount());
                        setStatus(c, r.id(), "EXPIRED", null, null);
                        throw new ValidationException("EXPIRED", "This code expired. The money is back in the account.");
                    }
                    Transaction t = transactions.completeAtm(c, u.getId(), r.accountId(), r.amount(), "ATM cardless withdrawal " + r.reference());
                    setStatus(c, r.id(), "DONE", "ATM", t.getId());
                    notifications.notify(c, u.getId(), "RECEIVED", "Cash withdrawn",
                            Money.format(r.amount()) + " was withdrawn at the ATM with code " + r.reference() + ".");
                    return find(c, r.id());
                }
            }
            audit.append(c, u.getUsername(), "ATM_FAILED", "Wrong ATM code");
            throw new ValidationException("ATM_REFUSED", "Wrong mobile number or code.");
        });
    }

    public Request cancel(long userId, long requestId) {
        return db.inTransaction(c -> {
            Request r = find(c, requestId);
            if (r.userId() != userId || !"PENDING".equals(r.status())) {
                throw new ValidationException("NOT_PENDING", "Only a waiting request can be cancelled.");
            }
            if ("ATM_WITHDRAW".equals(r.kind())) {
                transactions.releaseAtmHold(c, r.accountId(), r.amount());
            }
            setStatus(c, r.id(), "CANCELLED", null, null);
            return find(c, r.id());
        });
    }

    /** The customer's waiting and recent requests; expired ATM codes give their hold back first. */
    public List<Request> mine(long userId) {
        return db.inTransaction(c -> {
            expireAtm(c, userId);
            return list(c, userId, null, null);
        });
    }

    /** Teller view: cash deposits waiting for payment. */
    public List<Request> pendingCash() {
        return db.read(c -> list(c, null, "CASH_DEPOSIT", "PENDING"));
    }

    // ------------------------------------------------------------------ helpers

    private Request finishDeposit(Connection c, Request r, String note, String officer) throws SQLException {
        String prev = null;
        // deposit() opens its own transaction; run the same steps inline instead.
        var s = settings.current();
        var account = repos.accounts().findById(c, r.accountId(), s).orElseThrow();
        account.ensureActive();
        account.credit(r.amount());
        repos.accounts().update(c, account);
        Transaction t = transactions.recordDeposit(c, r.userId(), account.getId(), r.amount(), note);
        setStatus(c, r.id(), "DONE", officer, t.getId());
        audit.append(c, officer == null ? username(c, r.userId()) : officer, "DEPOSIT",
                t.getReference() + " " + Money.format(r.amount()) + " " + note);
        notifications.notify(c, r.userId(), "RECEIVED", "Money added",
                Money.format(r.amount()) + " was added to " + account.getMaskedNumber() + " (" + note + ").");
        return find(c, r.id());
    }

    private void expireAtm(Connection c, long userId) throws SQLException {
        for (Request r : list(c, userId, "ATM_WITHDRAW", "PENDING")) {
            if (BankClock.nowMillis() > r.expiresAt()) {
                transactions.releaseAtmHold(c, r.accountId(), r.amount());
                setStatus(c, r.id(), "EXPIRED", null, null);
            }
        }
    }

    private static BigDecimal checkAmount(BigDecimal raw, BigDecimal max) {
        BigDecimal a = Money.requirePositive(raw);
        if (a.compareTo(max) > 0) {
            throw new InvalidAmountException("The most you can do at once is " + Money.format(max) + ".");
        }
        return a;
    }

    private long insert(Connection c, long userId, long accountId, String kind, BigDecimal amount, String ref,
                        String codeHash, String last4, long validMillis) throws SQLException {
        long now = BankClock.nowMillis();
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO cash_requests (user_id, account_id, kind, amount, reference, "
                + "code_hash, card_last4, status, created_at, expires_at) VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, ?)",
                java.sql.Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, userId);
            ps.setLong(2, accountId);
            ps.setString(3, kind);
            ps.setString(4, amount.toPlainString());
            ps.setString(5, ref);
            ps.setString(6, codeHash);
            ps.setString(7, last4);
            ps.setLong(8, now);
            ps.setLong(9, now + validMillis);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                k.next();
                return k.getLong(1);
            }
        }
    }

    private static void setStatus(Connection c, long id, String status, String by, Long txId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE cash_requests SET status = ?, done_at = ?, done_by = ?, transaction_id = ? WHERE id = ?")) {
            ps.setString(1, status);
            ps.setLong(2, BankClock.nowMillis());
            ps.setString(3, by);
            if (txId == null) {
                ps.setNull(4, java.sql.Types.INTEGER);
            } else {
                ps.setLong(4, txId);
            }
            ps.setLong(5, id);
            ps.executeUpdate();
        }
    }

    private static String codeHash(Connection c, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT code_hash FROM cash_requests WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    private static final String COLS = "id, user_id, account_id, kind, amount, reference, card_last4, status, created_at, expires_at, transaction_id";

    private static Request row(ResultSet rs) throws SQLException {
        long tx = rs.getLong(11);
        return new Request(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getString(4), new BigDecimal(rs.getString(5)),
                rs.getString(6), rs.getString(7), rs.getString(8), rs.getLong(9), rs.getLong(10), rs.wasNull() ? null : tx);
    }

    private static Request find(Connection c, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT " + COLS + " FROM cash_requests WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new NotFoundException("Request");
                }
                return row(rs);
            }
        }
    }

    private static Request byReference(Connection c, String ref) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT " + COLS + " FROM cash_requests WHERE reference = ?")) {
            ps.setString(1, ref);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new NotFoundException("Reference");
                }
                return row(rs);
            }
        }
    }

    private static List<Request> list(Connection c, Long userId, String kind, String status) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT " + COLS + " FROM cash_requests WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (userId != null) {
            sql.append(" AND user_id = ?");
            args.add(userId);
        }
        if (kind != null) {
            sql.append(" AND kind = ?");
            args.add(kind);
        }
        if (status != null) {
            sql.append(" AND status = ?");
            args.add(status);
        }
        sql.append(" ORDER BY id DESC LIMIT 50");
        try (PreparedStatement ps = c.prepareStatement(sql.toString())) {
            for (int i = 0; i < args.size(); i++) {
                ps.setObject(i + 1, args.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<Request> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(row(rs));
                }
                return out;
            }
        }
    }

    private String username(Connection c, long id) throws SQLException {
        return repos.users().findById(c, id).map(User::getUsername).orElse("user " + id);
    }

    private static String digits(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(RANDOM.nextInt(10));
        }
        return sb.toString();
    }

    static boolean luhn(String n) {
        int sum = 0;
        boolean alt = false;
        for (int i = n.length() - 1; i >= 0; i--) {
            int d = n.charAt(i) - '0';
            if (alt) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            sum += d;
            alt = !alt;
        }
        return sum % 10 == 0;
    }

    private static boolean expired(String mmyy) {
        int m = Integer.parseInt(mmyy.substring(0, 2));
        int y = 2000 + Integer.parseInt(mmyy.substring(3));
        var now = BankClock.now();
        return y < now.getYear() || (y == now.getYear() && m < now.getMonthValue());
    }
}

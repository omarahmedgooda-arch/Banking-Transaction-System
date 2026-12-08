package com.ershein.service;

import com.ershein.coach.CoachService;
import com.ershein.coach.ExpenseSource;
import com.ershein.db.Database;
import com.ershein.exception.NotFoundException;
import com.ershein.exception.ValidationException;
import com.ershein.model.Account;
import com.ershein.model.AccountType;
import com.ershein.model.Transaction;
import com.ershein.model.User;
import com.ershein.util.BankClock;
import com.ershein.util.Money;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * "Ershein card": a virtual debit card on the customer's current account, for paying online.
 * The numbers are hidden until the customer confirms with the PIN or a passkey. The card can be frozen,
 * given a monthly limit, closed to online shopping, or replaced. A payment holds the money, sends a 3-D Secure
 * code outside the app (SMS inbox, Telegram, e-mail), and is charged only when that code is entered.
 * Card numbers start with 9 (a test range), pass the Luhn check, and are not real network cards.
 */
public class CardService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String PREFIX = "981820";
    private static final long OTP_MILLIS = 5 * 60_000L;
    private static final int MAX_OTP_TRIES = 3;
    private static final BigDecimal MAX_PAYMENT = new BigDecimal("20000");

    private final Database db;
    private final Repositories repos;
    private final SettingsService settings;
    private final AuditService audit;
    private final NotificationService notifications;
    private final TransactionService transactions;
    private final CoachService coach;

    public CardService(Database db, Repositories repos, SettingsService settings, AuditService audit,
                       NotificationService notifications, TransactionService transactions, CoachService coach) {
        this.db = db;
        this.repos = repos;
        this.settings = settings;
        this.audit = audit;
        this.notifications = notifications;
        this.transactions = transactions;
        this.coach = coach;
        db.inTransaction(c -> {
            try (var st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS cards (id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER NOT NULL REFERENCES users (id), "
                        + "account_id INTEGER NOT NULL REFERENCES accounts (id), number TEXT NOT NULL UNIQUE, expiry TEXT NOT NULL, "
                        + "cvv TEXT NOT NULL, status TEXT NOT NULL, monthly_limit TEXT, online INTEGER NOT NULL DEFAULT 1, "
                        + "created_at INTEGER NOT NULL, closed_at INTEGER)");
                st.execute("CREATE TABLE IF NOT EXISTS card_payments (id INTEGER PRIMARY KEY AUTOINCREMENT, card_id INTEGER NOT NULL, "
                        + "user_id INTEGER NOT NULL, merchant TEXT NOT NULL, amount TEXT NOT NULL, status TEXT NOT NULL, reason TEXT, "
                        + "code_hash TEXT, tries INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL, expires_at INTEGER, "
                        + "done_at INTEGER, transaction_id INTEGER)");
            }
            return null;
        });
    }

    // ------------------------------------------------------------ the card

    /** The customer's active (or frozen) card, created on first visit for their current account. */
    public Map<String, Object> mine(long userId) {
        return db.inTransaction(c -> view(c, current(c, userId, true), false));
    }

    /** Full number, expiry and CVV; the caller already checked the PIN or passkey. */
    public Map<String, Object> reveal(long userId) {
        return db.inTransaction(c -> {
            Map<String, Object> card = current(c, userId, false);
            audit.append(c, username(c, userId), "CARD_REVEALED", "Card •••• " + last4((String) card.get("number")));
            return view(c, card, true);
        });
    }

    public Map<String, Object> setFrozen(long userId, boolean frozen) {
        return db.inTransaction(c -> {
            Map<String, Object> card = current(c, userId, false);
            update(c, (Long) card.get("id"), "status", frozen ? "FROZEN" : "ACTIVE");
            audit.append(c, username(c, userId), frozen ? "CARD_FROZEN" : "CARD_UNFROZEN", "Card •••• " + last4((String) card.get("number")));
            notifications.notify(c, userId, "INFO", frozen ? "Card frozen" : "Card working again",
                    frozen ? "Your Ershein card is frozen. Every payment will be declined until you unfreeze it."
                            : "Your Ershein card works again.",
                    frozen ? "الكارت اتجمّد" : "الكارت اشتغل تاني",
                    frozen ? "كارت قرشين متجمّد. أي عملية دفع هتترفض لحد ما تفكّه." : "كارت قرشين اشتغل تاني.");
            return view(c, current(c, userId, false), false);
        });
    }

    public Map<String, Object> setLimits(long userId, BigDecimal monthlyLimit, boolean online) {
        if (monthlyLimit != null && (monthlyLimit.signum() < 0 || monthlyLimit.compareTo(new BigDecimal("1000000")) > 0)) {
            throw new ValidationException("Pick a monthly limit between 0 and 1,000,000.");
        }
        return db.inTransaction(c -> {
            Map<String, Object> card = current(c, userId, false);
            try (PreparedStatement ps = c.prepareStatement("UPDATE cards SET monthly_limit = ?, online = ? WHERE id = ?")) {
                ps.setString(1, monthlyLimit == null || monthlyLimit.signum() == 0 ? null : Money.of(monthlyLimit).toPlainString());
                ps.setInt(2, online ? 1 : 0);
                ps.setLong(3, (Long) card.get("id"));
                ps.executeUpdate();
            }
            audit.append(c, username(c, userId), "CARD_LIMITS", "limit=" + monthlyLimit + " online=" + online);
            return view(c, current(c, userId, false), false);
        });
    }

    /** Staff action on a customer's card: FREEZE, UNFREEZE or CLOSE (closed for good; the customer can get a new one). */
    public Map<String, Object> adminAction(String adminName, long userId, String action) {
        String a = action == null ? "" : action.trim().toUpperCase();
        return db.inTransaction(c -> {
            Map<String, Object> card = current(c, userId, false);
            long id = (Long) card.get("id");
            String last = last4((String) card.get("number"));
            switch (a) {
                case "FREEZE" -> update(c, id, "status", "FROZEN");
                case "UNFREEZE" -> update(c, id, "status", "ACTIVE");
                case "CLOSE" -> {
                    try (PreparedStatement ps = c.prepareStatement("UPDATE cards SET status = 'CLOSED', closed_at = ? WHERE id = ?")) {
                        ps.setLong(1, BankClock.nowMillis());
                        ps.setLong(2, id);
                        ps.executeUpdate();
                    }
                }
                default -> throw new ValidationException("Pick freeze, unfreeze or close.");
            }
            audit.append(c, adminName, "CARD_" + a + "_BY_STAFF", username(c, userId) + " •••• " + last);
            notifications.notify(c, userId, "FREEZE".equals(a) || "CLOSE".equals(a) ? "HOLD" : "INFO",
                    "CLOSE".equals(a) ? "البنك قفل الكارت" : "FREEZE".equals(a) ? "البنك جمّد الكارت" : "الكارت اشتغل تاني",
                    "Ershein staff " + ("CLOSE".equals(a) ? "closed" : "FREEZE".equals(a) ? "froze" : "unfroze") + " your card •••• " + last
                            + ("UNFREEZE".equals(a) ? "." : ". Call us or open the app if you need help."));
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("status", "CLOSE".equals(a) ? "CLOSED" : "FREEZE".equals(a) ? "FROZEN" : "ACTIVE");
            out.put("last4", last);
            return out;
        });
    }

    /** Closes the card for good and issues a new number (e.g. the numbers leaked). */
    public Map<String, Object> replace(long userId) {
        return db.inTransaction(c -> {
            Map<String, Object> old = current(c, userId, false);
            try (PreparedStatement ps = c.prepareStatement("UPDATE cards SET status = 'CLOSED', closed_at = ? WHERE id = ?")) {
                ps.setLong(1, BankClock.nowMillis());
                ps.setLong(2, (Long) old.get("id"));
                ps.executeUpdate();
            }
            Map<String, Object> fresh = issue(c, userId, (Long) old.get("accountId"));
            try (PreparedStatement ps = c.prepareStatement("UPDATE cards SET monthly_limit = ?, online = ? WHERE id = ?")) {
                ps.setString(1, (String) old.get("monthlyLimitRaw"));
                ps.setInt(2, Boolean.TRUE.equals(old.get("online")) ? 1 : 0);
                ps.setLong(3, (Long) fresh.get("id"));
                ps.executeUpdate();
            }
            audit.append(c, username(c, userId), "CARD_REPLACED", "•••• " + last4((String) old.get("number"))
                    + " → •••• " + last4((String) fresh.get("number")));
            notifications.notify(c, userId, "INFO", "New card", "Your old card •••• " + last4((String) old.get("number"))
                    + " is closed. The new one ends in " + last4((String) fresh.get("number")) + ".",
                    "كارت جديد", "الكارت القديم •••• " + last4((String) old.get("number"))
                    + " اتقفل. الجديد آخره " + last4((String) fresh.get("number")) + ".");
            return view(c, current(c, userId, false), false);
        });
    }

    public List<Map<String, Object>> payments(long userId) {
        return db.read(c -> {
            List<Map<String, Object>> out = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT p.id, p.merchant, p.amount, p.status, p.reason, p.created_at, k.number "
                    + "FROM card_payments p JOIN cards k ON k.id = p.card_id WHERE p.user_id = ? ORDER BY p.id DESC LIMIT 30")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("id", rs.getLong(1));
                        m.put("merchant", rs.getString(2));
                        m.put("amount", new BigDecimal(rs.getString(3)));
                        m.put("status", rs.getString(4));
                        m.put("reason", rs.getString(5));
                        m.put("createdAt", rs.getLong(6));
                        m.put("last4", last4(rs.getString(7)));
                        out.add(m);
                    }
                }
            }
            return out;
        });
    }

    // ------------------------------------------------------------ paying online (the demo shop is the merchant)

    /**
     * A merchant sends the card details. Declines are recorded with a reason; an accepted payment holds the
     * money and sends a 3-D Secure code to the card owner.
     */
    public Map<String, Object> pay(String merchant, String number, String expiry, String cvv, BigDecimal rawAmount) {
        String m = merchant == null || merchant.isBlank() ? "Online shop" : merchant.trim().substring(0, Math.min(merchant.trim().length(), 40));
        String num = number == null ? "" : number.replaceAll("[\\s-]", "");
        if (!num.matches("\\d{16}") || !CashService.luhn(num)) {
            throw new ValidationException("CARD_INVALID", "Check the card number.");
        }
        BigDecimal amount = Money.requirePositive(rawAmount);
        if (amount.compareTo(MAX_PAYMENT) > 0) {
            throw new ValidationException("CARD_DECLINED", "The most for one card payment is " + Money.format(MAX_PAYMENT) + ".");
        }
        Map<String, Object> result = db.inTransaction(c -> {
            Map<String, Object> card = byNumber(c, num);
            if (card == null) {
                throw new ValidationException("CARD_DECLINED", "Card declined.");
            }
            long cardId = (Long) card.get("id");
            long userId = (Long) card.get("userId");
            String decline = null;
            if ("CLOSED".equals(card.get("status"))) {
                decline = "Card closed";
            } else if (!String.valueOf(card.get("expiry")).equals(expiry == null ? "" : expiry.trim())
                    || !String.valueOf(card.get("cvv")).equals(cvv == null ? "" : cvv.trim())) {
                decline = "Wrong expiry or CVV";
            } else if (YearMonth.parse("20" + ((String) card.get("expiry")).substring(3) + "-" + ((String) card.get("expiry")).substring(0, 2))
                    .isBefore(YearMonth.from(BankClock.now()))) {
                decline = "Card expired";
            } else if ("FROZEN".equals(card.get("status"))) {
                decline = "Card frozen";
            } else if (!Boolean.TRUE.equals(card.get("online"))) {
                decline = "Online payments are off";
            } else if (card.get("monthlyLimitRaw") != null) {
                BigDecimal limit = new BigDecimal((String) card.get("monthlyLimitRaw"));
                if (spentThisMonth(c, cardId).add(amount).compareTo(limit) > 0) {
                    decline = "Monthly card limit";
                }
            }
            if (decline != null) {
                long id = insertPayment(c, cardId, userId, m, amount, "DECLINED", decline, null);
                notifications.notify(c, userId, "INFO", "Card payment declined",
                        m + " tried to charge " + Money.format(amount) + " on card •••• " + last4(num) + ": declined (" + decline + ").",
                        "عملية اترفضت على الكارت",
                        m + " حاول يسحب " + Money.format(amount) + " من الكارت •••• " + last4(num) + "، واترفضت (" + declineAr(decline) + ").");
                audit.append(c, "card", "CARD_DECLINED", "payment " + id + " " + decline);
                return Map.<String, Object>of("declined", decline); // recorded; the error is thrown after commit
            }
            // Holds the money (checks balance, account status and the daily spending limit).
            transactions.placeAtmHold(c, userId, (Long) card.get("accountId"), amount);
            String code = String.format("%06d", RANDOM.nextInt(1_000_000));
            long id = insertPayment(c, cardId, userId, m, amount, "PENDING_3DS", null, sha(code));
            notifications.sms(c, userId, "Ershein card: " + code + " is your code to pay " + Money.format(amount) + " to " + m
                    + " with card •••• " + last4(num) + ". If this wasn't you, don't share it and freeze your card.");
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("paymentId", id);
            out.put("status", "PENDING_3DS");
            out.put("message", "We sent a code to the card owner's phone.");
            if (TEST_MODE) {
                out.put("devCode", code);
            }
            return out;
        });
        if (result.containsKey("declined")) {
            throw new ValidationException("CARD_DECLINED", "Card declined: " + result.get("declined") + ".");
        }
        return result;
    }

    private static final boolean TEST_MODE = "true".equalsIgnoreCase(com.ershein.util.Env.get("ERSHEIN_TEST_MODE"));

    /** The 3-D Secure step: the right code charges the card; three wrong codes or 5 minutes cancel it. */
    public Map<String, Object> confirm(long paymentId, String code) {
        Map<String, Object> r = db.inTransaction(c -> {
            Map<String, Object> p = payment(c, paymentId);
            if (p == null || !"PENDING_3DS".equals(p.get("status"))) {
                throw new ValidationException("CARD_DECLINED", "This payment is no longer waiting for a code.");
            }
            long userId = (Long) p.get("userId");
            long accountId = (Long) p.get("accountId");
            BigDecimal amount = (BigDecimal) p.get("amount");
            if (BankClock.nowMillis() > (Long) p.get("expiresAt")) {
                transactions.releaseAtmHold(c, accountId, amount);
                finish(c, paymentId, "DECLINED", "Code expired", null);
                return Map.<String, Object>of("status", "DECLINED", "message", "The code expired. Start the payment again.");
            }
            if (code == null || !sha(code.trim()).equals(p.get("codeHash"))) {
                int tries = (Integer) p.get("tries") + 1;
                if (tries >= MAX_OTP_TRIES) {
                    transactions.releaseAtmHold(c, accountId, amount);
                    finish(c, paymentId, "DECLINED", "Wrong code 3 times", null);
                    notifications.notify(c, userId, "HOLD", "Card payment stopped",
                            "A payment of " + Money.format(amount) + " to " + p.get("merchant")
                                    + " was stopped after 3 wrong codes. If it wasn't you, freeze your card.",
                            "محاولة دفع اتوقفت",
                            "عملية دفع بـ " + Money.format(amount) + " لـ " + p.get("merchant")
                                    + " اتوقفت بعد 3 أكواد غلط. لو مش إنت، جمّد الكارت.");
                    return Map.<String, Object>of("status", "DECLINED", "message", "Wrong code 3 times. The payment was cancelled.");
                }
                try (PreparedStatement ps = c.prepareStatement("UPDATE card_payments SET tries = ? WHERE id = ?")) {
                    ps.setInt(1, tries);
                    ps.setLong(2, paymentId);
                    ps.executeUpdate();
                }
                return Map.<String, Object>of("status", "PENDING_3DS", "message", "Wrong code. " + (MAX_OTP_TRIES - tries) + (MAX_OTP_TRIES - tries == 1 ? " try" : " tries") + " left.");
            }
            Transaction t = transactions.completeAtm(c, userId, accountId, amount, "Card payment · " + p.get("merchant"));
            finish(c, paymentId, "PAID", null, t.getId());
            notifications.notify(c, userId, "INFO", "Card payment", "You paid " + Money.format(amount) + " to " + p.get("merchant")
                    + " with card •••• " + p.get("last4") + ".",
                    "دفعت بالكارت", "دفعت " + Money.format(amount) + " لـ " + p.get("merchant")
                    + " بالكارت •••• " + p.get("last4") + ".");
            Map<String, Object> ok = new LinkedHashMap<>();
            ok.put("status", "PAID");
            ok.put("message", "Payment done.");
            ok.put("reference", t.getReference());
            ok.put("userId", userId);
            ok.put("merchant", p.get("merchant"));
            ok.put("amount", amount);
            return ok;
        });
        if ("PAID".equals(r.get("status"))) {
            // Logged in the coach automatically, like a bank SMS would be.
            try {
                Long cat = coach.categoryForMerchant((String) r.get("merchant"));
                if (cat != null) {
                    coach.addExpense((Long) r.get("userId"), cat, (BigDecimal) r.get("amount"), "Ershein card",
                            (String) r.get("merchant"), ExpenseSource.BANK, null);
                }
            } catch (RuntimeException e) {
                System.err.println("[card] expense not logged: " + e.getMessage());
            }
            Map<String, Object> out = new LinkedHashMap<>(r);
            out.remove("userId");
            return out;
        }
        return r;
    }

    // ------------------------------------------------------------ helpers

    private Map<String, Object> current(Connection c, long userId, boolean create) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(CARD_COLS + " WHERE user_id = ? AND status <> 'CLOSED' ORDER BY id DESC LIMIT 1")) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return card(rs);
                }
            }
        }
        if (!create) {
            throw new NotFoundException("Card");
        }
        Account acc = null;
        for (Account a : repos.accounts().findByUser(c, userId, settings.current())) {
            if (a.getType() == AccountType.CURRENT && "ACTIVE".equals(String.valueOf(a.getStatus()))) {
                acc = a;
                break;
            }
        }
        if (acc == null) {
            throw new ValidationException("NO_CURRENT_ACCOUNT", "Open a current account first. The card spends from it.");
        }
        Map<String, Object> card = issue(c, userId, acc.getId());
        audit.append(c, username(c, userId), "CARD_ISSUED", "Card •••• " + last4((String) card.get("number")));
        return card;
    }

    private Map<String, Object> issue(Connection c, long userId, long accountId) throws SQLException {
        String number;
        do {
            StringBuilder sb = new StringBuilder(PREFIX);
            while (sb.length() < 15) {
                sb.append(RANDOM.nextInt(10));
            }
            number = sb.append(checkDigit(sb.toString())).toString();
        } while (byNumber(c, number) != null);
        YearMonth exp = YearMonth.from(BankClock.now()).plusYears(4);
        String expiry = String.format("%02d/%02d", exp.getMonthValue(), exp.getYear() % 100);
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO cards (user_id, account_id, number, expiry, cvv, status, created_at) "
                + "VALUES (?, ?, ?, ?, ?, 'ACTIVE', ?)")) {
            ps.setLong(1, userId);
            ps.setLong(2, accountId);
            ps.setString(3, number);
            ps.setString(4, expiry);
            ps.setString(5, String.format("%03d", RANDOM.nextInt(1000)));
            ps.setLong(6, BankClock.nowMillis());
            ps.executeUpdate();
        }
        return byNumber(c, number);
    }

    private Map<String, Object> view(Connection c, Map<String, Object> card, boolean full) throws SQLException {
        String number = (String) card.get("number");
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("id", card.get("id"));
        v.put("holder", repos.users().findById(c, (Long) card.get("userId")).map(User::getFullName).orElse("").toUpperCase());
        v.put("last4", last4(number));
        v.put("number", full ? number.replaceAll("(\\d{4})(?=\\d)", "$1 ") : "•••• •••• •••• " + last4(number));
        v.put("expiry", card.get("expiry"));
        if (full) {
            v.put("cvv", card.get("cvv"));
        }
        v.put("status", card.get("status"));
        v.put("online", card.get("online"));
        v.put("monthlyLimit", card.get("monthlyLimitRaw") == null ? null : new BigDecimal((String) card.get("monthlyLimitRaw")));
        v.put("spentThisMonth", spentThisMonth(c, (Long) card.get("id")));
        Account a = repos.accounts().findById(c, (Long) card.get("accountId"), settings.current()).orElse(null);
        v.put("account", a == null ? null : a.getMaskedNumber());
        return v;
    }

    private static final String CARD_COLS = "SELECT id, user_id, account_id, number, expiry, cvv, status, monthly_limit, online FROM cards";

    private static Map<String, Object> card(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", rs.getLong(1));
        m.put("userId", rs.getLong(2));
        m.put("accountId", rs.getLong(3));
        m.put("number", rs.getString(4));
        m.put("expiry", rs.getString(5));
        m.put("cvv", rs.getString(6));
        m.put("status", rs.getString(7));
        m.put("monthlyLimitRaw", rs.getString(8));
        m.put("online", rs.getInt(9) == 1);
        return m;
    }

    private static Map<String, Object> byNumber(Connection c, String number) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(CARD_COLS + " WHERE number = ?")) {
            ps.setString(1, number);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? card(rs) : null;
            }
        }
    }

    private static BigDecimal spentThisMonth(Connection c, long cardId) throws SQLException {
        long from = BankClock.startOfMonth();
        BigDecimal total = BigDecimal.ZERO;
        try (PreparedStatement ps = c.prepareStatement("SELECT amount FROM card_payments WHERE card_id = ? AND created_at >= ? "
                + "AND status IN ('PAID', 'PENDING_3DS')")) {
            ps.setLong(1, cardId);
            ps.setLong(2, from);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    total = total.add(new BigDecimal(rs.getString(1)));
                }
            }
        }
        return Money.of(total);
    }

    private static long insertPayment(Connection c, long cardId, long userId, String merchant, BigDecimal amount, String status,
                                      String reason, String codeHash) throws SQLException {
        long now = BankClock.nowMillis();
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO card_payments (card_id, user_id, merchant, amount, status, reason, "
                + "code_hash, created_at, expires_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", java.sql.Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, cardId);
            ps.setLong(2, userId);
            ps.setString(3, merchant);
            ps.setString(4, amount.toPlainString());
            ps.setString(5, status);
            ps.setString(6, reason);
            ps.setString(7, codeHash);
            ps.setLong(8, now);
            ps.setLong(9, now + OTP_MILLIS);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                k.next();
                return k.getLong(1);
            }
        }
    }

    private static Map<String, Object> payment(Connection c, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT p.user_id, k.account_id, p.amount, p.status, p.code_hash, p.tries, "
                + "p.expires_at, p.merchant, k.number FROM card_payments p JOIN cards k ON k.id = p.card_id WHERE p.id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("userId", rs.getLong(1));
                m.put("accountId", rs.getLong(2));
                m.put("amount", new BigDecimal(rs.getString(3)));
                m.put("status", rs.getString(4));
                m.put("codeHash", rs.getString(5));
                m.put("tries", rs.getInt(6));
                m.put("expiresAt", rs.getLong(7));
                m.put("merchant", rs.getString(8));
                m.put("last4", last4(rs.getString(9)));
                return m;
            }
        }
    }

    private static void finish(Connection c, long id, String status, String reason, Long txId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE card_payments SET status = ?, reason = ?, done_at = ?, transaction_id = ? WHERE id = ?")) {
            ps.setString(1, status);
            ps.setString(2, reason);
            ps.setLong(3, BankClock.nowMillis());
            if (txId == null) {
                ps.setNull(4, java.sql.Types.INTEGER);
            } else {
                ps.setLong(4, txId);
            }
            ps.setLong(5, id);
            ps.executeUpdate();
        }
    }

    private static void update(Connection c, long id, String column, String value) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE cards SET " + column + " = ? WHERE id = ?")) { // column is a constant
            ps.setString(1, value);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    private String username(Connection c, long userId) throws SQLException {
        return repos.users().findById(c, userId).map(User::getUsername).orElse("user " + userId);
    }

    private static String last4(String n) {
        return n.substring(n.length() - 4);
    }

    private static int checkDigit(String first15) {
        int sum = 0;
        for (int i = 0; i < first15.length(); i++) {
            int d = first15.charAt(first15.length() - 1 - i) - '0';
            if (i % 2 == 0) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            sum += d;
        }
        return (10 - sum % 10) % 10;
    }

    private static String sha(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String declineAr(String reason) {
        return switch (reason) {
            case "Card closed" -> "الكارت مقفول";
            case "Wrong expiry or CVV" -> "تاريخ الانتهاء أو الـ CVV غلط";
            case "Card expired" -> "الكارت منتهي";
            case "Card frozen" -> "الكارت متجمّد";
            case "Online payments are off" -> "الدفع أونلاين مقفول";
            case "Monthly card limit" -> "عدّى حد الكارت الشهري";
            default -> reason;
        };
    }
}

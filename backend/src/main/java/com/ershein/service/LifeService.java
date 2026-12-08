package com.ershein.service;

import com.ershein.db.Database;
import com.ershein.exception.NotFoundException;
import com.ershein.exception.ValidationException;
import com.ershein.model.User;
import com.ershein.util.BankClock;
import com.ershein.util.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * The money commitments of everyday Egyptian life, with reminders and no interest anywhere:
 * <ul>
 *   <li><b>Gam'eya</b> (rotating savings circle): monthly payment day and the month you receive the pot.</li>
 *   <li><b>Debts</b> between people: "I owe" and "owed to me", with a due date. Never any interest.</li>
 *   <li><b>Bill split</b>: share an outing; Ershein users get a request they can pay with one tap.</li>
 *   <li><b>Payday auto-save</b>: when money of at least X arrives, P% goes straight to a goal.</li>
 * </ul>
 * A background check sends reminders the day before and on the day.
 */
public class LifeService {

    private final Database db;
    private final Repositories repos;
    private final NotificationService notifications;
    private final GoalService goals;

    public LifeService(Database db, Repositories repos, NotificationService notifications, GoalService goals) {
        this.db = db;
        this.repos = repos;
        this.notifications = notifications;
        this.goals = goals;
        db.inTransaction(c -> {
            try (var st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS gameyas (id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER NOT NULL, "
                        + "name TEXT NOT NULL, monthly TEXT NOT NULL, members INTEGER NOT NULL, my_turn INTEGER NOT NULL, "
                        + "start_month TEXT NOT NULL, pay_day INTEGER NOT NULL, organizer TEXT, created_at INTEGER NOT NULL)");
                st.execute("CREATE TABLE IF NOT EXISTS debts (id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER NOT NULL, "
                        + "direction TEXT NOT NULL, person TEXT NOT NULL, amount TEXT NOT NULL, paid TEXT NOT NULL DEFAULT '0', "
                        + "due_date TEXT, note TEXT, status TEXT NOT NULL, created_at INTEGER NOT NULL)");
                st.execute("CREATE TABLE IF NOT EXISTS splits (id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER NOT NULL, "
                        + "title TEXT NOT NULL, total TEXT NOT NULL, created_at INTEGER NOT NULL)");
                st.execute("CREATE TABLE IF NOT EXISTS split_shares (id INTEGER PRIMARY KEY AUTOINCREMENT, split_id INTEGER NOT NULL, "
                        + "name TEXT NOT NULL, username TEXT, user_id INTEGER, amount TEXT NOT NULL, paid INTEGER NOT NULL DEFAULT 0)");
                st.execute("CREATE TABLE IF NOT EXISTS auto_save (user_id INTEGER PRIMARY KEY, goal_id INTEGER NOT NULL, "
                        + "min_amount TEXT NOT NULL, percent INTEGER NOT NULL, enabled INTEGER NOT NULL DEFAULT 1)");
                st.execute("CREATE TABLE IF NOT EXISTS reminders_sent (key TEXT PRIMARY KEY, sent_at INTEGER NOT NULL)");
            }
            return null;
        });
        var ex = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "reminders");
            t.setDaemon(true);
            return t;
        });
        ex.scheduleWithFixedDelay(this::safeRemind, 20, 30 * 60, TimeUnit.SECONDS);
    }

    // ================================================================== gam'eya

    public Map<String, Object> addGameya(long userId, String name, BigDecimal monthly, int members, int myTurn,
                                         String startMonth, int payDay, String organizer) {
        String n = text(name, 60, "Name");
        BigDecimal m = Money.requirePositive(monthly);
        if (members < 2 || members > 50) {
            throw new ValidationException("A gam'eya has 2 to 50 members.");
        }
        if (myTurn < 1 || myTurn > members) {
            throw new ValidationException("Your turn must be between 1 and " + members + ".");
        }
        if (payDay < 1 || payDay > 28) {
            throw new ValidationException("Payment day must be between 1 and 28.");
        }
        YearMonth start = month(startMonth);
        long id = db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO gameyas (user_id, name, monthly, members, my_turn, "
                    + "start_month, pay_day, organizer, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", java.sql.Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, userId);
                ps.setString(2, n);
                ps.setString(3, m.toPlainString());
                ps.setInt(4, members);
                ps.setInt(5, myTurn);
                ps.setString(6, start.toString());
                ps.setInt(7, payDay);
                ps.setString(8, organizer == null || organizer.isBlank() ? null : organizer.trim());
                ps.setLong(9, BankClock.nowMillis());
                ps.executeUpdate();
                return key(ps);
            }
        });
        return gameyas(userId).stream().filter(g -> ((Number) g.get("id")).longValue() == id).findFirst().orElseThrow();
    }

    public List<Map<String, Object>> gameyas(long userId) {
        return db.read(c -> {
            List<Map<String, Object>> out = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT id, name, monthly, members, my_turn, start_month, pay_day, organizer "
                    + "FROM gameyas WHERE user_id = ? ORDER BY id")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        out.add(gameyaView(rs.getLong(1), rs.getString(2), new BigDecimal(rs.getString(3)), rs.getInt(4),
                                rs.getInt(5), YearMonth.parse(rs.getString(6)), rs.getInt(7), rs.getString(8)));
                    }
                }
            }
            return out;
        });
    }

    private static Map<String, Object> gameyaView(long id, String name, BigDecimal monthly, int members, int myTurn,
                                                  YearMonth start, int payDay, String organizer) {
        LocalDate today = BankClock.now().toLocalDate();
        YearMonth end = start.plusMonths(members - 1);
        YearMonth receive = start.plusMonths(myTurn - 1);
        LocalDate nextPay = null;
        for (YearMonth m = start; !m.isAfter(end); m = m.plusMonths(1)) {
            LocalDate d = m.atDay(payDay);
            if (!d.isBefore(today)) {
                nextPay = d;
                break;
            }
        }
        long paidMonths = 0;
        for (YearMonth m = start; !m.isAfter(end); m = m.plusMonths(1)) {
            if (m.atDay(payDay).isBefore(today)) {
                paidMonths++;
            }
        }
        Map<String, Object> g = new LinkedHashMap<>();
        g.put("id", id);
        g.put("name", name);
        g.put("monthly", monthly);
        g.put("members", members);
        g.put("myTurn", myTurn);
        g.put("startMonth", start.toString());
        g.put("endMonth", end.toString());
        g.put("payDay", payDay);
        g.put("organizer", organizer);
        g.put("pot", Money.of(monthly.multiply(BigDecimal.valueOf(members))));
        g.put("receiveMonth", receive.toString());
        g.put("received", receive.atDay(payDay).isBefore(today));
        g.put("nextPayment", nextPay == null ? null : nextPay.toString());
        g.put("monthsPaid", paidMonths);
        g.put("finished", nextPay == null);
        return g;
    }

    public void deleteGameya(long userId, long id) {
        delete("gameyas", userId, id, "Gam'eya");
    }

    // ================================================================== debts

    public Map<String, Object> addDebt(long userId, String direction, String person, BigDecimal amount, String dueDate, String note) {
        String dir = "OWED_TO_ME".equalsIgnoreCase(direction) ? "OWED_TO_ME" : "I_OWE";
        String p = text(person, 60, "Name");
        BigDecimal a = Money.requirePositive(amount);
        String due = dueDate == null || dueDate.isBlank() ? null : LocalDate.parse(dueDate.trim()).toString();
        long id = db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO debts (user_id, direction, person, amount, due_date, note, "
                    + "status, created_at) VALUES (?, ?, ?, ?, ?, ?, 'OPEN', ?)", java.sql.Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, userId);
                ps.setString(2, dir);
                ps.setString(3, p);
                ps.setString(4, a.toPlainString());
                ps.setString(5, due);
                ps.setString(6, note == null || note.isBlank() ? null : note.trim());
                ps.setLong(7, BankClock.nowMillis());
                ps.executeUpdate();
                return key(ps);
            }
        });
        return debts(userId).stream().filter(d -> ((Number) d.get("id")).longValue() == id).findFirst().orElseThrow();
    }

    /** Records a payment on a debt (part or all). The debt never grows: no interest, ever. */
    public Map<String, Object> payDebt(long userId, long id, BigDecimal amount) {
        BigDecimal a = Money.requirePositive(amount);
        db.inTransaction(c -> {
            BigDecimal total;
            BigDecimal paid;
            try (PreparedStatement ps = c.prepareStatement("SELECT amount, paid FROM debts WHERE id = ? AND user_id = ?")) {
                ps.setLong(1, id);
                ps.setLong(2, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new NotFoundException("Debt");
                    }
                    total = new BigDecimal(rs.getString(1));
                    paid = new BigDecimal(rs.getString(2));
                }
            }
            BigDecimal left = total.subtract(paid);
            if (a.compareTo(left) > 0) {
                throw new ValidationException("That's more than what's left (" + Money.format(left) + ").");
            }
            BigDecimal now = paid.add(a);
            try (PreparedStatement ps = c.prepareStatement("UPDATE debts SET paid = ?, status = ? WHERE id = ?")) {
                ps.setString(1, now.toPlainString());
                ps.setString(2, now.compareTo(total) >= 0 ? "SETTLED" : "OPEN");
                ps.setLong(3, id);
                ps.executeUpdate();
            }
            return null;
        });
        return debts(userId).stream().filter(d -> ((Number) d.get("id")).longValue() == id).findFirst().orElseThrow();
    }

    public List<Map<String, Object>> debts(long userId) {
        return db.read(c -> {
            List<Map<String, Object>> out = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT id, direction, person, amount, paid, due_date, note, status "
                    + "FROM debts WHERE user_id = ? ORDER BY status DESC, due_date IS NULL, due_date, id")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        BigDecimal amt = new BigDecimal(rs.getString(4));
                        BigDecimal paid = new BigDecimal(rs.getString(5));
                        Map<String, Object> d = new LinkedHashMap<>();
                        d.put("id", rs.getLong(1));
                        d.put("direction", rs.getString(2));
                        d.put("person", rs.getString(3));
                        d.put("amount", Money.of(amt));
                        d.put("paid", Money.of(paid));
                        d.put("left", Money.of(amt.subtract(paid)));
                        d.put("dueDate", rs.getString(6));
                        d.put("note", rs.getString(7));
                        d.put("status", rs.getString(8));
                        String due = rs.getString(6);
                        d.put("overdue", due != null && "OPEN".equals(rs.getString(8))
                                && LocalDate.parse(due).isBefore(BankClock.now().toLocalDate()));
                        out.add(d);
                    }
                }
            }
            return out;
        });
    }

    public void deleteDebt(long userId, long id) {
        delete("debts", userId, id, "Debt");
    }

    // ================================================================== bill split

    /** people: list of {name, username?}. The creator's own share is included if includeMe. */
    public Map<String, Object> addSplit(long userId, String title, BigDecimal total, List<Map<String, Object>> people, boolean includeMe) {
        String t = text(title, 60, "Title");
        BigDecimal sum = Money.requirePositive(total);
        if (people == null || people.isEmpty() || people.size() > 30) {
            throw new ValidationException("Add 1 to 30 people to split with.");
        }
        int heads = people.size() + (includeMe ? 1 : 0);
        BigDecimal share = sum.divide(BigDecimal.valueOf(heads), 2, RoundingMode.UP);
        long id = db.inTransaction(c -> {
            User me = repos.users().findById(c, userId).orElseThrow();
            long sid;
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO splits (user_id, title, total, created_at) VALUES (?, ?, ?, ?)",
                    java.sql.Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, userId);
                ps.setString(2, t);
                ps.setString(3, sum.toPlainString());
                ps.setLong(4, BankClock.nowMillis());
                ps.executeUpdate();
                sid = key(ps);
            }
            for (Map<String, Object> p : people) {
                String name = text(String.valueOf(p.getOrDefault("name", "")), 40, "Name");
                Object un = p.get("username");
                String username = un == null || String.valueOf(un).isBlank() ? null : String.valueOf(un).trim().replaceFirst("^@", "").toLowerCase();
                Long uid = null;
                if (username != null) {
                    User u = repos.users().findByUsername(c, username).filter(x -> !x.isAdmin()).orElse(null);
                    if (u == null) {
                        throw new ValidationException("No Ershein user called @" + username + ".");
                    }
                    if (u.getId() == userId) {
                        throw new ValidationException("Don't add yourself; tick 'include me' instead.");
                    }
                    uid = u.getId();
                }
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO split_shares (split_id, name, username, user_id, amount) VALUES (?, ?, ?, ?, ?)")) {
                    ps.setLong(1, sid);
                    ps.setString(2, name);
                    ps.setString(3, username);
                    if (uid == null) {
                        ps.setNull(4, java.sql.Types.INTEGER);
                    } else {
                        ps.setLong(4, uid);
                    }
                    ps.setString(5, share.toPlainString());
                    ps.executeUpdate();
                }
                if (uid != null) {
                    notifications.notify(c, uid, "INFO", "Split request",
                            me.getFullName() + " (@" + me.getUsername() + ") asks you for " + Money.format(share) + " for \"" + t
                                    + "\". Pay it from Transfer → Username: @" + me.getUsername() + ".");
                }
            }
            return sid;
        });
        return splits(userId).stream().filter(s -> ((Number) s.get("id")).longValue() == id).findFirst().orElseThrow();
    }

    public List<Map<String, Object>> splits(long userId) {
        return db.read(c -> {
            List<Map<String, Object>> out = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT id, title, total, created_at FROM splits WHERE user_id = ? ORDER BY id DESC")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> s = new LinkedHashMap<>();
                        s.put("id", rs.getLong(1));
                        s.put("title", rs.getString(2));
                        s.put("total", Money.of(new BigDecimal(rs.getString(3))));
                        s.put("createdAt", rs.getLong(4));
                        List<Map<String, Object>> shares = new ArrayList<>();
                        try (PreparedStatement p2 = c.prepareStatement("SELECT id, name, username, amount, paid FROM split_shares WHERE split_id = ? ORDER BY id")) {
                            p2.setLong(1, rs.getLong(1));
                            try (ResultSet r2 = p2.executeQuery()) {
                                while (r2.next()) {
                                    shares.add(Map.of("id", r2.getLong(1), "name", r2.getString(2),
                                            "username", r2.getString(3) == null ? "" : r2.getString(3),
                                            "amount", Money.of(new BigDecimal(r2.getString(4))), "paid", r2.getInt(5) == 1));
                                }
                            }
                        }
                        s.put("shares", shares);
                        out.add(s);
                    }
                }
            }
            return out;
        });
    }

    public void markSharePaid(long userId, long shareId, boolean paid) {
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE split_shares SET paid = ? WHERE id = ? AND split_id IN "
                    + "(SELECT id FROM splits WHERE user_id = ?)")) {
                ps.setInt(1, paid ? 1 : 0);
                ps.setLong(2, shareId);
                ps.setLong(3, userId);
                if (ps.executeUpdate() == 0) {
                    throw new NotFoundException("Share");
                }
            }
            return null;
        });
    }

    // ================================================================== payday auto-save

    public Map<String, Object> autoSave(long userId) {
        return db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT goal_id, min_amount, percent, enabled FROM auto_save WHERE user_id = ?")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return Map.of("enabled", false);
                    }
                    return Map.of("enabled", rs.getInt(4) == 1, "goalId", rs.getLong(1),
                            "minAmount", new BigDecimal(rs.getString(2)), "percent", rs.getInt(3));
                }
            }
        });
    }

    public Map<String, Object> setAutoSave(long userId, boolean enabled, long goalId, BigDecimal minAmount, int percent) {
        if (enabled) {
            if (percent < 1 || percent > 50) {
                throw new ValidationException("Choose 1% to 50%.");
            }
            Money.requirePositive(minAmount);
            goals.list(userId).stream().filter(g -> g.getId() == goalId).findFirst()
                    .orElseThrow(() -> new NotFoundException("Goal"));
        }
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT OR REPLACE INTO auto_save (user_id, goal_id, min_amount, percent, enabled) VALUES (?, ?, ?, ?, ?)")) {
                ps.setLong(1, userId);
                ps.setLong(2, goalId);
                ps.setString(3, (minAmount == null ? BigDecimal.ONE : minAmount).toPlainString());
                ps.setInt(4, percent);
                ps.setInt(5, enabled ? 1 : 0);
                ps.executeUpdate();
            }
            return null;
        });
        return autoSave(userId);
    }

    /** Called after money arrives (deposit, card top-up, salary). Runs after the deposit is saved. */
    public void onMoneyIn(long userId, long accountId, BigDecimal amount) {
        Map<String, Object> a = autoSave(userId);
        if (!Boolean.TRUE.equals(a.get("enabled")) || amount.compareTo((BigDecimal) a.get("minAmount")) < 0) {
            return;
        }
        BigDecimal part = amount.multiply(BigDecimal.valueOf((Integer) a.get("percent")))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.DOWN);
        if (part.signum() <= 0) {
            return;
        }
        try {
            goals.contribute(userId, (Long) a.get("goalId"), part);
            db.inTransaction(c -> {
                notifications.notify(c, userId, "GOAL", "Auto-saved",
                        "Payday auto-save: " + Money.format(part) + " went to your goal. حطيت القرش عالقرش 👏");
                return null;
            });
        } catch (RuntimeException e) {
            System.err.println("[auto-save] " + e.getMessage());
        }
    }

    // ================================================================== reminders

    private void safeRemind() {
        try {
            remind();
        } catch (RuntimeException e) {
            System.err.println("[reminders] " + e.getMessage());
        }
    }

    void remind() {
        int hour = BankClock.now().getHour();
        if (hour >= 23 || hour < 8) {
            return; // no reminders between 23:00 and 08:00; they go out at the first run after 08:00
        }
        LocalDate today = BankClock.now().toLocalDate();
        LocalDate tomorrow = today.plusDays(1);
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT id, user_id, name, monthly, members, my_turn, start_month, pay_day, organizer FROM gameyas");
                 ResultSet rs = ps.executeQuery()) {
                List<Object[]> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add(new Object[] {rs.getLong(1), rs.getLong(2), rs.getString(3), new BigDecimal(rs.getString(4)), rs.getInt(5),
                            rs.getInt(6), YearMonth.parse(rs.getString(7)), rs.getInt(8), rs.getString(9)});
                }
                for (Object[] r : rows) {
                    Map<String, Object> g = gameyaView((Long) r[0], (String) r[2], (BigDecimal) r[3], (Integer) r[4], (Integer) r[5],
                            (YearMonth) r[6], (Integer) r[7], (String) r[8]);
                    String next = (String) g.get("nextPayment");
                    long uid = (Long) r[1];
                    if (next != null && (next.equals(tomorrow.toString()) || next.equals(today.toString()))
                            && once(c, "gam:" + r[0] + ":" + next + ":" + (next.equals(today.toString()) ? "d" : "b"))) {
                        boolean dueToday = next.equals(today.toString());
                        boolean myTurn = YearMonth.from(LocalDate.parse(next)).toString().equals(g.get("receiveMonth"));
                        notifications.remind(c, uid, "gameya", "Gam'eya payment",
                                "Gam'eya \"" + r[2] + "\": pay " + Money.format((BigDecimal) r[3])
                                        + (dueToday ? " today." : " tomorrow.")
                                        + (myTurn ? " It's your turn to receive the pot this month! 🎉" : ""),
                                "قسط الجمعية",
                                "جمعية \"" + r[2] + "\": ادفع " + Money.format((BigDecimal) r[3])
                                        + (dueToday ? " النهارده." : " بكرة.")
                                        + (myTurn ? " الشهر ده دورك تقبض الجمعية! 🎉" : ""));
                    }
                }
            }
            try (PreparedStatement ps = c.prepareStatement("SELECT id, user_id, direction, person, amount, paid, due_date FROM debts "
                    + "WHERE status = 'OPEN' AND due_date IS NOT NULL");
                 ResultSet rs = ps.executeQuery()) {
                List<Object[]> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add(new Object[] {rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4),
                            new BigDecimal(rs.getString(5)).subtract(new BigDecimal(rs.getString(6))), rs.getString(7)});
                }
                for (Object[] r : rows) {
                    String due = (String) r[5];
                    boolean d = due.equals(today.toString());
                    if ((d || due.equals(tomorrow.toString())) && once(c, "debt:" + r[0] + ":" + due + ":" + (d ? "d" : "b"))) {
                        String who = (String) r[3];
                        boolean iOwe = "I_OWE".equals(r[2]);
                        String amount = Money.format((BigDecimal) r[4]);
                        String msg = iOwe
                                ? "You owe " + who + " " + amount + (d ? " today." : " tomorrow.") + " Debt weighs on you at night."
                                : who + " owes you " + amount + (d ? " today." : " tomorrow.") + " Remind them kindly.";
                        String msgAr = iOwe
                                ? "عليك " + amount + " لـ " + who + (d ? " النهارده." : " بكرة.") + " الدين همّ بالليل."
                                : who + " عليه ليك " + amount + (d ? " النهارده." : " بكرة.") + " فكّره بلطف.";
                        notifications.remind(c, (Long) r[1], "debt", iOwe ? "Debt due" : "Money owed to you", msg,
                                iOwe ? "سداد دين" : "فلوسك عند حد", msgAr);
                    }
                }
            }
            return null;
        });
    }

    /** Gam'eya instalments and open debts due within {@code days} (overdue debts included), for the weekly summary. */
    public List<String> upcoming(long userId, int days) {
        LocalDate today = BankClock.now().toLocalDate();
        LocalDate end = today.plusDays(days);
        List<String> out = new ArrayList<>();
        for (Map<String, Object> g : gameyas(userId)) {
            Object next = g.get("nextPayment");
            if (next != null) {
                LocalDate d = LocalDate.parse(next.toString());
                if (!d.isBefore(today) && !d.isAfter(end)) {
                    out.add("قسط جمعية \"" + g.get("name") + "\" " + Money.format((BigDecimal) g.get("monthly")) + " يوم " + d);
                }
            }
        }
        for (Map<String, Object> d : debts(userId)) {
            Object due = d.get("dueDate");
            if (due != null && "OPEN".equals(d.get("status")) && !LocalDate.parse(due.toString()).isAfter(end)) {
                String who = String.valueOf(d.get("person"));
                String amt = Money.format((BigDecimal) d.get("left"));
                out.add(("I_OWE".equals(d.get("direction")) ? "دين لـ " + who + " " : who + " هيرجعلك ") + amt + " يوم " + due);
            }
        }
        return out;
    }

    private static boolean once(Connection c, String key) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT OR IGNORE INTO reminders_sent (key, sent_at) VALUES (?, ?)")) {
            ps.setString(1, key);
            ps.setLong(2, BankClock.nowMillis());
            return ps.executeUpdate() == 1;
        }
    }

    // ================================================================== helpers

    private void delete(String table, long userId, long id, String what) {
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM " + table + " WHERE id = ? AND user_id = ?")) {
                ps.setLong(1, id);
                ps.setLong(2, userId);
                if (ps.executeUpdate() == 0) {
                    throw new NotFoundException(what);
                }
            }
            return null;
        });
    }

    private static long key(PreparedStatement ps) throws SQLException {
        try (ResultSet k = ps.getGeneratedKeys()) {
            k.next();
            return k.getLong(1);
        }
    }

    private static String text(String v, int max, String field) {
        if (v == null || v.isBlank()) {
            throw new ValidationException(field + " is required.");
        }
        String t = v.trim();
        if (t.length() > max) {
            throw new ValidationException(field + " can be up to " + max + " characters.");
        }
        return t;
    }

    private static YearMonth month(String m) {
        if (m == null || m.isBlank()) {
            return YearMonth.from(BankClock.now());
        }
        try {
            return YearMonth.parse(m.trim().substring(0, 7));
        } catch (RuntimeException e) {
            throw new ValidationException("Start month looks like 2026-12.");
        }
    }
}

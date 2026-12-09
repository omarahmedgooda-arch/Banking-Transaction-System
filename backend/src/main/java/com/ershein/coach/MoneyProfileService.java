package com.ershein.coach;

import com.ershein.db.Database;
import com.ershein.exception.NotFoundException;
import com.ershein.exception.ValidationException;
import com.ershein.service.NotificationService;
import com.ershein.util.BankClock;
import com.ershein.util.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * What the customer told us about their money on the first-run questions (income, payday, who they live with,
 * their goal), and their fixed monthly bills (rent, internet, school…), which log themselves on their day.
 * The payday also moves the start of the customer's money month.
 */
public class MoneyProfileService {

    public static final Set<String> LIVING = Set.of("ALONE", "FAMILY", "PARENTS", "SHARED");
    private static final BigDecimal MAX = new BigDecimal("1000000");

    private final Database db;
    private final CoachService coach;
    private final NotificationService notifications;

    public MoneyProfileService(Database db, CoachService coach, NotificationService notifications) {
        this.db = db;
        this.coach = coach;
        this.notifications = notifications;
        db.inTransaction(c -> {
            try (Statement st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS money_profiles (user_id INTEGER PRIMARY KEY REFERENCES users (id), "
                        + "income TEXT, payday INTEGER NOT NULL DEFAULT 1, living TEXT, dependents INTEGER NOT NULL DEFAULT 0, "
                        + "goal TEXT, answered_at INTEGER NOT NULL)");
                st.execute("CREATE TABLE IF NOT EXISTS recurring_bills (id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "user_id INTEGER NOT NULL REFERENCES users (id), name TEXT NOT NULL, amount TEXT NOT NULL, "
                        + "category_code TEXT NOT NULL, day INTEGER NOT NULL, shared INTEGER NOT NULL DEFAULT 0, "
                        + "active INTEGER NOT NULL DEFAULT 1, last_logged TEXT, last_reminded TEXT, created_at INTEGER NOT NULL)");
                st.execute("CREATE INDEX IF NOT EXISTS idx_bills_user ON recurring_bills (user_id)");
            }
            return null;
        });
        coach.paydayOf(this::paydayOrOne);
        var ex = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "bills");
            t.setDaemon(true);
            return t;
        });
        ex.scheduleWithFixedDelay(this::safeRun, 30, 30 * 60, TimeUnit.SECONDS);
    }

    public record Bill(long id, String name, BigDecimal amount, String categoryCode, int day, boolean shared,
                       boolean active, String lastLogged, String nextDue) {
    }

    // ------------------------------------------------------------------ profile

    public Map<String, Object> profile(long userId) {
        Map<String, Object> out = new LinkedHashMap<>();
        db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT income, payday, living, dependents, goal FROM money_profiles WHERE user_id = ?")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        out.put("answered", true);
                        out.put("income", rs.getString(1) == null ? null : new BigDecimal(rs.getString(1)));
                        out.put("payday", rs.getInt(2));
                        out.put("living", rs.getString(3));
                        out.put("dependents", rs.getInt(4));
                        out.put("goal", rs.getString(5));
                    } else {
                        out.put("answered", false);
                        out.put("payday", 1);
                    }
                }
            }
            return null;
        });
        out.put("bills", bills(userId));
        return out;
    }

    /** One line about the customer for the AI coach. */
    public String describe(long userId) {
        Map<String, Object> p = profile(userId);
        if (!Boolean.TRUE.equals(p.get("answered"))) {
            return "";
        }
        StringBuilder b = new StringBuilder("عن نفسه: ");
        if (p.get("income") != null) {
            b.append("دخله الشهري حوالي ").append(((BigDecimal) p.get("income")).toPlainString()).append("، ");
        }
        b.append("بيقبض يوم ").append(p.get("payday")).append("، ");
        b.append(switch (String.valueOf(p.get("living"))) {
            case "FAMILY" -> "متجوز/عايش مع أسرته وبيصرف عليها";
            case "PARENTS" -> "عايش مع أهله";
            case "SHARED" -> "ساكن مع ناس وبيقسموا المصاريف";
            default -> "عايش لوحده";
        });
        int dep = ((Number) p.get("dependents")).intValue();
        if (dep > 0) {
            b.append("، بيصرف على ").append(dep).append(" أفراد");
        }
        if (p.get("goal") != null) {
            b.append("، هدفه: ").append(p.get("goal"));
        }
        b.append('\n');
        @SuppressWarnings("unchecked")
        List<Bill> bills = (List<Bill>) p.get("bills");
        for (Bill bill : bills) {
            if (bill.active()) {
                b.append("فاتورة ثابتة: ").append(bill.name()).append(" ").append(bill.amount().toPlainString())
                        .append(" يوم ").append(bill.day()).append(" كل شهر\n");
            }
        }
        return b.toString();
    }

    /**
     * Saves the first-run answers. Fixed bills given here are added as recurring bills. Returns the profile plus
     * a suggested monthly budget (income minus 10% to save), which the app offers and the customer confirms.
     */
    public Map<String, Object> save(long userId, BigDecimal income, Integer payday, String living, Integer dependents,
                                    String goal, List<Map<String, Object>> bills) {
        BigDecimal inc = income == null || income.signum() == 0 ? null : checkAmount(income, "income");
        int pd = payday == null ? 1 : payday;
        if (pd < 1 || pd > 28) {
            throw new ValidationException("Payday must be between 1 and 28.");
        }
        String liv = living == null ? "ALONE" : living.trim().toUpperCase();
        if (!LIVING.contains(liv)) {
            throw new ValidationException("Pick who you live with.");
        }
        int dep = dependents == null ? 0 : dependents;
        if (dep < 0 || dep > 20) {
            throw new ValidationException("Family members must be between 0 and 20.");
        }
        String g = goal == null || goal.isBlank() ? null : goal.strip().replaceAll("[\\r\\n]+", " ");
        if (g != null && g.length() > 80) {
            g = g.substring(0, 80);
        }
        final String goalText = g;
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO money_profiles (user_id, income, payday, living, dependents, goal, answered_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT(user_id) DO UPDATE SET income = excluded.income, payday = excluded.payday, "
                    + "living = excluded.living, dependents = excluded.dependents, goal = excluded.goal, answered_at = excluded.answered_at")) {
                ps.setLong(1, userId);
                ps.setString(2, inc == null ? null : inc.toPlainString());
                ps.setInt(3, pd);
                ps.setString(4, liv);
                ps.setInt(5, dep);
                ps.setString(6, goalText);
                ps.setLong(7, BankClock.nowMillis());
                ps.executeUpdate();
            }
            return null;
        });
        if (bills != null) {
            for (Map<String, Object> b : bills.subList(0, Math.min(12, bills.size()))) {
                BigDecimal amount = decimal(b.get("amount"));
                if (amount == null || amount.signum() <= 0) {
                    continue;
                }
                Object day = b.get("day");
                addBill(userId, String.valueOf(b.getOrDefault("name", "")), amount, String.valueOf(b.getOrDefault("categoryCode", "bills")),
                        day == null ? pd : ((Number) day).intValue(), Boolean.TRUE.equals(b.get("shared")));
            }
        }
        Map<String, Object> out = profile(userId);
        if (inc != null) {
            out.put("suggestedBudget", suggestedBudget(inc));
        }
        return out;
    }

    /** Income minus 10% saved, rounded down to the nearest 100. */
    static BigDecimal suggestedBudget(BigDecimal income) {
        BigDecimal spend = income.multiply(new BigDecimal("0.9"));
        return Money.of(spend.divide(BigDecimal.valueOf(100), 0, RoundingMode.DOWN).multiply(BigDecimal.valueOf(100)));
    }

    public Map<String, Object> setPayday(long userId, int payday) {
        if (payday < 1 || payday > 28) {
            throw new ValidationException("Payday must be between 1 and 28.");
        }
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO money_profiles (user_id, payday, answered_at) VALUES (?, ?, ?) "
                    + "ON CONFLICT(user_id) DO UPDATE SET payday = excluded.payday")) {
                ps.setLong(1, userId);
                ps.setInt(2, payday);
                ps.setLong(3, BankClock.nowMillis());
                ps.executeUpdate();
            }
            return null;
        });
        return profile(userId);
    }

    int paydayOrOne(long userId) {
        try {
            return db.read(c -> {
                try (PreparedStatement ps = c.prepareStatement("SELECT payday FROM money_profiles WHERE user_id = ?")) {
                    ps.setLong(1, userId);
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? rs.getInt(1) : 1;
                    }
                }
            });
        } catch (RuntimeException e) {
            return 1;
        }
    }

    // ------------------------------------------------------------------ fixed bills

    public Bill addBill(long userId, String name, BigDecimal amount, String categoryCode, int day, boolean shared) {
        String n = name == null ? "" : name.strip();
        if (n.isEmpty() || n.length() > 40) {
            throw new ValidationException("Give the bill a short name.");
        }
        BigDecimal a = checkAmount(amount, "amount");
        if (day < 1 || day > 28) {
            throw new ValidationException("The bill day must be between 1 and 28.");
        }
        String code = coach.categories(userId).stream().anyMatch(c -> c.code() != null && c.code().equals(categoryCode))
                ? categoryCode : "bills";
        // A bill whose day already passed this month counts as handled: it starts from the next one (no back-logging).
        LocalDate today = BankClock.now().toLocalDate();
        LocalDate dueThisMonth = YearMonth.from(today).atDay(day);
        String alreadyDone = today.isBefore(dueThisMonth) ? null : dueThisMonth.toString();
        long id = db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO recurring_bills (user_id, name, amount, category_code, day, shared, created_at, last_logged) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, userId);
                ps.setString(2, n);
                ps.setString(3, a.toPlainString());
                ps.setString(4, code);
                ps.setInt(5, day);
                ps.setInt(6, shared ? 1 : 0);
                ps.setLong(7, BankClock.nowMillis());
                ps.setString(8, alreadyDone);
                ps.executeUpdate();
                try (ResultSet k = ps.getGeneratedKeys()) {
                    k.next();
                    return k.getLong(1);
                }
            }
        });
        return bills(userId).stream().filter(b -> b.id() == id).findFirst().orElseThrow();
    }

    public void deleteBill(long userId, long billId) {
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM recurring_bills WHERE id = ? AND user_id = ?")) {
                ps.setLong(1, billId);
                ps.setLong(2, userId);
                if (ps.executeUpdate() == 0) {
                    throw new NotFoundException("Bill not found.");
                }
            }
            return null;
        });
    }

    public List<Bill> bills(long userId) {
        LocalDate today = BankClock.now().toLocalDate();
        return db.read(c -> {
            List<Bill> out = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT id, name, amount, category_code, day, shared, active, last_logged "
                    + "FROM recurring_bills WHERE user_id = ? ORDER BY day, id")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        int day = rs.getInt(5);
                        LocalDate due = dueOnOrAfter(today, day, rs.getString(8));
                        out.add(new Bill(rs.getLong(1), rs.getString(2), new BigDecimal(rs.getString(3)), rs.getString(4), day,
                                rs.getInt(6) == 1, rs.getInt(7) == 1, rs.getString(8), due.toString()));
                    }
                }
            }
            return out;
        });
    }

    /** The next time this bill is due that hasn't been logged yet. */
    static LocalDate dueOnOrAfter(LocalDate today, int day, String lastLogged) {
        LocalDate thisMonth = YearMonth.from(today).atDay(day);
        boolean loggedThisMonth = lastLogged != null && !LocalDate.parse(lastLogged).isBefore(thisMonth);
        if (loggedThisMonth) {
            return thisMonth.plusMonths(1);
        }
        return thisMonth.isBefore(today) ? today : thisMonth;
    }

    /** Active bills still to come before the end of the current money month: they're already spoken for. */
    public BigDecimal upcomingThisMonth(long userId) {
        YearMonth ym = coach.current(userId);
        LocalDate end = coach.firstDay(userId, ym.plusMonths(1));
        BigDecimal sum = BigDecimal.ZERO;
        for (Bill b : bills(userId)) {
            if (b.active() && LocalDate.parse(b.nextDue()).isBefore(end)) {
                sum = sum.add(b.amount());
            }
        }
        return Money.of(sum);
    }

    private void safeRun() {
        try {
            run(BankClock.now().toLocalDate());
        } catch (RuntimeException e) {
            System.err.println("[bills] " + e.getMessage());
        }
    }

    /** Logs every bill whose day has come, and reminds the day before. */
    public int run(LocalDate today) {
        List<Object[]> rows = db.read(c -> {
            List<Object[]> out = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT id, user_id, name, amount, category_code, day, shared, last_logged, last_reminded "
                    + "FROM recurring_bills WHERE active = 1")) {
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        out.add(new Object[] {rs.getLong(1), rs.getLong(2), rs.getString(3), new BigDecimal(rs.getString(4)),
                                rs.getString(5), rs.getInt(6), rs.getInt(7) == 1, rs.getString(8), rs.getString(9)});
                    }
                }
            }
            return out;
        });
        int logged = 0;
        for (Object[] r : rows) {
            long id = (Long) r[0];
            long uid = (Long) r[1];
            String name = (String) r[2];
            BigDecimal amount = (BigDecimal) r[3];
            int day = (Integer) r[5];
            LocalDate due = YearMonth.from(today).atDay(day);
            String last = (String) r[7];
            boolean done = last != null && !LocalDate.parse(last).isBefore(due);
            if (!today.isBefore(due) && !done) {
                try {
                    Category cat = coach.categories(uid).stream().filter(x -> ((String) r[4]).equals(x.code())).findFirst()
                            .orElseGet(() -> coach.categories(uid).stream().filter(x -> "bills".equals(x.code())).findFirst().orElseThrow());
                    coach.addExpense(uid, cat.id(), amount, name, null, ExpenseSource.MANUAL, due.toString(), (Boolean) r[6]);
                    mark(id, "last_logged", due.toString());
                    note(uid, "Bill logged: " + name, "We logged EGP " + amount.toPlainString() + " for " + name
                            + " as every month. If it changed, edit it in your expenses.", "اتسجلت فاتورة " + name,
                            "سجّلنا " + amount.toPlainString() + " ج.م لـ " + name + " زي كل شهر. لو اتغيرت عدّلها من المصاريف.");
                    logged++;
                } catch (RuntimeException e) {
                    System.err.println("[bills] " + id + ": " + e.getMessage());
                }
            } else if (!done && today.plusDays(1).equals(due) && !today.toString().equals(r[8])) {
                mark(id, "last_reminded", today.toString());
                note(uid, name + " is due tomorrow", name + " (EGP " + amount.toPlainString() + ") is due tomorrow. "
                        + "It will be logged on the day.", "بكرة ميعاد " + name,
                        "فاتورة " + name + " (" + amount.toPlainString() + " ج.م) بكرة. هتتسجل لوحدها في يومها.");
            }
        }
        return logged;
    }

    private void note(long uid, String title, String message, String titleAr, String messageAr) {
        db.inTransaction(c -> {
            notifications.notify(c, uid, "BILL", title, message, titleAr, messageAr);
            return null;
        });
    }

    private void mark(long id, String column, String value) {
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE recurring_bills SET " + column + " = ? WHERE id = ?")) {
                ps.setString(1, value);
                ps.setLong(2, id);
                ps.executeUpdate();
            }
            return null;
        });
    }

    // ------------------------------------------------------------------ helpers

    private static BigDecimal checkAmount(BigDecimal v, String what) {
        if (v == null || v.signum() <= 0 || v.compareTo(MAX) > 0) {
            throw new ValidationException("Enter a valid " + what + ".");
        }
        return Money.of(v);
    }

    static BigDecimal decimal(Object o) {
        if (o == null) {
            return null;
        }
        try {
            return new BigDecimal(o.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

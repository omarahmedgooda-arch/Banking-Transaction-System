package com.ershein.service;

import com.ershein.coach.CoachService;
import com.ershein.db.Database;
import com.ershein.exception.BankException;
import com.ershein.exception.NotFoundException;
import com.ershein.exception.ValidationException;
import com.ershein.util.BankClock;
import com.ershein.util.Money;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * "البيت": a family (or flatmates) who see their shared spending together. Each member logs from their own phone
 * and chooses per expense whether it is for the house; personal expenses stay private. The house has its own
 * monthly budget and a shared shopping list. Members join with a 6-letter code.
 */
public class HouseholdService {

    private static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final int MAX_MEMBERS = 12;
    private static final SecureRandom RNG = new SecureRandom();

    private final Database db;
    private final CoachService coach;
    private final NotificationService notifications;

    public HouseholdService(Database db, CoachService coach, NotificationService notifications) {
        this.db = db;
        this.coach = coach;
        this.notifications = notifications;
        db.inTransaction(c -> {
            try (Statement st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS households (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, "
                        + "code TEXT NOT NULL UNIQUE, owner_id INTEGER NOT NULL REFERENCES users (id), created_at INTEGER NOT NULL)");
                st.execute("CREATE TABLE IF NOT EXISTS household_members (household_id INTEGER NOT NULL REFERENCES households (id), "
                        + "user_id INTEGER NOT NULL UNIQUE REFERENCES users (id), joined_at INTEGER NOT NULL)");
                st.execute("CREATE TABLE IF NOT EXISTS household_budgets (household_id INTEGER NOT NULL, month TEXT NOT NULL, "
                        + "amount TEXT NOT NULL, PRIMARY KEY (household_id, month))");
                st.execute("CREATE TABLE IF NOT EXISTS shopping_items (id INTEGER PRIMARY KEY AUTOINCREMENT, household_id INTEGER NOT NULL, "
                        + "text TEXT NOT NULL, added_by INTEGER NOT NULL, bought_by INTEGER, bought_at INTEGER, created_at INTEGER NOT NULL)");
            }
            return null;
        });
    }

    // ------------------------------------------------------------------ membership

    public Map<String, Object> create(long userId, String name) {
        String n = name == null || name.isBlank() ? "بيتنا" : name.strip();
        if (n.length() > 30) {
            throw new ValidationException("Keep the name under 30 characters.");
        }
        db.inTransaction(c -> {
            if (householdOf(c, userId) != null) {
                throw new BankException("IN_HOUSEHOLD", "You're already in a household. Leave it first.", 409);
            }
            String code = newCode(c);
            long id;
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO households (name, code, owner_id, created_at) VALUES (?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, n);
                ps.setString(2, code);
                ps.setLong(3, userId);
                ps.setLong(4, BankClock.nowMillis());
                ps.executeUpdate();
                try (ResultSet k = ps.getGeneratedKeys()) {
                    k.next();
                    id = k.getLong(1);
                }
            }
            addMember(c, id, userId);
            return null;
        });
        return view(userId, null);
    }

    public Map<String, Object> join(long userId, String code) {
        String cd = code == null ? "" : code.replaceAll("[\\s-]", "").toUpperCase();
        if (cd.length() != 6) {
            throw new ValidationException("The code is 6 letters and numbers.");
        }
        long joined = db.inTransaction(c -> {
            if (householdOf(c, userId) != null) {
                throw new BankException("IN_HOUSEHOLD", "You're already in a household. Leave it first.", 409);
            }
            long id;
            try (PreparedStatement ps = c.prepareStatement("SELECT id FROM households WHERE code = ?")) {
                ps.setString(1, cd);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new NotFoundException("No household has this code. Check it with whoever sent it.");
                    }
                    id = rs.getLong(1);
                }
            }
            if (members(c, id).size() >= MAX_MEMBERS) {
                throw new BankException("HOUSEHOLD_FULL", "This household is full.", 409);
            }
            addMember(c, id, userId);
            String who = name(c, userId);
            for (Map<String, Object> m : members(c, id)) {
                long other = ((Number) m.get("userId")).longValue();
                if (other != userId) {
                    notifications.notify(c, other, "HOUSEHOLD", who + " joined your household",
                            who + " can now log shared expenses and use the shopping list.",
                            who + " انضم للبيت", who + " يقدر دلوقتي يسجل مصاريف البيت ويستخدم قائمة المشتريات.");
                }
            }
            return id;
        });
        return view(userId, null);
    }

    public void leave(long userId) {
        db.inTransaction(c -> {
            Long id = householdOf(c, userId);
            if (id == null) {
                throw new NotFoundException("You're not in a household.");
            }
            exec(c, "DELETE FROM household_members WHERE user_id = ?", userId);
            List<Map<String, Object>> left = members(c, id);
            if (left.isEmpty()) {
                exec(c, "DELETE FROM shopping_items WHERE household_id = ?", id);
                exec(c, "DELETE FROM household_budgets WHERE household_id = ?", id);
                exec(c, "DELETE FROM households WHERE id = ?", id);
            } else {
                try (PreparedStatement ps = c.prepareStatement("UPDATE households SET owner_id = ? WHERE id = ? AND owner_id = ?")) {
                    ps.setLong(1, ((Number) left.get(0).get("userId")).longValue());
                    ps.setLong(2, id);
                    ps.setLong(3, userId);
                    ps.executeUpdate();
                }
            }
            return null;
        });
    }

    /** The owner removes a member. */
    public Map<String, Object> remove(long userId, long memberId) {
        db.inTransaction(c -> {
            Long id = householdOf(c, userId);
            if (id == null || ownerOf(c, id) != userId) {
                throw new BankException("NOT_OWNER", "Only whoever made the household can remove people.", 403);
            }
            if (memberId == userId) {
                throw new ValidationException("To leave, use Leave household.");
            }
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM household_members WHERE household_id = ? AND user_id = ?")) {
                ps.setLong(1, id);
                ps.setLong(2, memberId);
                if (ps.executeUpdate() == 0) {
                    throw new NotFoundException("Not a member.");
                }
            }
            return null;
        });
        return view(userId, null);
    }

    public Map<String, Object> rename(long userId, String name) {
        String n = name == null ? "" : name.strip();
        if (n.isEmpty() || n.length() > 30) {
            throw new ValidationException("Keep the name under 30 characters.");
        }
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE households SET name = ? WHERE id = ?")) {
                ps.setString(1, n);
                ps.setLong(2, require(c, userId));
                ps.executeUpdate();
            }
            return null;
        });
        return view(userId, null);
    }

    // ------------------------------------------------------------------ the shared month

    /** Household page: members, shared budget, shared spending this money month, by category and by person. */
    public Map<String, Object> view(long userId, String month) {
        YearMonth ym = month == null || month.isBlank() ? coach.current(userId) : YearMonth.parse(month.trim());
        long[] range = coach.range(userId, ym);
        return db.read(c -> {
            Map<String, Object> out = new LinkedHashMap<>();
            Long id = householdOf(c, userId);
            out.put("inHousehold", id != null);
            if (id == null) {
                return out;
            }
            try (PreparedStatement ps = c.prepareStatement("SELECT name, code, owner_id FROM households WHERE id = ?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    out.put("id", id);
                    out.put("name", rs.getString(1));
                    out.put("code", rs.getString(2));
                    out.put("ownerId", rs.getLong(3));
                    out.put("isOwner", rs.getLong(3) == userId);
                }
            }
            out.put("month", ym.toString());
            List<Map<String, Object>> members = members(c, id);
            Map<Long, BigDecimal> byMember = new LinkedHashMap<>();
            members.forEach(m -> byMember.put(((Number) m.get("userId")).longValue(), BigDecimal.ZERO));
            Map<String, Map<String, Object>> byCat = new LinkedHashMap<>();
            List<Map<String, Object>> recent = new ArrayList<>();
            BigDecimal spent = BigDecimal.ZERO;
            try (PreparedStatement ps = c.prepareStatement("SELECT e.id, e.user_id, e.amount, e.note, e.spent_at, cat.code, cat.name_ar, "
                    + "cat.name_en, cat.color, cat.icon, cat.essential FROM expenses e JOIN categories cat ON cat.id = e.category_id "
                    + "JOIN household_members hm ON hm.user_id = e.user_id AND hm.household_id = ? "
                    + "WHERE e.shared = 1 AND e.spent_at >= ? AND e.spent_at < ? ORDER BY e.spent_at DESC, e.id DESC")) {
                ps.setLong(1, id);
                ps.setLong(2, range[0]);
                ps.setLong(3, range[1]);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        BigDecimal a = new BigDecimal(rs.getString(3));
                        long by = rs.getLong(2);
                        spent = spent.add(a);
                        byMember.merge(by, a, BigDecimal::add);
                        String key = rs.getString(6) == null ? rs.getString(7) : rs.getString(6);
                        Map<String, Object> cat = byCat.computeIfAbsent(key, k -> new LinkedHashMap<>());
                        if (cat.isEmpty()) {
                            cat.put("code", key);
                            cat.put("nameAr", rs.getString(7));
                            cat.put("nameEn", rs.getString(8));
                            cat.put("color", rs.getString(9));
                            cat.put("icon", rs.getString(10));
                            cat.put("total", BigDecimal.ZERO);
                        }
                        cat.put("total", ((BigDecimal) cat.get("total")).add(a));
                        if (recent.size() < 30) {
                            Map<String, Object> e = new LinkedHashMap<>();
                            e.put("id", rs.getLong(1));
                            e.put("amount", Money.of(a));
                            e.put("note", rs.getString(4));
                            e.put("spentAt", rs.getLong(5));
                            e.put("categoryAr", rs.getString(7));
                            e.put("categoryEn", rs.getString(8));
                            e.put("color", rs.getString(9));
                            e.put("icon", rs.getString(10));
                            e.put("byId", by);
                            e.put("byMe", by == userId);
                            recent.add(e);
                        }
                    }
                }
            }
            for (Map<String, Object> m : members) {
                long uid = ((Number) m.get("userId")).longValue();
                m.put("spent", Money.of(byMember.getOrDefault(uid, BigDecimal.ZERO)));
                m.put("me", uid == userId);
            }
            Map<Long, String> names = new LinkedHashMap<>();
            members.forEach(m -> names.put(((Number) m.get("userId")).longValue(), (String) m.get("name")));
            recent.forEach(e -> e.put("by", names.getOrDefault((Long) e.get("byId"), "—")));
            List<Map<String, Object>> cats = new ArrayList<>(byCat.values());
            cats.forEach(x -> x.put("total", Money.of((BigDecimal) x.get("total"))));
            cats.sort((a, b) -> ((BigDecimal) b.get("total")).compareTo((BigDecimal) a.get("total")));
            BigDecimal budget = budget(c, id, ym);
            out.put("members", members);
            out.put("spent", Money.of(spent));
            out.put("budget", budget);
            out.put("left", budget == null ? null : Money.of(budget.subtract(spent)));
            out.put("categories", cats);
            out.put("recent", recent);
            out.put("daysLeft", coach.daysLeft(userId, ym));
            return out;
        });
    }

    public Map<String, Object> setBudget(long userId, BigDecimal amount) {
        BigDecimal a = Money.requirePositive(amount);
        YearMonth ym = coach.current(userId);
        db.inTransaction(c -> {
            long id = require(c, userId);
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO household_budgets (household_id, month, amount) VALUES (?, ?, ?) "
                    + "ON CONFLICT(household_id, month) DO UPDATE SET amount = excluded.amount")) {
                ps.setLong(1, id);
                ps.setString(2, ym.toString());
                ps.setString(3, a.toPlainString());
                ps.executeUpdate();
            }
            return null;
        });
        return view(userId, null);
    }

    /** A few lines about the household for the AI coach (empty when not in one). */
    public String describe(long userId) {
        try {
            Map<String, Object> v = view(userId, null);
            if (!Boolean.TRUE.equals(v.get("inHousehold"))) {
                return "";
            }
            StringBuilder b = new StringBuilder("مصاريف البيت المشتركة الشهر ده (")
                    .append(((List<?>) v.get("members")).size()).append(" أفراد): صرفوا ").append(v.get("spent"));
            if (v.get("budget") != null) {
                b.append(" من ميزانية بيت ").append(v.get("budget")).append("، فاضل ").append(v.get("left"));
            }
            b.append(". حسب البند: ");
            for (Object o : (List<?>) v.get("categories")) {
                Map<?, ?> m = (Map<?, ?>) o;
                b.append(m.get("nameAr")).append(" ").append(m.get("total")).append("، ");
            }
            return b.append('\n').toString();
        } catch (RuntimeException e) {
            return "";
        }
    }

    // ------------------------------------------------------------------ shopping list

    public List<Map<String, Object>> shopping(long userId) {
        return db.read(c -> {
            long id = require(c, userId);
            List<Map<String, Object>> out = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT s.id, s.text, s.added_by, a.full_name, s.bought_by, b.full_name, s.bought_at "
                    + "FROM shopping_items s JOIN users a ON a.id = s.added_by LEFT JOIN users b ON b.id = s.bought_by "
                    + "WHERE s.household_id = ? AND (s.bought_at IS NULL OR s.bought_at > ?) ORDER BY s.bought_at IS NOT NULL, s.id DESC")) {
                ps.setLong(1, id);
                ps.setLong(2, BankClock.nowMillis() - 3L * 24 * 3600 * 1000);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("id", rs.getLong(1));
                        m.put("text", rs.getString(2));
                        m.put("addedBy", first(rs.getString(4)));
                        m.put("bought", rs.getObject(5) != null);
                        m.put("boughtBy", rs.getObject(5) == null ? null : first(rs.getString(6)));
                        out.add(m);
                    }
                }
            }
            return out;
        });
    }

    public List<Map<String, Object>> addItem(long userId, String text) {
        String t = text == null ? "" : text.strip();
        if (t.isEmpty() || t.length() > 60) {
            throw new ValidationException("Write the item in under 60 characters.");
        }
        db.inTransaction(c -> {
            long id = require(c, userId);
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO shopping_items (household_id, text, added_by, created_at) VALUES (?, ?, ?, ?)")) {
                ps.setLong(1, id);
                ps.setString(2, t);
                ps.setLong(3, userId);
                ps.setLong(4, BankClock.nowMillis());
                ps.executeUpdate();
            }
            return null;
        });
        return shopping(userId);
    }

    public List<Map<String, Object>> toggleItem(long userId, long itemId) {
        db.inTransaction(c -> {
            long id = require(c, userId);
            try (PreparedStatement ps = c.prepareStatement("UPDATE shopping_items SET bought_by = CASE WHEN bought_at IS NULL THEN ? ELSE NULL END, "
                    + "bought_at = CASE WHEN bought_at IS NULL THEN ? ELSE NULL END WHERE id = ? AND household_id = ?")) {
                ps.setLong(1, userId);
                ps.setLong(2, BankClock.nowMillis());
                ps.setLong(3, itemId);
                ps.setLong(4, id);
                if (ps.executeUpdate() == 0) {
                    throw new NotFoundException("Item not found.");
                }
            }
            return null;
        });
        return shopping(userId);
    }

    public List<Map<String, Object>> deleteItem(long userId, long itemId) {
        db.inTransaction(c -> {
            long id = require(c, userId);
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM shopping_items WHERE id = ? AND household_id = ?")) {
                ps.setLong(1, itemId);
                ps.setLong(2, id);
                ps.executeUpdate();
            }
            return null;
        });
        return shopping(userId);
    }

    // ------------------------------------------------------------------ helpers

    public boolean inHousehold(long userId) {
        return db.read(c -> householdOf(c, userId) != null);
    }

    private static Long householdOf(Connection c, long userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT household_id FROM household_members WHERE user_id = ?")) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : null;
            }
        }
    }

    private static long require(Connection c, long userId) throws SQLException {
        Long id = householdOf(c, userId);
        if (id == null) {
            throw new NotFoundException("You're not in a household.");
        }
        return id;
    }

    private static long ownerOf(Connection c, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT owner_id FROM households WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : -1;
            }
        }
    }

    private static List<Map<String, Object>> members(Connection c, long id) throws SQLException {
        List<Map<String, Object>> out = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT u.id, u.full_name FROM household_members m JOIN users u ON u.id = m.user_id "
                + "WHERE m.household_id = ? ORDER BY m.joined_at, u.id")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("userId", rs.getLong(1));
                    m.put("name", first(rs.getString(2)));
                    out.add(m);
                }
            }
        }
        return out;
    }

    private static String name(Connection c, long userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT full_name FROM users WHERE id = ?")) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? first(rs.getString(1)) : "—";
            }
        }
    }

    /** First name only: members see each other's first names. */
    private static String first(String full) {
        if (full == null || full.isBlank()) {
            return "—";
        }
        return full.strip().split("\\s+")[0];
    }

    private static BigDecimal budget(Connection c, long id, YearMonth ym) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT amount FROM household_budgets WHERE household_id = ? AND month <= ? "
                + "ORDER BY month DESC LIMIT 1")) {
            ps.setLong(1, id);
            ps.setString(2, ym.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new BigDecimal(rs.getString(1)) : null;
            }
        }
    }

    private static void addMember(Connection c, long id, long userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO household_members (household_id, user_id, joined_at) VALUES (?, ?, ?)")) {
            ps.setLong(1, id);
            ps.setLong(2, userId);
            ps.setLong(3, BankClock.nowMillis());
            ps.executeUpdate();
        }
    }

    private static String newCode(Connection c) throws SQLException {
        for (int tries = 0; tries < 20; tries++) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 6; i++) {
                b.append(ALPHABET.charAt(RNG.nextInt(ALPHABET.length())));
            }
            try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM households WHERE code = ?")) {
                ps.setString(1, b.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return b.toString();
                    }
                }
            }
        }
        throw new IllegalStateException("Could not make a household code.");
    }

    private static void exec(Connection c, String sql, long arg) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, arg);
            ps.executeUpdate();
        }
    }
}

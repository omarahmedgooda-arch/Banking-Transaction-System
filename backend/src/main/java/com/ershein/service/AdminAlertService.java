package com.ershein.service;

import com.ershein.db.Database;
import com.ershein.model.Role;
import com.ershein.model.User;
import com.ershein.util.BankClock;
import com.ershein.util.Money;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Live alerts for bank staff. Every 30 seconds it reads what happened since the last check (the audit log and the
 * transactions) and raises an alert for things a person should look at: a large transfer, a transfer held for review,
 * a locked customer, many wrong passwords or card declines in a short time, a review or cash deposit left waiting.
 * Alerts show in the admin bell and go to the Telegram of staff who linked it. Staff acknowledge them.
 */
public class AdminAlertService {

    static final BigDecimal LARGE = new BigDecimal("20000");
    private static final long TEN_MIN = 10 * 60_000L;

    private final Database db;
    private final Repositories repos;
    private final AdminService admin;
    private final CashService cash;
    private final TelegramService telegram;
    private long lastAudit = -1;
    private long lastTx = -1;

    public AdminAlertService(Database db, Repositories repos, AdminService admin, CashService cash, TelegramService telegram) {
        this.db = db;
        this.repos = repos;
        this.admin = admin;
        this.cash = cash;
        this.telegram = telegram;
        db.inTransaction(c -> {
            try (var st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS admin_alerts (id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT NOT NULL, "
                        + "severity TEXT NOT NULL, title TEXT NOT NULL, message TEXT NOT NULL, dedupe TEXT UNIQUE, "
                        + "created_at INTEGER NOT NULL, ack_by TEXT, ack_at INTEGER)");
            }
            return null;
        });
        var ex = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "admin-alerts");
            t.setDaemon(true);
            return t;
        });
        ex.scheduleWithFixedDelay(this::safeScan, 15, 30, TimeUnit.SECONDS);
    }

    // ------------------------------------------------------------ reading and acknowledging

    public List<Map<String, Object>> list(boolean openOnly, int limit) {
        return db.read(c -> {
            List<Map<String, Object>> out = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT id, kind, severity, title, message, created_at, ack_by, ack_at "
                    + "FROM admin_alerts " + (openOnly ? "WHERE ack_at IS NULL " : "") + "ORDER BY id DESC LIMIT ?")) {
                ps.setInt(1, Math.max(1, Math.min(limit, 200)));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> a = new LinkedHashMap<>();
                        a.put("id", rs.getLong(1));
                        a.put("kind", rs.getString(2));
                        a.put("severity", rs.getString(3));
                        a.put("title", rs.getString(4));
                        a.put("message", rs.getString(5));
                        a.put("createdAt", rs.getLong(6));
                        a.put("ackBy", rs.getString(7));
                        long ack = rs.getLong(8);
                        a.put("ackAt", rs.wasNull() ? null : ack);
                        out.add(a);
                    }
                }
            }
            return out;
        });
    }

    public int openCount() {
        return db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM admin_alerts WHERE ack_at IS NULL");
                 ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        });
    }

    public void ack(String adminName, Long id) {
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE admin_alerts SET ack_by = ?, ack_at = ? WHERE ack_at IS NULL"
                    + (id == null ? "" : " AND id = ?"))) {
                ps.setString(1, adminName);
                ps.setLong(2, BankClock.nowMillis());
                if (id != null) {
                    ps.setLong(3, id);
                }
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** Numbers per day for the admin charts. */
    public List<Map<String, Object>> stats(int days) {
        int n = Math.max(3, Math.min(days, 60));
        LocalDate today = BankClock.now().toLocalDate();
        return db.read(c -> {
            List<Map<String, Object>> out = new ArrayList<>();
            for (int i = n - 1; i >= 0; i--) {
                LocalDate d = today.minusDays(i);
                long from = d.atStartOfDay(BankClock.ZONE).toInstant().toEpochMilli();
                long to = d.plusDays(1).atStartOfDay(BankClock.ZONE).toInstant().toEpochMilli();
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("day", d.toString());
                BigDecimal volume = BigDecimal.ZERO;
                int transfers = 0;
                int held = 0;
                try (PreparedStatement ps = c.prepareStatement("SELECT type, status, amount FROM transactions WHERE created_at >= ? AND created_at < ?")) {
                    ps.setLong(1, from);
                    ps.setLong(2, to);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            if ("TRANSFER".equals(rs.getString(1))) {
                                transfers++;
                                volume = volume.add(new BigDecimal(rs.getString(3)));
                            }
                            String st = rs.getString(2);
                            if (st != null && (st.startsWith("PENDING") || "REJECTED".equals(st) || "BLOCKED".equals(st))) {
                                held++;
                            }
                        }
                    }
                }
                m.put("transfers", transfers);
                m.put("volume", Money.of(volume));
                m.put("held", held);
                try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM audit_log WHERE action = 'REGISTER' AND ts >= ? AND ts < ?")) {
                    ps.setLong(1, from);
                    ps.setLong(2, to);
                    try (ResultSet rs = ps.executeQuery()) {
                        m.put("signups", rs.next() ? rs.getInt(1) : 0);
                    }
                }
                out.add(m);
            }
            return out;
        });
    }

    // ------------------------------------------------------------ scanning

    private void safeScan() {
        try {
            scan();
        } catch (RuntimeException e) {
            System.err.println("[admin-alerts] " + e.getMessage());
        }
    }

    /** One pass; public so local automation can run it at once. */
    public synchronized void scan() {
        long now = BankClock.nowMillis();
        List<String[]> raised = new ArrayList<>();
        db.inTransaction(c -> {
            if (lastAudit < 0) {
                lastAudit = maxId(c, "audit_log") ;
                lastTx = maxId(c, "transactions");
                lastAudit = Math.max(0, lastAudit - 200); // look a little back after a restart
                lastTx = Math.max(0, lastTx - 200);
            }
            Map<String, Integer> failedLogins = new HashMap<>();
            int cardDeclines = 0;
            try (PreparedStatement ps = c.prepareStatement("SELECT id, ts, actor, action, details FROM audit_log WHERE id > ? ORDER BY id")) {
                ps.setLong(1, lastAudit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        long id = rs.getLong(1);
                        lastAudit = id;
                        String actor = rs.getString(3);
                        String action = rs.getString(4);
                        String details = rs.getString(5);
                        switch (action) {
                            case "USER_LOCKED" -> raise(c, raised, "LOCKED", "high", "يوزر اتقفل",
                                    actor + ": " + details, "audit:" + id);
                            case "TX_HELD" -> raise(c, raised, "HELD", "high", "تحويل اتوقف للمراجعة",
                                    actor + ": " + details, "audit:" + id);
                            case "PIN_LOCKED" -> raise(c, raised, "PIN", "medium", "الرقم السري اتقفل",
                                    actor + " غلط في الـ PIN 3 مرات.", "audit:" + id);
                            case "LOGIN_FAILED" -> failedLogins.merge(actor, 1, Integer::sum);
                            case "CARD_DECLINED" -> cardDeclines++;
                            default -> { }
                        }
                    }
                }
            }
            // Many wrong passwords for one name in the last 10 minutes.
            for (String who : failedLogins.keySet()) {
                int n = countSince(c, "LOGIN_FAILED", who, now - TEN_MIN);
                if (n >= 5) {
                    raise(c, raised, "LOGINS", "medium", "محاولات دخول غلط كتير",
                            n + " محاولات غلط على " + who + " في آخر 10 دقايق.", "logins:" + who + ":" + (now / TEN_MIN));
                }
            }
            if (cardDeclines > 0) {
                int n = countSince(c, "CARD_DECLINED", null, now - TEN_MIN);
                if (n >= 3) {
                    raise(c, raised, "CARD", "medium", "كروت بتترفض كتير", n + " عمليات كارت اترفضت في آخر 10 دقايق.",
                            "cards:" + (now / TEN_MIN));
                }
            }
            // Large transfers.
            try (PreparedStatement ps = c.prepareStatement("SELECT t.id, t.reference, t.amount, t.status, u.username FROM transactions t "
                    + "JOIN users u ON u.id = t.initiated_by WHERE t.id > ? AND t.type = 'TRANSFER' ORDER BY t.id")) {
                ps.setLong(1, lastTx);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        lastTx = rs.getLong(1);
                        BigDecimal amt = new BigDecimal(rs.getString(3));
                        if (amt.compareTo(LARGE) >= 0) {
                            raise(c, raised, "LARGE", "medium", "تحويل كبير",
                                    rs.getString(5) + " حوّل " + Money.format(amt) + " (" + rs.getString(2) + ", " + rs.getString(4) + ").",
                                    "tx:" + rs.getLong(1));
                        }
                    }
                }
            }
            return null;
        });
        // Things left waiting.
        for (AdminService.ReviewItem r : admin.reviewQueue()) {
            if (now - r.createdAt() > TEN_MIN) {
                db.inTransaction(c -> {
                    raise(c, raised, "WAITING", "high", "تحويل مستني مراجعة من أكتر من 10 دقايق",
                            r.username() + ": " + Money.format(r.amount()) + " (" + r.reference() + ").", "wait:" + r.transactionId());
                    return null;
                });
            }
        }
        for (CashService.Request q : cash.pendingCash()) {
            db.inTransaction(c -> {
                raise(c, raised, "CASH", "low", "إيداع كاش مستني الموظف",
                        Money.format(q.amount()) + " برقم مرجعي " + q.reference() + ".", "cash:" + q.id());
                return null;
            });
        }
        if (!raised.isEmpty()) {
            List<User> staff = db.read(c -> repos.users().findByRole(c, Role.ADMIN));
            for (String[] a : raised) {
                for (User s : staff) {
                    telegram.send(s.getId(), "🚨 " + a[0] + "\n" + a[1]);
                }
            }
        }
    }

    private static void raise(Connection c, List<String[]> raised, String kind, String severity, String title, String message,
                              String dedupe) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT OR IGNORE INTO admin_alerts (kind, severity, title, message, dedupe, created_at) "
                + "VALUES (?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, kind);
            ps.setString(2, severity);
            ps.setString(3, title);
            ps.setString(4, message.length() > 300 ? message.substring(0, 300) : message);
            ps.setString(5, dedupe);
            ps.setLong(6, BankClock.nowMillis());
            if (ps.executeUpdate() == 1) {
                raised.add(new String[] {title, message});
            }
        }
    }

    private static int countSince(Connection c, String action, String actor, long since) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM audit_log WHERE action = ? AND ts >= ?"
                + (actor == null ? "" : " AND actor = ?"))) {
            ps.setString(1, action);
            ps.setLong(2, since);
            if (actor != null) {
                ps.setString(3, actor);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private static long maxId(Connection c, String table) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT COALESCE(MAX(id), 0) FROM " + table); // table is a constant
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    }
}

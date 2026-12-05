package com.ershak.service;

import com.ershak.coach.CoachService;
import com.ershak.db.Database;
import com.ershak.exception.ValidationException;
import com.ershak.model.Account;
import com.ershak.model.AccountType;
import com.ershak.model.SavingsGoal;
import com.ershak.util.BankClock;
import com.ershak.util.Money;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A budget that bends: when the month's budget runs low, the customer raises it and says where the money comes from:
 * a savings goal (the money really moves back to the account), the savings account (moved to the current account),
 * or somewhere else (a gift, extra work: only the number goes up). Each raise is recorded for the month's summary.
 */
public class BudgetTopUpService {

    public static final List<String> SOURCES = List.of("GOAL", "SAVINGS", "OTHER");

    private final Database db;
    private final Repositories repos;
    private final SettingsService settings;
    private final CoachService coach;
    private final GoalService goals;
    private final TransactionService transactions;
    private final NotificationService notifications;

    public BudgetTopUpService(Database db, Repositories repos, SettingsService settings, CoachService coach, GoalService goals,
                              TransactionService transactions, NotificationService notifications) {
        this.db = db;
        this.repos = repos;
        this.settings = settings;
        this.coach = coach;
        this.goals = goals;
        this.transactions = transactions;
        this.notifications = notifications;
        db.inTransaction(c -> {
            try (var st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS budget_topups (id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER NOT NULL, "
                        + "month TEXT NOT NULL, amount TEXT NOT NULL, source TEXT NOT NULL, label TEXT, created_at INTEGER NOT NULL)");
            }
            return null;
        });
    }

    public Map<String, Object> raise(long userId, BigDecimal rawAmount, String source, Long goalId, String note) {
        BigDecimal amount = Money.requirePositive(rawAmount);
        String src = source == null ? "" : source.trim().toUpperCase();
        if (!SOURCES.contains(src)) {
            throw new ValidationException("Pick where the money comes from: a goal, your savings account, or somewhere else.");
        }
        String month = YearMonth.from(BankClock.now()).toString();
        CoachService.Overview ov = coach.overview(userId, month);
        if (ov.budget() == null) {
            throw new ValidationException("NO_BUDGET", "Set this month's budget first.");
        }
        String label;
        switch (src) {
            case "GOAL" -> {
                if (goalId == null) {
                    throw new ValidationException("Pick the goal.");
                }
                SavingsGoal g = goals.withdraw(userId, goalId, amount);
                label = g.getName();
            }
            case "SAVINGS" -> {
                Account savings = null;
                Account current = null;
                for (Account a : db.read(c -> repos.accounts().findByUser(c, userId, settings.current()))) {
                    if (a.getType() == AccountType.SAVINGS && savings == null) {
                        savings = a;
                    } else if (a.getType() == AccountType.CURRENT && current == null) {
                        current = a;
                    }
                }
                if (savings == null || current == null) {
                    throw new ValidationException("You need a savings and a current account for this.");
                }
                var r = transactions.transfer(userId, savings.getId(), current.getAccountNumber(), amount, "Budget top-up from savings");
                if (!"COMPLETED".equals(String.valueOf(r.transaction().getStatus()))) {
                    throw new ValidationException("TOPUP_PENDING", "The move from savings is waiting for review, so the budget didn't change yet.");
                }
                label = savings.getMaskedNumber();
            }
            default -> label = note == null || note.isBlank() ? "Other" : note.trim().substring(0, Math.min(note.trim().length(), 40));
        }
        BigDecimal newBudget = Money.of(ov.budget().add(amount));
        coach.setBudget(userId, month, newBudget);
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO budget_topups (user_id, month, amount, source, label, created_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?)")) {
                ps.setLong(1, userId);
                ps.setString(2, month);
                ps.setString(3, amount.toPlainString());
                ps.setString(4, src);
                ps.setString(5, label);
                ps.setLong(6, BankClock.nowMillis());
                ps.executeUpdate();
            }
            notifications.notify(c, userId, "COACH", "Budget raised",
                    "+" + Money.format(amount) + " (" + label + "). This month's budget is now " + Money.format(newBudget) + ".",
                    "زوّدت الميزانية",
                    "+" + Money.format(amount) + " (" + label + "). ميزانية الشهر بقت " + Money.format(newBudget) + ".");
            return null;
        });
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("budget", newBudget);
        out.put("added", amount);
        out.put("topups", list(userId, month));
        return out;
    }

    public List<Map<String, Object>> list(long userId, String month) {
        String m = month == null || month.isBlank() ? YearMonth.from(BankClock.now()).toString() : month;
        return db.read(c -> {
            List<Map<String, Object>> out = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT amount, source, label, created_at FROM budget_topups "
                    + "WHERE user_id = ? AND month = ? ORDER BY id")) {
                ps.setLong(1, userId);
                ps.setString(2, m);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> t = new LinkedHashMap<>();
                        t.put("amount", new BigDecimal(rs.getString(1)));
                        t.put("source", rs.getString(2));
                        t.put("label", rs.getString(3));
                        t.put("createdAt", rs.getLong(4));
                        out.add(t);
                    }
                }
            }
            return out;
        });
    }
}

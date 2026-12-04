package com.ershak.service;

import com.ershak.model.Account;
import com.ershak.model.AccountType;
import com.ershak.model.Role;
import com.ershak.model.SavingsGoal;
import com.ershak.model.User;
import com.ershak.util.BankClock;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZonedDateTime;

/**
 * Creates the first bank officer and, optionally, demo customers with some history,
 * so the system can be shown right after the first start.
 */
public final class Seeder {

    public static final String ADMIN_USERNAME = "admin";
    public static final String ADMIN_PASSWORD = "Admin@2026";

    /** On a public server, set ERSHAK_ADMIN_PASSWORD so the officers do not start with the published password. */
    private static String officerPassword() {
        String v = System.getenv("ERSHAK_ADMIN_PASSWORD");
        return v == null || v.isBlank() ? ADMIN_PASSWORD : v;
    }
    public static final String DEMO_PASSWORD = "Ershak@2026";

    /** The password every seeded customer starts with. On a public server set ERSHAK_TEAM_PASSWORD and share it privately. */
    public static String teamPassword() {
        String v = System.getenv("ERSHAK_TEAM_PASSWORD");
        return v == null || v.isBlank() ? DEMO_PASSWORD : v;
    }

    /** True when the published demo passwords are in use (local runs), so the login page may show them. */
    public static boolean publicDemo() {
        String v = System.getenv("ERSHAK_TEAM_PASSWORD");
        return v == null || v.isBlank();
    }

    private Seeder() {
    }

    public static void seed(Bank bank, boolean demoData) {
        boolean hasAdmin = bank.db.read(c -> !bank.repos.users().findByRole(c, Role.ADMIN).isEmpty());
        if (!hasAdmin) {
            bank.db.inTransaction(c -> {
                User admin = new User("Bank Officer", "officer@ershak.bank", "01000000000", ADMIN_USERNAME, Role.ADMIN);
                AuthService.setPassword(admin, officerPassword());
                admin.setMustChangePassword(true);
                admin.setCreatedAt(BankClock.nowMillis());
                bank.repos.users().insert(c, admin);
                bank.audit.append(c, "system", "ADMIN_CREATED", "Default officer account");
                return null;
            });
        }
        if (demoData) {
            try {
                DemoUsers.run(bank);
            } catch (RuntimeException e) {
                // Never stop the bank from starting because of demo data.
                System.err.println("[demo-users] " + e);
            }
        }
    }

    static String officerPasswordFor(String username) {
        return officerPassword();
    }

    /** Three months of everyday spending and a 9,000 EGP budget for one seeded customer (skipped if a budget exists). */
    static void giveCoachHistory(Bank bank, long userId) {
        seedCoach(bank, java.util.Set.of(userId));
    }

    /**
     * Gives every demo customer three months of everyday spending and a 9,000 EGP monthly budget,
     * so the coach screens (mood, analysis, alerts, goal plan) have something real to show.
     * Skips customers who already have a budget.
     */
    private static void seedCoach(Bank bank, java.util.Set<Long> only) {
        com.ershak.coach.CoachDao dao = new com.ershak.coach.CoachDao();
        java.time.YearMonth now = java.time.YearMonth.from(BankClock.now());
        int today = BankClock.now().getDayOfMonth();
        // day of month, category code, amount, note, merchant (outings mostly on Thursday/Friday nights)
        Object[][] month = {
            {1, "subscriptions", "165", "Netflix", "NETFLIX"}, {1, "subscriptions", "175", "شاهد", "SHAHID"},
            {2, "groceries", "620", "طلبات البيت", "CARREFOUR"}, {3, "transport", "180", "بنزين", "WATANIYA"},
            {4, "outings", "240", "قهوة", "STARBUCKS"}, {5, "bills", "650", "فاتورة الكهربا", null},
            {6, "outings", "320", "عشا مع الشلة", "TALABAT"}, {7, "transport", "120", "أوبر", "UBER"},
            {8, "groceries", "410", "خضار وفاكهة", null}, {9, "bills", "450", "النت", "WE"},
            {10, "health", "210", "دوا", "EL EZABY"}, {11, "clothes", "610", "قميص وبنطلون", "DEFACTO"},
            {12, "outings", "180", "سينما", "VOX"}, {13, "outings", "260", "كافيه", null},
            {14, "groceries", "520", "طلبات البيت", "SEOUDI"}, {15, "bills", "300", "كارت فودافون", "VODAFONE"},
            {16, "transport", "200", "بنزين", "WATANIYA"}, {17, "charity", "200", "صدقة", "RESALA"},
            {18, "outings", "200", "قهوة مع الشغل", null}, {20, "groceries", "300", "عيش ولبن", null},
            {21, "transport", "150", "مواصلات", null}, {22, "bills", "150", "الغاز", null},
            {24, "gifts", "350", "هدية عيد ميلاد", null}, {25, "outings", "340", "خروجة الويك إند", null},
            {27, "groceries", "450", "طلبات البيت", "CARREFOUR"}, {28, "health", "120", "كشف", null},
        };
        for (User u : bank.db.read(c -> bank.repos.users().findByRole(c, Role.CUSTOMER))) {
            if (!only.contains(u.getId())) {
                continue;
            }
            boolean has = bank.db.read(c -> dao.latestBudget(c, u.getId(), now.toString()).isPresent());
            if (has) {
                continue;
            }
            bank.db.inTransaction(c -> {
                for (int back = 2; back >= 0; back--) {
                    java.time.YearMonth ym = now.minusMonths(back);
                    dao.putBudget(c, u.getId(), ym.toString(), new BigDecimal("9000"));
                    for (Object[] e : month) {
                        int day = (Integer) e[0];
                        if (day > ym.lengthOfMonth() || (back == 0 && day > today)) {
                            continue;
                        }
                        BigDecimal amount = new BigDecimal((String) e[2]);
                        // Last month people went out less, so this month shows a real increase.
                        if (back == 1 && "outings".equals(e[1])) {
                            amount = amount.multiply(new BigDecimal("0.7")).setScale(0, java.math.RoundingMode.HALF_UP);
                        }
                        long cat = dao.findBuiltInByCode(c, (String) e[1]).orElseThrow().id();
                        long when = ym.atDay(day).atTime(20, 0).atZone(BankClock.ZONE).toInstant().toEpochMilli();
                        dao.insertExpense(c, new com.ershak.coach.Expense(0, u.getId(), cat, amount.setScale(2),
                                (String) e[3], (String) e[4], com.ershak.coach.ExpenseSource.MANUAL, when, when));
                    }
                }
                return null;
            });
        }
    }

    private static void at(ZonedDateTime time) {
        BankClock.useClock(Clock.fixed(time.toInstant(), BankClock.ZONE));
    }
}

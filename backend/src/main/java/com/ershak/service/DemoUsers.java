package com.ershak.service;

import com.ershak.model.Account;
import com.ershak.model.AccountType;
import com.ershak.model.Role;
import com.ershak.model.User;
import com.ershak.util.BankClock;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The QA and scenario users of December 2026.
 * Once (a row in {@code migrations}), the old demo users are removed with everything they own; then the new set is
 * created if missing: a customer and an officer per team member, one customer per test scenario, the automation pair,
 * and a demo pair for the discussion. People who registered themselves are never touched.
 */
public final class DemoUsers {

    static final String MIGRATION = "2026-12-new-qa-users";

    /** Old seeded users, removed once. */
    static final List<String> OLD = List.of("omar.ahmed", "sara.mahmoud", "mona.khaled", "youssef.gomaa",
            "youel", "mohamed.shaaban", "mohamed.hany", "asmaa", "eng.ahmed", "omar.mostafa", "test", "auto.customer", "test.new",
            "youel.admin", "shaaban.admin", "hany.admin", "asmaa.admin", "ahmed.admin", "omar.mostafa.admin", "auto.officer");

    record Person(String name, String username, String phone, String email) {
    }

    /** One per team member: a customer with everything, and an officer. */
    static final List<Person> TEAM = List.of(
            new Person("Omar Ahmed", "qa.omar", "01023330001", "omarahmedgooda@gmail.com"),
            new Person("Omar Mostafa", "qa.omarm", "01023330002", "omarmostafa1777@gmail.com"),
            new Person("Youel", "qa.youel", "01023330003", "uoeelrostom@gmail.com"),
            new Person("Mohamed Hany", "qa.hany", "01023330004", "mohamedhanymohamedhassan@gmail.com"),
            new Person("Mohamed Shaaban", "qa.shaaban", "01023330005", "mohamedsmoc5@gmail.com"),
            new Person("Asmaa", "qa.asmaa", "01023330006", "asmaaabobakr268@gmail.com"));

    private DemoUsers() {
    }

    public static void run(Bank bank) {
        boolean done = bank.db.inTransaction(c -> {
            try (var st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS migrations (name TEXT PRIMARY KEY, ran_at INTEGER NOT NULL)");
            }
            try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM migrations WHERE name = ?")) {
                ps.setString(1, MIGRATION);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            }
        });
        if (!done) {
            int removed = removeOld(bank);
            bank.db.inTransaction(c -> {
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO migrations (name, ran_at) VALUES (?, ?)")) {
                    ps.setString(1, MIGRATION);
                    ps.setLong(2, BankClock.nowMillis());
                    ps.executeUpdate();
                }
                bank.audit.append(c, "system", "DEMO_USERS_RESET", removed + " old demo users removed");
                return null;
            });
            System.out.println("[demo-users] removed " + removed + " old demo users");
        }
        seed(bank);
    }

    // ------------------------------------------------------------ removing the old users

    static int removeOld(Bank bank) {
        return bank.db.inTransaction(c -> {
            List<Long> ids = new ArrayList<>();
            for (String u : OLD) {
                bank.repos.users().findByUsername(c, u).ifPresent(x -> ids.add(x.getId()));
            }
            if (ids.isEmpty()) {
                return 0;
            }
            String uin = ids.stream().map(String::valueOf).collect(Collectors.joining(","));
            List<Long> acc = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT id FROM accounts WHERE user_id IN (" + uin + ")");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    acc.add(rs.getLong(1));
                }
            }
            String ain = acc.isEmpty() ? "-1" : acc.stream().map(String::valueOf).collect(Collectors.joining(","));
            long keeper = bank.repos.users().findByRole(c, Role.ADMIN).stream().map(User::getId)
                    .filter(id -> !ids.contains(id)).findFirst().orElse(-1L);
            try (var st = c.createStatement()) {
                // A transfer between an old user and someone who stays keeps the other person's side.
                st.executeUpdate("UPDATE transactions SET from_account_id = NULL WHERE from_account_id IN (" + ain + ") "
                        + "AND to_account_id IS NOT NULL AND to_account_id NOT IN (" + ain + ")");
                st.executeUpdate("UPDATE transactions SET to_account_id = NULL WHERE to_account_id IN (" + ain + ") "
                        + "AND from_account_id IS NOT NULL AND from_account_id NOT IN (" + ain + ")");
                if (keeper > 0) {
                    st.executeUpdate("UPDATE transactions SET initiated_by = " + keeper + " WHERE initiated_by IN (" + uin + ") "
                            + "AND ((from_account_id IS NOT NULL AND from_account_id NOT IN (" + ain + ")) "
                            + "OR (to_account_id IS NOT NULL AND to_account_id NOT IN (" + ain + ")))");
                }
                List<String> tables = new ArrayList<>();
                try (ResultSet rs = st.executeQuery("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'")) {
                    while (rs.next()) {
                        tables.add(rs.getString(1));
                    }
                }
                tables.remove("audit_log"); // the audit chain is never edited
                tables.remove("users");
                tables.remove("accounts");
                // Transactions that go with them, and every row that points at those transactions (fraud checks, OTPs…).
                String txWhere = "(from_account_id IN (" + ain + ") OR from_account_id IS NULL) "
                        + "AND (to_account_id IN (" + ain + ") OR to_account_id IS NULL) "
                        + "AND (from_account_id IN (" + ain + ") OR to_account_id IN (" + ain + ") OR initiated_by IN (" + uin + "))";
                List<Long> txs = new ArrayList<>();
                try (ResultSet rs = st.executeQuery("SELECT id FROM transactions WHERE " + txWhere)) {
                    while (rs.next()) {
                        txs.add(rs.getLong(1));
                    }
                }
                String tin = txs.isEmpty() ? "-1" : txs.stream().map(String::valueOf).collect(Collectors.joining(","));
                for (String t : tables) {
                    for (String[] fk : foreignKeys(c, t)) { // {column, parent table, nullable}
                        if ("transactions".equals(fk[1]) && !"transactions".equals(t)) {
                            st.executeUpdate("DELETE FROM " + t + " WHERE " + fk[0] + " IN (" + tin + ")");
                        } else if ("users".equals(fk[1]) && !"user_id".equals(fk[0]) && !"initiated_by".equals(fk[0])) {
                            // e.g. reviewed_by: the officer goes, the record of the review stays.
                            st.executeUpdate("UPDATE " + t + " SET " + fk[0] + " = " + ("1".equals(fk[2]) || keeper < 0 ? "NULL" : String.valueOf(keeper))
                                    + " WHERE " + fk[0] + " IN (" + uin + ")");
                        }
                    }
                }
                // Children that point at a parent row of the old users.
                if (tables.contains("split_shares")) {
                    st.executeUpdate("DELETE FROM split_shares WHERE split_id IN (SELECT id FROM splits WHERE user_id IN (" + uin + "))");
                }
                if (tables.contains("card_payments")) {
                    st.executeUpdate("DELETE FROM card_payments WHERE card_id IN (SELECT id FROM cards WHERE user_id IN (" + uin + "))");
                }
                // Everything else that names one of their accounts or one of them. Foreign keys can make the order
                // matter, so tables that refuse are tried again after the others.
                List<String> pending = new ArrayList<>(tables);
                for (int pass = 0; pass < 6 && !pending.isEmpty(); pass++) {
                    List<String> next = new ArrayList<>();
                    for (String t : pending) {
                        Set<String> cols = columns(c, t);
                        try {
                            if ("transactions".equals(t)) {
                                st.executeUpdate("DELETE FROM transactions WHERE id IN (" + tin + ")");
                                continue;
                            }
                            if (cols.contains("account_id")) {
                                st.executeUpdate("DELETE FROM " + t + " WHERE account_id IN (" + ain + ")");
                            }
                            if (cols.contains("user_id")) {
                                st.executeUpdate("DELETE FROM " + t + " WHERE user_id IN (" + uin + ")");
                            }
                        } catch (SQLException fk) {
                            next.add(t);
                        }
                    }
                    pending = next;
                }
                if (!pending.isEmpty()) {
                    throw new SQLException("Could not clear " + pending);
                }
                st.executeUpdate("DELETE FROM accounts WHERE id IN (" + ain + ")");
                st.executeUpdate("DELETE FROM users WHERE id IN (" + uin + ")");
            }
            ids.forEach(bank.sessions::invalidateUser);
            return ids.size();
        });
    }

    /** Each foreign key of a table: column, parent table, and "1" if the column may be NULL. */
    private static List<String[]> foreignKeys(Connection c, String table) throws SQLException {
        List<String[]> out = new ArrayList<>();
        java.util.Map<String, Boolean> nullable = new java.util.HashMap<>();
        try (PreparedStatement ps = c.prepareStatement("PRAGMA table_info(" + table + ")"); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                nullable.put(rs.getString("name"), rs.getInt("notnull") == 0);
            }
        }
        try (PreparedStatement ps = c.prepareStatement("PRAGMA foreign_key_list(" + table + ")"); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String col = rs.getString("from");
                out.add(new String[] {col, rs.getString("table"), Boolean.TRUE.equals(nullable.get(col)) ? "1" : "0"});
            }
        }
        return out;
    }

    private static Set<String> columns(Connection c, String table) throws SQLException {
        Set<String> out = new java.util.HashSet<>();
        try (PreparedStatement ps = c.prepareStatement("PRAGMA table_info(" + table + ")"); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(rs.getString("name"));
            }
        }
        return out;
    }

    // ------------------------------------------------------------ the new set

    static void seed(Bank bank) {
        int i = 0;
        for (Person p : TEAM) {
            i++;
            String email = p.email() != null ? p.email() : p.username().replace('.', '_') + "@example.com";
            User u = customer(bank, p.name(), p.username(), p.phone(), email);
            if (u != null) {
                full(bank, u, new BigDecimal(25000 + i * 2500), new BigDecimal(30000 + i * 1000));
            }
            officer(bank, p.name() + " (Officer)", p.username() + ".admin", "0100333000" + i);
        }
        // The discussion pair.
        User demo = customer(bank, "Demo Customer", "demo", "01023339001", "demo@example.com");
        if (demo != null) {
            full(bank, demo, new BigDecimal("18000"), new BigDecimal("52000"));
        }
        officer(bank, "Demo Officer", "demo.admin", "01003339001");
        // Automation: scripts log in with these.
        User auto = customer(bank, "Automation", "auto.customer", "01023339002", "auto_customer@example.com");
        if (auto != null) {
            bank.accounts.open(auto.getId(), AccountType.CURRENT, new BigDecimal("40000"));
            bank.accounts.open(auto.getId(), AccountType.SAVINGS, new BigDecimal("20000"));
        }
        officer(bank, "Automation (Officer)", "auto.officer", "01003339002");
        scenarios(bank);
    }

    private static void scenarios(Bank bank) {
        String admin = "system";
        customer(bank, "Scenario New", "sc.new", "01023338001", "sc_new@example.com"); // no accounts on purpose

        User frozen = customer(bank, "Scenario Frozen", "sc.frozen", "01023338002", "sc_frozen@example.com");
        if (frozen != null) {
            Account a = bank.accounts.open(frozen.getId(), AccountType.CURRENT, new BigDecimal("9000"));
            bank.admin.setAccountFrozen(admin, a.getId(), true);
        }
        User locked = customer(bank, "Scenario Locked", "sc.locked", "01023338003", "sc_locked@example.com");
        if (locked != null) {
            bank.accounts.open(locked.getId(), AccountType.CURRENT, new BigDecimal("7000"));
            bank.admin.setUserLocked(admin, locked.getId(), true);
        }
        User low = customer(bank, "Scenario Low Balance", "sc.low", "01023338004", "sc_low@example.com");
        if (low != null) {
            bank.accounts.open(low.getId(), AccountType.SAVINGS, new BigDecimal("150"));
        }
        User budget = customer(bank, "Scenario Budget", "sc.budget", "01023338005", "sc_budget@example.com");
        if (budget != null) {
            bank.accounts.open(budget.getId(), AccountType.CURRENT, new BigDecimal("6000"));
            bank.accounts.open(budget.getId(), AccountType.SAVINGS, new BigDecimal("8000"));
            String month = YearMonth.from(BankClock.now()).toString();
            bank.coach.setBudget(budget.getId(), month, new BigDecimal("5000"));
            expense(bank, budget.getId(), "groceries", "2600", "طلبات الشهر", "Nile Hyper");
            expense(bank, budget.getId(), "bills", "1100", "كهربا ونت", null);
            expense(bank, budget.getId(), "outings", "600", "خروجات", null);
        }
        User gam = customer(bank, "Scenario Gameya", "sc.gameya", "01023338006", "sc_gameya@example.com");
        if (gam != null) {
            bank.accounts.open(gam.getId(), AccountType.CURRENT, new BigDecimal("12000"));
            LocalDate tomorrow = BankClock.now().toLocalDate().plusDays(1);
            bank.life.addGameya(gam.getId(), "جمعية الشغل", new BigDecimal("1000"), 10, 4,
                    YearMonth.from(tomorrow).minusMonths(2).toString(), tomorrow.getDayOfMonth(), "أم أحمد");
            bank.life.addDebt(gam.getId(), "I_OWE", "خالد", new BigDecimal("800"), BankClock.now().toLocalDate().toString(), "سلف");
        }
        User review = customer(bank, "Scenario Review", "sc.review", "01023338007", "sc_review@example.com");
        if (review != null) {
            Account a = bank.accounts.open(review.getId(), AccountType.CURRENT, new BigDecimal("60000"));
            // A big first transfer to someone new: the Fraud Guard holds it for an officer.
            String to = bank.db.read(c -> bank.repos.users().findByUsername(c, "demo"))
                    .flatMap(d -> bank.accounts.listForUser(d.getId()).stream().findFirst())
                    .map(Account::getAccountNumber).orElse(null);
            if (to != null) {
                try {
                    // At 3 am, most of the balance, to a new person: enough points to be held.
                    BankClock.useClock(java.time.Clock.fixed(BankClock.now().toLocalDate().atTime(3, 10)
                            .atZone(BankClock.ZONE).toInstant(), BankClock.ZONE));
                    var r = bank.transactions.transfer(review.getId(), a.getId(), to, new BigDecimal("57000"), "Car down payment");
                    System.out.println("[demo-users] sc.review transfer is " + r.transaction().getStatus());
                } catch (RuntimeException e) {
                    System.err.println("[demo-users] review transfer: " + e.getMessage());
                } finally {
                    BankClock.reset();
                }
            }
        }
    }

    /** Accounts, a card, three months of spending, a goal, a gam'eya and a debt. */
    private static void full(Bank bank, User u, BigDecimal current, BigDecimal savings) {
        Account cur = bank.accounts.open(u.getId(), AccountType.CURRENT, current);
        Account sav = bank.accounts.open(u.getId(), AccountType.SAVINGS, savings);
        try {
            bank.cards.mine(u.getId());
            var goal = bank.goals.create(u.getId(), sav.getId(), "مصيف الصيف", new BigDecimal("20000"),
                    BankClock.now().toLocalDate().plusMonths(6).withDayOfMonth(1).toString());
            bank.goals.contribute(u.getId(), goal.getId(), new BigDecimal("4000"));
            YearMonth now = YearMonth.from(BankClock.now());
            bank.life.addGameya(u.getId(), "جمعية الصحاب", new BigDecimal("1500"), 8, 5, now.minusMonths(1).toString(), 5, "محمود");
            bank.life.addDebt(u.getId(), "OWED_TO_ME", "كريم", new BigDecimal("600"),
                    BankClock.now().toLocalDate().plusDays(10).toString(), "سلفة");
        } catch (RuntimeException e) {
            System.err.println("[demo-users] " + u.getUsername() + ": " + e.getMessage());
        }
        Seeder.giveCoachHistory(bank, u.getId());
    }

    private static void expense(Bank bank, long userId, String code, String amount, String note, String merchant) {
        Long cat = bank.db.read(c -> new com.ershak.coach.CoachDao().findBuiltInByCode(c, code).map(x -> x.id()).orElse(null));
        if (cat != null) {
            bank.coach.addExpense(userId, cat, new BigDecimal(amount), note, merchant, com.ershak.coach.ExpenseSource.MANUAL, null);
        }
    }

    /** Creates the customer if missing; returns it only when it was created now. */
    private static User customer(Bank bank, String name, String username, String phone, String email) {
        if (bank.db.read(c -> bank.repos.users().existsByUsername(c, username))) {
            return null;
        }
        try {
            return bank.auth.register(name, email, phone, username, Seeder.teamPassword());
        } catch (RuntimeException taken) {
            // The real e-mail may already belong to an account the person made themselves: use a test address then.
            if (email.endsWith("@example.com")) {
                throw taken;
            }
            System.err.println("[demo-users] " + username + ": " + taken.getMessage() + " (using a test e-mail)");
            return bank.auth.register(name, username.replace('.', '_') + "@example.com", phone, username, Seeder.teamPassword());
        }
    }

    private static void officer(Bank bank, String name, String username, String phone) {
        if (bank.db.read(c -> bank.repos.users().existsByUsername(c, username))) {
            return;
        }
        bank.db.inTransaction(c -> {
            User o = new User(name, username.replace('.', '_') + "@ershak.bank", phone, username, Role.ADMIN);
            AuthService.setPassword(o, Seeder.officerPasswordFor(username));
            o.setMustChangePassword(!username.startsWith("auto.") && !username.startsWith("demo."));
            o.setCreatedAt(BankClock.nowMillis());
            bank.repos.users().insert(c, o);
            bank.audit.append(c, "system", "OFFICER_CREATED", username);
            return null;
        });
    }
}

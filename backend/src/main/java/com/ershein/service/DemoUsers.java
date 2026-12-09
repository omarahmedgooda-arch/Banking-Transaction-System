package com.ershein.service;

import com.ershein.model.Account;
import com.ershein.model.AccountType;
import com.ershein.model.Role;
import com.ershein.model.User;
import com.ershein.util.BankClock;
import com.ershein.web.Json;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/**
 * The team's QA users, the test scenarios, the demo pair and the automation pair.
 * Nothing about them is in the code: names, usernames, e-mails and phones come from a private JSON
 * (ERSHEIN_QA_USERS on the server, or ershein-qa-users.json next to the database on a laptop; never committed).
 * Users that already exist are left alone; with no JSON nothing is created.
 * Passwords come from {@link Seeder#teamPassword()} and {@link Seeder#officerPassword()}.
 */
public final class DemoUsers {

    private DemoUsers() {
    }

    public static void run(Bank bank) {
        Map<String, Object> cfg = config();
        if (cfg == null) {
            System.out.println("[demo-users] no ERSHEIN_QA_USERS / ershein-qa-users.json: no seeded users");
            return;
        }
        seed(bank, cfg);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> config() {
        String raw = com.ershein.util.Env.get("ERSHEIN_QA_USERS");
        try {
            if (raw == null || raw.isBlank()) {
                Path f = Path.of(LocalSecrets.file()).resolveSibling("ershein-qa-users.json");
                if (!Files.exists(f)) {
                    return null;
                }
                raw = Files.readString(f);
            }
            return (Map<String, Object>) Json.parse(raw);
        } catch (Exception e) {
            System.err.println("[demo-users] bad QA users JSON: " + e.getMessage());
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> person(Map<String, Object> cfg, String group, String key) {
        Object g = cfg.get(group);
        if (g instanceof Map<?, ?> m && m.get(key) instanceof Map<?, ?> p) {
            return (Map<String, Object>) p;
        }
        return null;
    }

    private static String str(Map<String, Object> p, String k) {
        Object v = p == null ? null : p.get(k);
        return v == null ? null : v.toString();
    }

    @SuppressWarnings("unchecked")
    static void seed(Bank bank, Map<String, Object> cfg) {
        int i = 0;
        List<Object> everyone = new java.util.ArrayList<>();
        java.util.Set<Object> teamMembers = new java.util.HashSet<>();
        if (cfg.get("team") instanceof List<?> team) {
            everyone.addAll(team);
            teamMembers.addAll(team);
        }
        // The examiners: same full data, ready to use (test e-mail so no device code; officer password not forced to change).
        if (cfg.get("examiners") instanceof List<?> ex) {
            everyone.addAll(ex);
        }
        {
            for (Object o : everyone) {
                Map<String, Object> p = (Map<String, Object>) o;
                i++;
                String username = str(p, "username");
                User u = customer(bank, str(p, "name"), username, str(p, "phone"), str(p, "email"));
                if (u != null) {
                    full(bank, u, new BigDecimal(25000 + i * 2500), new BigDecimal(30000 + i * 1000));
                }
                if (teamMembers.contains(o) || "true".equals(str(p, "claim"))) {
                    // Their own e-mail and phone are typed at first login (also for accounts made before this rule;
                    // an account that was already completed is left alone).
                    bank.db.inTransaction(c -> {
                        bank.repos.users().findByUsername(c, username).ifPresent(x -> {
                            try {
                                bank.claims.require(c, x.getId());
                            } catch (java.sql.SQLException e) {
                                throw new RuntimeException(e);
                            }
                        });
                        return null;
                    });
                }
                if (str(p, "officer") != null) {
                    officer(bank, str(p, "name") + " (Officer)", str(p, "officer"), str(p, "officerPhone"),
                            !"false".equals(str(p, "officerMustChange")));
                }
            }
        }
        Map<String, Object> demo = person(cfg, "people", "demo");
        if (demo != null) {
            User d = customer(bank, str(demo, "name"), str(demo, "username"), str(demo, "phone"), str(demo, "email"));
            if (d != null) {
                full(bank, d, new BigDecimal("18000"), new BigDecimal("52000"));
            }
        }
        for (String key : List.of("demoOfficer", "autoOfficer")) {
            Map<String, Object> o = person(cfg, "people", key);
            if (o != null) {
                officer(bank, str(o, "name"), str(o, "username"), str(o, "phone"), false);
            }
        }
        Map<String, Object> auto = person(cfg, "people", "autoCustomer");
        if (auto != null) {
            User a = customer(bank, str(auto, "name"), str(auto, "username"), str(auto, "phone"), str(auto, "email"));
            if (a != null) {
                bank.accounts.open(a.getId(), AccountType.CURRENT, new BigDecimal("40000"));
                bank.accounts.open(a.getId(), AccountType.SAVINGS, new BigDecimal("20000"));
            }
        }
        scenarios(bank, cfg, demo == null ? null : str(demo, "username"));
    }

    private static User scenario(Bank bank, Map<String, Object> cfg, String key) {
        Map<String, Object> p = person(cfg, "scenarios", key);
        return p == null ? null : customer(bank, str(p, "name"), str(p, "username"), str(p, "phone"), str(p, "email"));
    }

    private static void scenarios(Bank bank, Map<String, Object> cfg, String demoUsername) {
        String admin = "system";
        scenario(bank, cfg, "new"); // no accounts on purpose

        User frozen = scenario(bank, cfg, "frozen");
        if (frozen != null) {
            Account a = bank.accounts.open(frozen.getId(), AccountType.CURRENT, new BigDecimal("9000"));
            bank.admin.setAccountFrozen(admin, a.getId(), true);
        }
        User locked = scenario(bank, cfg, "locked");
        if (locked != null) {
            bank.accounts.open(locked.getId(), AccountType.CURRENT, new BigDecimal("7000"));
            bank.admin.setUserLocked(admin, locked.getId(), true);
        }
        User low = scenario(bank, cfg, "low");
        if (low != null) {
            bank.accounts.open(low.getId(), AccountType.SAVINGS, new BigDecimal("150"));
        }
        User budget = scenario(bank, cfg, "budget");
        if (budget != null) {
            bank.accounts.open(budget.getId(), AccountType.CURRENT, new BigDecimal("6000"));
            bank.accounts.open(budget.getId(), AccountType.SAVINGS, new BigDecimal("8000"));
            String month = YearMonth.from(BankClock.now()).toString();
            bank.coach.setBudget(budget.getId(), month, new BigDecimal("5000"));
            expense(bank, budget.getId(), "groceries", "2600", "طلبات الشهر", "Nile Hyper");
            expense(bank, budget.getId(), "bills", "1100", "كهربا ونت", null);
            expense(bank, budget.getId(), "outings", "600", "خروجات", null);
        }
        User gam = scenario(bank, cfg, "gameya");
        if (gam != null) {
            bank.accounts.open(gam.getId(), AccountType.CURRENT, new BigDecimal("12000"));
            LocalDate tomorrow = BankClock.now().toLocalDate().plusDays(1);
            bank.life.addGameya(gam.getId(), "جمعية الشغل", new BigDecimal("1000"), 10, 4,
                    YearMonth.from(tomorrow).minusMonths(2).toString(), tomorrow.getDayOfMonth(), "أم أحمد");
            bank.life.addDebt(gam.getId(), "I_OWE", "خالد", new BigDecimal("800"), BankClock.now().toLocalDate().toString(), "سلف");
        }
        User review = scenario(bank, cfg, "review");
        if (review != null && demoUsername != null) {
            Account a = bank.accounts.open(review.getId(), AccountType.CURRENT, new BigDecimal("60000"));
            String to = bank.db.read(c -> bank.repos.users().findByUsername(c, demoUsername))
                    .flatMap(d -> bank.accounts.listForUser(d.getId()).stream().findFirst())
                    .map(Account::getAccountNumber).orElse(null);
            if (to != null) {
                try {
                    // At 3 am, most of the balance, to a new person: enough points to be held for an officer.
                    BankClock.useClock(java.time.Clock.fixed(BankClock.now().toLocalDate().atTime(3, 10)
                            .atZone(BankClock.ZONE).toInstant(), BankClock.ZONE));
                    var r = bank.transactions.transfer(review.getId(), a.getId(), to, new BigDecimal("57000"), "Car down payment");
                    System.out.println("[demo-users] review scenario transfer is " + r.transaction().getStatus());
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
        Long cat = bank.db.read(c -> new com.ershein.coach.CoachDao().findBuiltInByCode(c, code).map(x -> x.id()).orElse(null));
        if (cat != null) {
            bank.coach.addExpense(userId, cat, new BigDecimal(amount), note, merchant, com.ershein.coach.ExpenseSource.MANUAL, null);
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
            System.err.println("[demo-users] a team e-mail is already used by another account; that QA user gets a test e-mail");
            return bank.auth.register(name, username.replace('.', '_') + "@example.com", phone, username, Seeder.teamPassword());
        }
    }

    private static void officer(Bank bank, String name, String username, String phone, boolean mustChange) {
        if (bank.db.read(c -> bank.repos.users().existsByUsername(c, username))) {
            return;
        }
        bank.db.inTransaction(c -> {
            User o = new User(name, username.replace('.', '_') + "@ershein.bank", phone, username, Role.ADMIN);
            AuthService.setPassword(o, Seeder.officerPassword());
            o.setMustChangePassword(mustChange);
            o.setCreatedAt(BankClock.nowMillis());
            bank.repos.users().insert(c, o);
            bank.audit.append(c, "system", "OFFICER_CREATED", username);
            return null;
        });
    }
}

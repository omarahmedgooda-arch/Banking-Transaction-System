package com.ershein.service;

import com.ershein.coach.AiService;
import com.ershein.coach.CoachService;
import com.ershein.db.Database;
import com.ershein.fraud.FraudEngine;
import com.ershein.security.SessionManager;

/** Wires every service together once. The API layer and the tests both start from here. */
public final class Bank {

    public final Database db;
    public final Repositories repos;
    public final AuditService audit;
    public final SettingsService settings;
    public final NotificationService notifications;
    public final SessionManager sessions;
    public final FraudEngine fraudEngine;
    public final AuthService auth;
    public final AccountService accounts;
    public final TransactionService transactions;
    public final GoalService goals;
    public final AdminService admin;
    public final CoachService coach;
    public final AiService ai;
    public final PushService push;
    public final PinService pins;
    public final MailService mail;
    public final LoginGuard guard;
    public final CashService cash;
    public final TelegramService telegram;
    public final LifeService life;
    public final CardService cards;
    public final ProfileClaimService claims;
    public final AdminAlertService alerts;
    public final BudgetTopUpService budgetTopUps;
    public final com.ershein.coach.MoneyProfileService profiles;
    public final com.ershein.coach.VerdictService verdicts;
    public final HouseholdService households;

    public Bank(Database db) {
        this.db = db;
        this.repos = Repositories.create();
        this.audit = new AuditService(db, repos);
        this.settings = new SettingsService(db, repos, audit);
        this.notifications = new NotificationService(db, repos);
        this.sessions = new SessionManager(() -> settings.current().sessionTimeoutMinutes());
        this.fraudEngine = new FraudEngine();
        this.auth = new AuthService(db, repos, settings, audit, notifications, sessions);
        this.accounts = new AccountService(db, repos, settings, audit, notifications);
        this.transactions = new TransactionService(db, repos, settings, audit, notifications, fraudEngine);
        this.goals = new GoalService(db, repos, settings, audit, notifications);
        this.coach = new CoachService(db, repos, notifications);
        this.ai = new AiService(coach, goals::list, java.time.Clock.system(java.time.ZoneId.of("Africa/Cairo")));
        this.profiles = new com.ershein.coach.MoneyProfileService(db, coach, notifications);
        this.verdicts = new com.ershein.coach.VerdictService(coach, profiles, goals::list);
        ai.verdicts(verdicts);
        this.households = new HouseholdService(db, coach, notifications);
        this.push = new PushService(db, coach);
        notifications.listen(push::onNotification);
        this.pins = new PinService(db, repos, audit, notifications);
        this.mail = new MailService();
        this.telegram = new TelegramService(db);
        this.guard = new LoginGuard(db, repos, audit, mail, (uid, msg) -> {
            push.sendSoon(uid, "قرشين · Ershein", msg, "/", "login-code");
            telegram.send(uid, msg);
        });
        guard.telegramLinked(uid -> Boolean.TRUE.equals(telegram.status(uid).get("linked")));
        notifications.listenSms((uid, msg) -> {
            push.sendSoon(uid, "رسالة من قرشين · Ershein SMS", msg, "/messages", "otp");
            mail.send(() -> emailOf(uid), "Ershein code · كود قرشين", msg);
            telegram.send(uid, msg);
        });
        notifications.listen((uid, kind, title, msg) -> {
            if ("HOLD".equals(kind) || "LOCK".equals(kind)) {
                telegram.send(uid, "⚠️ " + title + "\n" + msg);
                mail.send(() -> emailOf(uid), "Ershein security · أمان قرشين: " + title, msg
                        + "\n\nOpen Ershein → Notifications to confirm it was you, or say it wasn't.");
            }
        });
        this.cash = new CashService(db, repos, settings, audit, notifications, transactions);
        this.cash.phoneUnverified = telegram::phoneUnverified;
        this.life = new LifeService(db, repos, notifications, goals);
        this.budgetTopUps = new BudgetTopUpService(db, repos, settings, coach, goals, transactions, notifications);
        ai.extraContext(uid -> aiContext(uid));
        this.cards = new CardService(db, repos, settings, audit, notifications, transactions, coach);
        this.claims = new ProfileClaimService(db, repos, mail, audit);
        // After the person claims a ready-made account: the phone is confirmed on Telegram, and the transfer PIN
        // is theirs to choose (any PIN the account was seeded with is removed).
        this.claims.afterClaim(id -> {
            telegram.requirePhoneCheck(id);
            pins.clearForNewOwner(id);
        });
        push.alsoTelegram(telegram::send);
        push.upcoming(uid -> life.upcoming(uid, 7));
        notifications.listenReminders(push::remind);
        this.admin = new AdminService(db, repos, settings, audit, notifications, transactions, sessions, fraudEngine);
        this.alerts = new AdminAlertService(db, repos, admin, cash, telegram);
    }

    private String emailOf(long userId) {
        if (!mail.enabled()) {
            return null;
        }
        try {
            return db.read(c -> repos.users().findById(c, userId).map(com.ershein.model.User::getEmail).orElse(null));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** What the AI coach should also know: the last months, commitments, card spending and budget raises. */
    private String aiContext(long uid) {
        StringBuilder b = new StringBuilder();
        b.append(profiles.describe(uid));
        b.append(households.describe(uid));
        java.math.BigDecimal upcoming = profiles.upcomingThisMonth(uid);
        if (upcoming.signum() > 0) {
            b.append("فواتير ثابتة لسه جاية الشهر ده: ").append(upcoming.toPlainString()).append(" (محجوزة من الفاضل)\n");
        }
        java.time.YearMonth now = coach.current(uid);
        b.append("صرفه آخر 3 شهور: ");
        for (int i = 3; i >= 1; i--) {
            String m = now.minusMonths(i).toString();
            try {
                var o = coach.overview(uid, m);
                b.append(m).append(" = ").append(o.spent().toPlainString()).append(o.budget() != null ? " من ميزانية " + o.budget().toPlainString() : "").append("؛ ");
            } catch (RuntimeException e) {
                b.append(m).append(" = ؟؛ ");
            }
        }
        b.append("\n");
        for (var g : life.gameyas(uid)) {
            b.append("جمعية \"").append(g.get("name")).append("\": قسط ").append(g.get("monthly")).append(" شهريًا، الجاي ").append(g.get("nextPayment"))
                    .append("، يقبض ").append(g.get("pot")).append(" في ").append(g.get("receiveMonth")).append("\n");
        }
        for (var d : life.debts(uid)) {
            if ("OPEN".equals(d.get("status"))) {
                b.append("I_OWE".equals(d.get("direction")) ? "عليه دين لـ " : "ليه فلوس عند ").append(d.get("person")).append(": باقي ")
                        .append(d.get("left")).append(d.get("dueDate") != null ? " ميعاده " + d.get("dueDate") : "").append("\n");
            }
        }
        java.math.BigDecimal card = java.math.BigDecimal.ZERO;
        for (var p : cards.payments(uid)) {
            if ("PAID".equals(p.get("status"))) {
                card = card.add((java.math.BigDecimal) p.get("amount"));
            }
        }
        if (card.signum() > 0) {
            b.append("صرف بكارت قرشين (آخر العمليات): ").append(card.toPlainString()).append("\n");
        }
        for (var t : budgetTopUps.list(uid, null)) {
            b.append("زوّد الميزانية الشهر ده ").append(t.get("amount")).append(" من ").append(t.get("source")).append(" (").append(t.get("label")).append(")\n");
        }
        return b.toString();
    }
}

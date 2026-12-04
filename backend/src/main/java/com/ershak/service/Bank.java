package com.ershak.service;

import com.ershak.coach.AiService;
import com.ershak.coach.CoachService;
import com.ershak.db.Database;
import com.ershak.fraud.FraudEngine;
import com.ershak.security.SessionManager;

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
    public final BudgetTopUpService budgetTopUps;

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
        this.push = new PushService(db, coach);
        notifications.listen(push::onNotification);
        this.pins = new PinService(db, repos, audit, notifications);
        this.mail = new MailService();
        this.telegram = new TelegramService(db);
        this.guard = new LoginGuard(db, repos, audit, mail, (uid, msg) -> {
            push.sendSoon(uid, "قرشك · Ershak", msg, "/", "login-code");
            telegram.send(uid, msg);
        });
        guard.telegramLinked(uid -> Boolean.TRUE.equals(telegram.status(uid).get("linked")));
        notifications.listenSms((uid, msg) -> {
            push.sendSoon(uid, "رسالة من قرشك · Ershak SMS", msg, "/messages", "otp");
            mail.send(() -> emailOf(uid), "Ershak code · كود قرشك", msg);
            telegram.send(uid, msg);
        });
        notifications.listen((uid, kind, title, msg) -> {
            if ("HOLD".equals(kind) || "LOCK".equals(kind)) {
                telegram.send(uid, "⚠️ " + title + "\n" + msg);
                mail.send(() -> emailOf(uid), "Ershak security · أمان قرشك: " + title, msg
                        + "\n\nOpen Ershak → Notifications to confirm it was you, or say it wasn't.");
            }
        });
        this.cash = new CashService(db, repos, settings, audit, notifications, transactions);
        this.life = new LifeService(db, repos, notifications, goals);
        this.budgetTopUps = new BudgetTopUpService(db, repos, settings, coach, goals, transactions, notifications);
        this.cards = new CardService(db, repos, settings, audit, notifications, transactions, coach);
        push.alsoTelegram(telegram::send);
        push.upcoming(uid -> life.upcoming(uid, 7));
        notifications.listenReminders(push::remind);
        this.admin = new AdminService(db, repos, settings, audit, notifications, transactions, sessions, fraudEngine);
    }

    private String emailOf(long userId) {
        if (!mail.enabled()) {
            return null;
        }
        try {
            return db.read(c -> repos.users().findById(c, userId).map(com.ershak.model.User::getEmail).orElse(null));
        } catch (RuntimeException e) {
            return null;
        }
    }
}

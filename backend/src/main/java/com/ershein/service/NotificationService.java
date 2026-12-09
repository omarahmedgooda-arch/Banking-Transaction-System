package com.ershein.service;

import com.ershein.dao.NotificationDao;
import com.ershein.db.Database;
import com.ershein.model.Notification;
import com.ershein.model.Role;
import com.ershein.model.User;
import com.ershein.util.BankClock;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/**
 * "5od balak": in-app notifications, plus a simulated SMS inbox used to deliver OTP codes
 * (the project doesn't send real text messages).
 */
public class NotificationService {

    /** Receives every new notification, e.g. to send it to the customer's phone as a push. */
    public interface Listener {
        void onNotification(long userId, String kind, String title, String message);
    }

    private final Database db;
    private final Repositories repos;
    private volatile Listener listener = (u, k, t, m) -> { };
    private volatile java.util.function.BiConsumer<Long, String> smsListener = (u, m) -> { };

    public void listen(Listener l) {
        Listener prev = this.listener;
        this.listener = (u, k, t, m) -> {
            prev.onNotification(u, k, t, m);
            l.onNotification(u, k, t, m);
        };
    }

    /** Delivers a simulated SMS outside the app too (push to the phone, e-mail). */
    public void listenSms(java.util.function.BiConsumer<Long, String> l) {
        this.smsListener = l;
    }

    /** Topic reminders (gam'eya, debt, daily log, budget, weekly) also go to Telegram if the customer allows it. */
    public interface ReminderListener {
        void onReminder(long userId, String topic, String title, String message);
    }

    private volatile ReminderListener reminderListener = (u, t, ti, m) -> { };

    public void listenReminders(ReminderListener l) {
        this.reminderListener = l;
    }

    /** An in-app notification that is also a reminder on {@code topic}. */
    public void remind(Connection c, long userId, String topic, String title, String message) throws SQLException {
        notify(c, userId, "REMIND", title, message);
        reminderListener.onReminder(userId, topic, title, message);
    }

    /**
     * Same, in both languages: the app shows the one the customer chose. Phone push and Telegram get the Arabic,
     * like the bot's other messages.
     */
    public void remind(Connection c, long userId, String topic, String title, String message, String titleAr,
                       String messageAr) throws SQLException {
        notify(c, userId, "REMIND", title, message, titleAr, messageAr);
        reminderListener.onReminder(userId, topic, titleAr, messageAr);
    }

    public NotificationService(Database db, Repositories repos) {
        this.db = db;
        this.repos = repos;
        // Databases made before the Arabic columns existed get them here.
        db.inTransaction(c -> {
            for (String col : new String[] {"title_ar", "message_ar"}) {
                try (var st = c.createStatement()) {
                    st.execute("ALTER TABLE notifications ADD COLUMN " + col + " TEXT");
                } catch (SQLException exists) {
                    // already there
                }
            }
            return null;
        });
    }

    /** An in-app notification in both languages; phone push gets the Arabic. */
    public void notify(Connection c, long userId, String kind, String title, String message, String titleAr,
                       String messageAr) throws SQLException {
        repos.notifications().insert(c, userId, kind, title, message, titleAr, messageAr, BankClock.nowMillis());
        listener.onNotification(userId, kind, titleAr, messageAr);
    }

    public void notify(Connection c, long userId, String kind, String title, String message) throws SQLException {
        repos.notifications().insert(c, userId, kind, title, message, BankClock.nowMillis());
        listener.onNotification(userId, kind, title, message);
    }

    public void notifyAdmins(Connection c, String kind, String title, String message) throws SQLException {
        for (User admin : repos.users().findByRole(c, Role.ADMIN)) {
            notify(c, admin.getId(), kind, title, message);
        }
    }

    public void sms(Connection c, long userId, String message) throws SQLException {
        repos.notifications().insertSms(c, userId, message, BankClock.nowMillis());
        smsListener.accept(userId, message);
    }

    public List<Notification> list(long userId) {
        return db.read(c -> repos.notifications().findByUser(c, userId, 50));
    }

    public int unread(long userId) {
        return db.read(c -> repos.notifications().countUnread(c, userId));
    }

    public void markAllRead(long userId) {
        db.inTransaction(c -> {
            repos.notifications().markAllRead(c, userId);
            return null;
        });
    }

    public List<NotificationDao.Sms> smsInbox(long userId) {
        return db.read(c -> repos.notifications().findSms(c, userId, 10));
    }
}

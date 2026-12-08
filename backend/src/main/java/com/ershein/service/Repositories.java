package com.ershein.service;

import com.ershein.dao.AccountDao;
import com.ershein.dao.AuditDao;
import com.ershein.dao.FraudDao;
import com.ershein.dao.GoalDao;
import com.ershein.dao.NotificationDao;
import com.ershein.dao.OtpDao;
import com.ershein.dao.SettingsDao;
import com.ershein.dao.TransactionDao;
import com.ershein.dao.UserDao;

/** All DAOs in one place so services can be wired with a single object. */
public record Repositories(
        UserDao users,
        AccountDao accounts,
        TransactionDao transactions,
        FraudDao fraud,
        OtpDao otp,
        GoalDao goals,
        NotificationDao notifications,
        AuditDao audit,
        SettingsDao settings) {

    public static Repositories create() {
        return new Repositories(new UserDao(), new AccountDao(), new TransactionDao(), new FraudDao(),
                new OtpDao(), new GoalDao(), new NotificationDao(), new AuditDao(), new SettingsDao());
    }
}

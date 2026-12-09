package com.ershein.service;

import com.ershein.db.Database;

import java.util.LinkedHashMap;
import java.util.Map;

/** Loads and updates the bank settings. Keeps a cached copy that is refreshed after every change. */
public class SettingsService {

    private final Database db;
    private final Repositories repos;
    private final AuditService audit;
    private volatile BankSettings cached;

    public SettingsService(Database db, Repositories repos, AuditService audit) {
        this.db = db;
        this.repos = repos;
        this.audit = audit;
    }

    public BankSettings current() {
        BankSettings s = cached;
        if (s == null) {
            s = db.read(c -> new BankSettings(repos.settings().findAll(c)));
            cached = s;
        }
        return s;
    }

    /** Admin edit. Every value is validated and every change is written to the audit log. */
    public BankSettings update(String actor, Map<String, String> changes) {
        Map<String, String> clean = new LinkedHashMap<>();
        changes.forEach((k, v) -> clean.put(k, BankSettings.validate(k, String.valueOf(v))));
        db.inTransaction(c -> {
            BankSettings before = new BankSettings(repos.settings().findAll(c));
            for (Map.Entry<String, String> e : clean.entrySet()) {
                String old = before.asMap().get(e.getKey());
                if (!e.getValue().equals(old)) {
                    repos.settings().put(c, e.getKey(), e.getValue());
                    audit.append(c, actor, "SETTINGS_CHANGED", e.getKey() + ": " + old + " → " + e.getValue());
                }
            }
            return null;
        });
        cached = null;
        return current();
    }

    /** Old defaults that the 2026-12 release raised (key -> old value). */
    private static final Map<String, String> OLD_LIMITS = Map.of(
            "max_deposit", "50000", "daily_withdraw_limit", "10000",
            "daily_transfer_limit", "20000", "savings_monthly_outgoing", "4");

    /**
     * One-time upgrade: a database that still stores the old limit values gets the new defaults.
     * Values an officer changed to something else are left alone.
     */
    public void upgradeLimits() {
        db.inTransaction(c -> {
            if (repos.settings().find(c, "state.limits_v2").isPresent()) return null;
            Map<String, String> stored = repos.settings().findAll(c);
            for (Map.Entry<String, String> e : OLD_LIMITS.entrySet()) {
                String v = stored.get(e.getKey());
                if (v != null && v.equals(e.getValue())) {
                    String nv = BankSettings.DEFAULTS.get(e.getKey());
                    repos.settings().put(c, e.getKey(), nv);
                    audit.append(c, "system", "SETTINGS_CHANGED", e.getKey() + ": " + v + " → " + nv + " (new defaults)");
                }
            }
            repos.settings().put(c, "state.limits_v2", "done");
            return null;
        });
        cached = null;
    }

    /** For system state that is not an admin-editable number. */
    public String getState(String key) {
        return db.read(c -> repos.settings().find(c, "state." + key).orElse(""));
    }
}

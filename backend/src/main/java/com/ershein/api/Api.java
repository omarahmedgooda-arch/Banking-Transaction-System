package com.ershein.api;

import com.ershein.api.Dto.AccountDto;
import com.ershein.api.Dto.GoalDto;
import com.ershein.api.Dto.RiskDto;
import com.ershein.api.Dto.TransactionDto;
import com.ershein.api.Dto.TransactionResultDto;
import com.ershein.api.Dto.UserDto;
import com.ershein.exception.AccountLockedException;
import com.ershein.exception.ForbiddenException;
import com.ershein.exception.ValidationException;
import com.ershein.model.AccountType;
import com.ershein.security.RateLimiter;
import com.ershein.security.Session;
import com.ershein.service.AuthService;
import com.ershein.service.Bank;
import com.ershein.service.TransactionService;
import com.ershein.util.BankClock;
import com.ershein.web.Ctx;
import com.ershein.web.WebServer;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The REST API. Every route reads the request, calls one method of the pure Java core,
 * and turns the result into JSON. No business rules live here.
 */
public final class Api {

    private static final String SESSION = "session";
    private static final Set<String> PUBLIC = Set.of("/api/health", "/api/config", "/api/auth/login", "/api/auth/register",
            "/api/atm/withdraw", "/api/auth/step/verify", "/api/auth/step/resend", "/api/auth/step/passkey-options", "/api/auth/step/passkey",
            "/api/auth/passkey/start");

    private final Bank bank;
    // ERSHEIN_TEST_MODE=true (local automation runs only) raises the limits so a test suite can log in many times.
    private static final boolean TEST_MODE = "true".equalsIgnoreCase(com.ershein.util.Env.get("ERSHEIN_TEST_MODE"));
    private final RateLimiter loginLimiter = new RateLimiter(TEST_MODE ? 1000 : 10, 60_000);
    private final RateLimiter atmLimiter = new RateLimiter(TEST_MODE ? 1000 : 10, 60_000);
    private final RateLimiter houseLimiter = new RateLimiter(TEST_MODE ? 1000 : 10, 60_000);
    private final RateLimiter registerLimiter = new RateLimiter(TEST_MODE ? 1000 : 5, 60_000);

    public Api(Bank bank) {
        this.bank = bank;
    }

    public void register(WebServer app) {
        app.errorExtras((e, body) -> {
            if (e instanceof AccountLockedException locked) {
                body.put("lockedUntil", locked.getLockedUntil());
                // An officer's lock has no end time; wrong-password locks end after a few minutes.
                body.put("byBank", locked.getLockedUntil() - BankClock.nowMillis() > 365L * 86_400_000L);
            }
        });
        app.before("/api/", this::authenticate);

        app.get("/api/health", ctx -> ctx.json(Map.of("status", "ok")));
        // Public: tells the login page whether it may show the demo accounts (only with the published passwords).
        app.get("/api/config", ctx -> ctx.json(Map.of("demoLogin", com.ershein.service.Seeder.publicDemo(),
                "mail", bank.mail.enabled(), "captchaSiteKey", com.ershein.security.HumanCheck.siteKey())));

        // ----- auth
        app.post("/api/auth/register", ctx -> {
            registerLimiter.check(ctx.ip(), BankClock.nowMillis());
            com.ershein.security.HumanCheck.check(ctx.str("website"), ctx.str("captcha"), ctx.ip());
            var user = bank.auth.register(ctx.str("fullName"), ctx.str("email"), ctx.str("phone"),
                    ctx.str("username"), ctx.str("password"));
            if (!com.ershein.service.LoginGuard.exempt(user)) {
                bank.telegram.requirePhoneCheck(user.getId()); // only when the bot is set up on this server
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("user", UserDto.of(user));
            if (bank.guard.active() && !com.ershein.service.LoginGuard.exempt(user)) {
                bank.guard.requireEmailCheck(user.getId());
                body.put("step", bank.guard.start(user, "VERIFY_EMAIL"));
            }
            ctx.status(201).json(body);
        });
        app.post("/api/auth/login", ctx -> {
            loginLimiter.check(ctx.ip(), BankClock.nowMillis());
            var user = bank.auth.authenticate(ctx.str("username"), ctx.str("password"));
            if (!com.ershein.service.LoginGuard.exempt(user)) {
                if (bank.guard.active() && !bank.guard.emailVerified(user.getId())) {
                    ctx.json(Map.of("step", bank.guard.start(user, "VERIFY_EMAIL")));
                    return;
                }
                if (bank.guard.needsDeviceCheck(user) && !bank.guard.trusted(user.getId(), ctx.str("deviceToken"))) {
                    ctx.json(Map.of("step", bank.guard.start(user, "LOGIN")));
                    return;
                }
            }
            ctx.json(Map.of("token", bank.sessions.create(user).token(), "user", UserDto.of(user)));
        });
        // Second step (new device or e-mail confirmation): code, authenticator or passkey.
        app.post("/api/auth/step/verify", ctx -> {
            loginLimiter.check(ctx.ip(), BankClock.nowMillis());
            var user = bank.guard.verifyCode(ctx.str("challengeId"), ctx.str("method"), ctx.str("code"));
            ctx.json(loggedIn(user, ctx));
        });
        app.post("/api/auth/step/resend", ctx -> ctx.json(bank.guard.resend(ctx.str("challengeId"))));
        // Login with Face ID / fingerprint only, on a device that already has a passkey (no password).
        app.post("/api/auth/passkey/start", ctx -> {
            loginLimiter.check(ctx.ip(), BankClock.nowMillis());
            ctx.json(bank.guard.passkeyLoginStart(ctx.str("username"), rpId(ctx)));
        });
        app.post("/api/auth/step/passkey-options", ctx -> ctx.json(bank.guard.passkeyOptions(ctx.str("challengeId"), rpId(ctx))));
        app.post("/api/auth/step/passkey", ctx -> {
            loginLimiter.check(ctx.ip(), BankClock.nowMillis());
            var user = bank.guard.verifyPasskey(ctx.str("challengeId"), ctx.str("id"), ctx.str("clientDataJSON"),
                    ctx.str("authenticatorData"), ctx.str("signature"), origin(ctx), rpId(ctx));
            ctx.json(loggedIn(user, ctx));
        });
        // Security settings: remembered devices, authenticator app, passkeys.
        app.get("/api/me/security", ctx -> ctx.json(bank.guard.overview(session(ctx).userId())));
        app.delete("/api/me/devices/{id}", ctx -> {
            bank.guard.removeDevice(session(ctx).userId(), ctx.pathId());
            ctx.status(204);
        });
        if (TEST_MODE) {
            // Local automation only: run the scheduled reminders as if it were the given Cairo time.
            app.post("/api/test/reminders", ctx -> {
                session(ctx);
                bank.push.runAt(java.time.LocalDateTime.parse(ctx.str("at")));
                ctx.json(Map.of("ok", true));
            });
        }
        app.get("/api/me/telegram", ctx -> ctx.json(bank.telegram.status(session(ctx).userId())));
        app.post("/api/me/telegram/link", ctx -> ctx.json(bank.telegram.link(session(ctx).userId())));
        app.delete("/api/me/telegram", ctx -> {
            bank.telegram.unlink(session(ctx).userId());
            ctx.status(204);
        });
        app.post("/api/me/totp/setup", ctx -> ctx.json(bank.guard.totpSetup(session(ctx).userId())));
        app.post("/api/me/totp/enable", ctx -> {
            bank.guard.totpEnable(session(ctx).userId(), ctx.str("code"));
            ctx.json(Map.of("message", "Authenticator app linked."));
        });
        app.post("/api/me/totp/disable", ctx -> {
            bank.guard.totpDisable(session(ctx).userId(), ctx.str("password"));
            ctx.json(Map.of("message", "Authenticator app removed."));
        });
        app.post("/api/me/passkeys/options", ctx -> ctx.json(bank.guard.passkeyCreateOptions(session(ctx).userId(), rpId(ctx))));
        app.post("/api/me/passkeys", ctx -> {
            bank.guard.passkeyRegister(session(ctx).userId(), ctx.str("clientDataJSON"), ctx.str("attestationObject"),
                    ctx.str("label"), origin(ctx), rpId(ctx));
            ctx.status(201).json(Map.of("message", "Passkey added."));
        });
        app.post("/api/me/passkeys/confirm-options", ctx -> ctx.json(bank.guard.confirmOptions(session(ctx).userId(), rpId(ctx))));
        app.delete("/api/me/passkeys/{id}", ctx -> {
            bank.guard.removePasskey(session(ctx).userId(), ctx.pathId());
            ctx.status(204);
        });
        app.post("/api/auth/logout", ctx -> {
            bank.auth.logout(bearer(ctx));
            ctx.status(204);
        });
        app.get("/api/me", ctx -> {
            Session s = session(ctx);
            ctx.json(Map.of("user", UserDto.of(bank.auth.me(s.userId())),
                    "unreadNotifications", bank.notifications.unread(s.userId())));
        });
        app.post("/api/me/password", ctx -> {
            Session s = session(ctx);
            bank.auth.changePassword(s.userId(), ctx.str("currentPassword"), ctx.str("newPassword"));
            // Anyone still logged in with the old password is logged out; this device stays in (LOG-5).
            bank.sessions.invalidateOthers(s.userId(), s.token());
            ctx.json(Map.of("message", "Password changed."));
        });

        // ----- transfer PIN
        Dto.claimCheck = bank.claims::needed;
        Dto.phoneCheck = bank.telegram::phoneCheckPending;
        Dto.phoneUnverified = bank.telegram::phoneUnverified;
        Dto.pinMissing = uid -> !bank.pins.hasPin(uid);
        // "I don't have Telegram now": go on with the number unconfirmed (it can be confirmed later from Security).
        app.post("/api/me/phone-check/skip", ctx -> {
            long uid = session(ctx).userId();
            bank.telegram.skipPhoneCheck(uid);
            ctx.json(Map.of("phoneCheck", bank.telegram.phoneCheckPending(uid)));
        });
        // A ready-made account: its person types their own e-mail and phone at first login.
        app.post("/api/me/claim", ctx -> ctx.json(bank.claims.start(session(ctx).userId(), ctx.str("email"), ctx.str("phone"))));
        app.post("/api/me/claim/verify", ctx -> {
            long uid = session(ctx).userId();
            Map<String, Object> out = new java.util.LinkedHashMap<>(bank.claims.verify(uid, ctx.str("code")));
            out.put("deviceToken", bank.guard.trust(uid, deviceLabel(ctx.header("User-Agent"))));
            ctx.json(out);
        });
        app.post("/api/me/claim/direct", ctx -> {
            // Used when e-mail is off: start() already saved the details; remember this device too.
            long uid = session(ctx).userId();
            ctx.json(Map.of("deviceToken", bank.guard.trust(uid, deviceLabel(ctx.header("User-Agent")))));
        });
        app.get("/api/me/pin", ctx -> ctx.json(bank.pins.status(session(ctx).userId())));
        // Showing the balance: the PIN or Face ID / fingerprint, like a wallet app.
        app.post("/api/me/verify", ctx -> {
            confirmIdentity(ctx, session(ctx).userId());
            ctx.json(Map.of("ok", true));
        });
        app.post("/api/me/pin", ctx -> {
            bank.pins.set(session(ctx).userId(), ctx.str("password"), ctx.str("pin"));
            ctx.json(Map.of("message", "PIN saved."));
        });

        // ----- accounts
        app.get("/api/accounts", ctx -> ctx.json(
                bank.accounts.listForUser(session(ctx).userId()).stream().map(AccountDto::of).toList()));
        app.post("/api/accounts", ctx -> {
            if (bank.telegram.phoneCheckPending(session(ctx).userId())) {
                throw new ValidationException("PHONE_NOT_VERIFIED",
                        "Confirm your mobile number on Telegram before opening an account.");
            }
            AccountType type = parseType(ctx.str("type"));
            ctx.status(201).json(AccountDto.of(
                    bank.accounts.open(session(ctx).userId(), type, ctx.decimal("initialDeposit"))));
        });
        app.post("/api/accounts/{id}/close", ctx -> {
            bank.accounts.close(session(ctx).userId(), ctx.pathId());
            ctx.json(Map.of("message", "Account closed."));
        });
        app.get("/api/accounts/{id}/transactions", ctx -> {
            var filter = new TransactionService.HistoryFilter(ctx.queryParam("type"), ctx.queryParam("status"),
                    ctx.queryParam("from"), ctx.queryParam("to"), ctx.queryDecimal("min"), ctx.queryDecimal("max"),
                    ctx.queryInt("page", 1), Math.min(ctx.queryInt("size", 20), 100));
            ctx.json(bank.transactions.history(session(ctx).userId(), ctx.pathId(), filter));
        });
        app.get("/api/accounts/{id}/statement.csv", ctx -> {
            String csv = bank.transactions.statementCsv(session(ctx).userId(), ctx.pathId(),
                    ctx.queryParam("from"), ctx.queryParam("to"));
            ctx.contentType("text/csv; charset=utf-8");
            ctx.header("Content-Disposition", "attachment; filename=\"ershein-statement.csv\"");
            ctx.result("﻿" + csv);
        });

        app.get("/api/accounts/{id}/statement.pdf", ctx -> {
            byte[] pdf = bank.transactions.statementPdf(session(ctx).userId(), ctx.pathId(),
                    ctx.queryParam("from"), ctx.queryParam("to"));
            ctx.contentType("application/pdf");
            ctx.header("Content-Disposition", "attachment; filename=\"ershein-statement.pdf\"");
            ctx.resultBytes(pdf);
        });

        // ----- money
        app.post("/api/transactions/deposit", ctx -> {
            long uid = session(ctx).userId();
            var r = bank.transactions.deposit(uid, ctx.lng("accountId"), ctx.decimal("amount"));
            bank.life.onMoneyIn(uid, ctx.lng("accountId"), r.transaction().getAmount());
            ctx.json(result(r));
        });
        app.post("/api/transactions/withdraw", ctx -> ctx.json(result(
                bank.transactions.withdraw(session(ctx).userId(), ctx.lng("accountId"), ctx.decimal("amount")))));
        app.post("/api/transactions/recipient", ctx -> {
            var r = bank.transactions.findRecipient(session(ctx).userId(), ctx.str("username"));
            ctx.json(Map.of("name", r.name(), "maskedNumber", r.maskedNumber()));
        });
        app.post("/api/transactions/transfer", ctx -> {
            long userId = session(ctx).userId();
            String to = ctx.str("toAccountNumber");
            String username = ctx.str("toUsername");
            if ((to == null || to.isBlank()) && username != null && !username.isBlank()) {
                to = bank.transactions.findRecipient(userId, username).accountNumber();
            }
            com.ershein.security.ScamShield.check(ctx.str("note"), ctx.bool("scamAck"));
            confirmIdentity(ctx, userId);
            ctx.json(result(bank.transactions.transfer(userId, ctx.lng("fromAccountId"), to, ctx.decimal("amount"), ctx.str("note"))));
        });
        app.get("/api/transactions/pending", ctx -> ctx.json(
                bank.transactions.recentForUser(session(ctx).userId(), 50).stream()
                        .filter(v -> "PENDING_REVIEW".equals(v.status()) || "PENDING_OTP".equals(v.status())).toList()));
        app.post("/api/transactions/{id}/confirm", ctx -> ctx.json(TransactionDto.of(
                bank.transactions.confirmMine(session(ctx).userId(), ctx.pathId()))));
        app.post("/api/transactions/{id}/otp", ctx -> {
            var r = bank.transactions.confirmOtp(session(ctx).userId(), ctx.pathId(), ctx.str("code"));
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("success", r.success());
            body.put("transaction", TransactionDto.of(r.transaction()));
            body.put("attemptsLeft", r.attemptsLeft());
            body.put("message", r.message());
            ctx.json(body);
        });
        app.post("/api/transactions/{id}/cancel", ctx -> ctx.json(TransactionDto.of(
                bank.transactions.cancelPending(session(ctx).userId(), ctx.pathId(), ctx.bool("freezeAccount")))));
        app.get("/api/transactions/recent", ctx -> ctx.json(
                bank.transactions.recentForUser(session(ctx).userId(), Math.min(ctx.queryInt("limit", 8), 50))));
        app.get("/api/transactions/{id}", ctx -> {
            var d = bank.transactions.detail(session(ctx).userId(), ctx.pathId());
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("transaction", d.view());
            body.put("fromAccount", d.fromAccount());
            body.put("toAccount", d.toAccount());
            body.put("risk", d.fraud().map(f -> Map.of("score", f.score(), "decision", f.decision(),
                    "reasons", f.triggeredRules())).orElse(null));
            ctx.json(body);
        });

        // ----- real-world money in and out: cash at a branch/outlet, card top-up, cardless ATM
        app.get("/api/cash", ctx -> ctx.json(bank.cash.mine(session(ctx).userId())));
        app.post("/api/cash/deposit", ctx -> ctx.status(201).json(bank.cash.cashDeposit(session(ctx).userId(),
                ctx.lng("accountId"), ctx.decimal("amount"))));
        app.post("/api/cash/card", ctx -> ctx.status(201).json(bank.cash.cardTopUp(session(ctx).userId(),
                ctx.lng("accountId"), ctx.decimal("amount"), ctx.str("cardNumber"), ctx.str("expiry"), ctx.str("cvv"))));
        app.post("/api/cash/card/{id}/confirm", ctx -> {
            var r = bank.cash.confirmCard(session(ctx).userId(), ctx.pathId(), ctx.str("code"));
            bank.life.onMoneyIn(r.userId(), r.accountId(), r.amount());
            ctx.json(r);
        });
        app.post("/api/cash/atm", ctx -> {
            confirmIdentity(ctx, session(ctx).userId());
            ctx.status(201).json(bank.cash.atmCode(session(ctx).userId(), ctx.lng("accountId"), ctx.decimal("amount")));
        });
        // ----- Ershein card (virtual debit card) and the demo online shop that charges it
        app.get("/api/card", ctx -> ctx.json(bank.cards.mine(session(ctx).userId())));
        app.post("/api/card/reveal", ctx -> {
            long uid = session(ctx).userId();
            confirmIdentity(ctx, uid);
            ctx.json(bank.cards.reveal(uid));
        });
        app.post("/api/card/freeze", ctx -> ctx.json(bank.cards.setFrozen(session(ctx).userId(), ctx.bool("frozen"))));
        app.put("/api/card/limits", ctx -> {
            Object lim = ctx.json().get("monthlyLimit");
            ctx.json(bank.cards.setLimits(session(ctx).userId(),
                    lim == null || lim.toString().isBlank() ? null : new java.math.BigDecimal(lim.toString()),
                    !Boolean.FALSE.equals(ctx.json().get("online"))));
        });
        app.post("/api/card/replace", ctx -> {
            long uid = session(ctx).userId();
            confirmIdentity(ctx, uid);
            ctx.json(bank.cards.replace(uid));
        });
        app.get("/api/card/payments", ctx -> ctx.json(bank.cards.payments(session(ctx).userId())));
        app.post("/api/shop/pay", ctx -> {
            session(ctx);
            atmLimiter.check(ctx.ip(), BankClock.nowMillis());
            ctx.status(201).json(bank.cards.pay(ctx.str("merchant"), ctx.str("number"), ctx.str("expiry"), ctx.str("cvv"),
                    ctx.decimal("amount")));
        });
        app.post("/api/shop/pay/{id}/confirm", ctx -> {
            session(ctx);
            atmLimiter.check(ctx.ip(), BankClock.nowMillis());
            ctx.json(bank.cards.confirm(ctx.pathId(), ctx.str("code")));
        });
        app.post("/api/cash/{id}/cancel", ctx -> ctx.json(bank.cash.cancel(session(ctx).userId(), ctx.pathId())));
        app.post("/api/atm/withdraw", ctx -> {
            atmLimiter.check(ctx.ip(), BankClock.nowMillis());
            ctx.json(bank.cash.atmDispense(ctx.str("phone"), ctx.str("code")));
        });

        // ----- everyday commitments: gam'eya, debts, bill split, payday auto-save (no interest anywhere)
        app.get("/api/life/gameyas", ctx -> ctx.json(bank.life.gameyas(session(ctx).userId())));
        app.post("/api/life/gameyas", ctx -> ctx.status(201).json(bank.life.addGameya(session(ctx).userId(), ctx.str("name"),
                ctx.decimal("monthly"), (int) ctx.lng("members"), (int) ctx.lng("myTurn"), ctx.str("startMonth"),
                (int) ctx.lng("payDay"), ctx.str("organizer"))));
        app.delete("/api/life/gameyas/{id}", ctx -> {
            bank.life.deleteGameya(session(ctx).userId(), ctx.pathId());
            ctx.status(204);
        });
        app.get("/api/life/debts", ctx -> ctx.json(bank.life.debts(session(ctx).userId())));
        app.post("/api/life/debts", ctx -> ctx.status(201).json(bank.life.addDebt(session(ctx).userId(), ctx.str("direction"),
                ctx.str("person"), ctx.decimal("amount"), ctx.str("dueDate"), ctx.str("note"))));
        app.post("/api/life/debts/{id}/pay", ctx -> ctx.json(bank.life.payDebt(session(ctx).userId(), ctx.pathId(), ctx.decimal("amount"))));
        app.delete("/api/life/debts/{id}", ctx -> {
            bank.life.deleteDebt(session(ctx).userId(), ctx.pathId());
            ctx.status(204);
        });
        app.get("/api/life/splits", ctx -> ctx.json(bank.life.splits(session(ctx).userId())));
        app.post("/api/life/splits", ctx -> {
            Object people = ctx.json().get("people");
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> list = people instanceof List<?> l
                    ? l.stream().filter(Map.class::isInstance).map(m -> (Map<String, Object>) m).toList() : List.of();
            ctx.status(201).json(bank.life.addSplit(session(ctx).userId(), ctx.str("title"), ctx.decimal("total"), list, ctx.bool("includeMe")));
        });
        app.post("/api/life/shares/{id}/paid", ctx -> {
            bank.life.markSharePaid(session(ctx).userId(), ctx.pathId(), ctx.bool("paid"));
            ctx.status(204);
        });
        app.get("/api/life/autosave", ctx -> ctx.json(bank.life.autoSave(session(ctx).userId())));
        app.put("/api/life/autosave", ctx -> ctx.json(bank.life.setAutoSave(session(ctx).userId(), ctx.bool("enabled"),
                ctx.lng("goalId"), ctx.decimal("minAmount"), (int) ctx.lng("percent"))));

        // ----- coach: categories, expenses, budget, insights
        app.get("/api/coach/categories", ctx -> ctx.json(bank.coach.categories(session(ctx).userId())));
        app.post("/api/coach/categories", ctx -> ctx.status(201).json(bank.coach.addCategory(session(ctx).userId(),
                ctx.str("name"), ctx.str("icon"), ctx.str("color"), ctx.bool("essential"))));
        app.delete("/api/coach/categories/{id}", ctx -> {
            bank.coach.deleteCategory(session(ctx).userId(), ctx.pathId());
            ctx.status(204);
        });
        app.get("/api/coach/expenses", ctx -> ctx.json(bank.coach.expenses(session(ctx).userId(),
                ctx.queryParam("month"))));
        app.post("/api/coach/expenses", ctx -> ctx.status(201).json(bank.coach.addExpense(session(ctx).userId(),
                ctx.lng("categoryId"), ctx.decimal("amount"), ctx.str("note"), ctx.str("merchant"),
                expenseSource(ctx.str("source")), ctx.str("date"), Boolean.TRUE.equals(ctx.json().get("shared")))));
        app.put("/api/coach/expenses/{id}/shared", ctx -> {
            bank.coach.setShared(session(ctx).userId(), ctx.pathId(), ctx.bool("shared"));
            ctx.status(204);
        });
        // ----- money profile (first-run questions), payday, fixed bills, "can I spend this?", free today
        app.get("/api/coach/profile", ctx -> ctx.json(bank.profiles.profile(session(ctx).userId())));
        app.put("/api/coach/profile", ctx -> {
            Map<String, Object> j = ctx.json();
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> bills = j.get("bills") instanceof List<?> l
                    ? l.stream().filter(Map.class::isInstance).map(m -> (Map<String, Object>) m).toList() : List.of();
            ctx.json(bank.profiles.save(session(ctx).userId(), ctx.decimal("income"), intOf(j.get("payday")), ctx.str("living"),
                    intOf(j.get("dependents")), ctx.str("goal"), bills));
        });
        app.put("/api/coach/payday", ctx -> ctx.json(bank.profiles.setPayday(session(ctx).userId(), intOf(ctx.json().get("payday")) == null ? 0 : intOf(ctx.json().get("payday")))));
        app.get("/api/coach/bills", ctx -> ctx.json(bank.profiles.bills(session(ctx).userId())));
        app.post("/api/coach/bills", ctx -> ctx.status(201).json(bank.profiles.addBill(session(ctx).userId(), ctx.str("name"),
                ctx.decimal("amount"), ctx.str("categoryCode"), intOf(ctx.json().get("day")) == null ? 0 : intOf(ctx.json().get("day")),
                ctx.bool("shared"))));
        app.delete("/api/coach/bills/{id}", ctx -> {
            bank.profiles.deleteBill(session(ctx).userId(), ctx.pathId());
            ctx.status(204);
        });
        app.post("/api/coach/verdict", ctx -> {
            Object ess = ctx.json().get("essential");
            ctx.json(bank.verdicts.check(session(ctx).userId(), ctx.decimal("amount"), ctx.str("categoryCode"),
                    ess instanceof Boolean b ? b : null, ctx.str("what")));
        });
        app.get("/api/coach/today", ctx -> ctx.json(bank.verdicts.today(session(ctx).userId())));
        app.post("/api/coach/parse", ctx -> ctx.json(bank.ai.parseExpenses(session(ctx).userId(), ctx.str("text"),
                ctx.str("audio"), ctx.str("mimeType"))));
        // ----- household (family) sharing and shopping list
        app.get("/api/house", ctx -> ctx.json(bank.households.view(session(ctx).userId(), ctx.queryParam("month"))));
        app.post("/api/house", ctx -> ctx.status(201).json(bank.households.create(session(ctx).userId(), ctx.str("name"))));
        app.post("/api/house/join", ctx -> {
            houseLimiter.check(ctx.ip(), BankClock.nowMillis());
            ctx.json(bank.households.join(session(ctx).userId(), ctx.str("code")));
        });
        app.post("/api/house/leave", ctx -> {
            bank.households.leave(session(ctx).userId());
            ctx.status(204);
        });
        app.delete("/api/house/members/{id}", ctx -> ctx.json(bank.households.remove(session(ctx).userId(), ctx.pathId())));
        app.put("/api/house/name", ctx -> ctx.json(bank.households.rename(session(ctx).userId(), ctx.str("name"))));
        app.put("/api/house/budget", ctx -> ctx.json(bank.households.setBudget(session(ctx).userId(), ctx.decimal("amount"))));
        app.get("/api/house/shopping", ctx -> ctx.json(bank.households.shopping(session(ctx).userId())));
        app.post("/api/house/shopping", ctx -> ctx.json(bank.households.addItem(session(ctx).userId(), ctx.str("text"))));
        app.post("/api/house/shopping/{id}/toggle", ctx -> ctx.json(bank.households.toggleItem(session(ctx).userId(), ctx.pathId())));
        app.delete("/api/house/shopping/{id}", ctx -> ctx.json(bank.households.deleteItem(session(ctx).userId(), ctx.pathId())));
        app.put("/api/coach/expenses/{id}", ctx -> ctx.json(bank.coach.updateExpense(session(ctx).userId(),
                ctx.pathId(), ctx.lng("categoryId"), ctx.decimal("amount"), ctx.str("note"), ctx.str("merchant"),
                ctx.str("date"))));
        app.delete("/api/coach/expenses/{id}", ctx -> {
            bank.coach.deleteExpense(session(ctx).userId(), ctx.pathId());
            ctx.status(204);
        });
        app.post("/api/coach/budget/raise", ctx -> {
            Object g = ctx.json().get("goalId");
            ctx.json(bank.budgetTopUps.raise(session(ctx).userId(), ctx.decimal("amount"), ctx.str("source"),
                    g == null ? null : Long.valueOf(g.toString().replaceAll("\\.0$", "")), ctx.str("note")));
        });
        app.get("/api/coach/budget/raises", ctx -> ctx.json(bank.budgetTopUps.list(session(ctx).userId(), ctx.queryParam("month"))));
        app.put("/api/coach/budget", ctx -> ctx.json(Map.of("month", String.valueOf(ctx.str("month")),
                "amount", bank.coach.setBudget(session(ctx).userId(), ctx.str("month"), ctx.decimal("amount")))));
        app.get("/api/coach/overview", ctx -> ctx.json(bank.coach.overview(session(ctx).userId(),
                ctx.queryParam("month"))));
        app.get("/api/coach/insights", ctx -> ctx.json(bank.coach.insights(session(ctx).userId(),
                ctx.queryParam("month"))));
        app.get("/api/coach/goals/{id}/plan", ctx -> ctx.json(bank.coach.goalPlan(session(ctx).userId(),
                ctx.pathId())));
        app.get("/api/coach/plan", ctx -> ctx.json(bank.coach.monthPlan(session(ctx).userId(),
                ctx.queryDecimal("income"))));
        app.post("/api/coach/sms", ctx -> ctx.json(bank.coach.fromSms(session(ctx).userId(), ctx.str("text"))));
        // ----- push notifications
        app.get("/api/push/key", ctx -> ctx.json(Map.of("publicKey", bank.push.publicKey())));
        app.post("/api/push/subscribe", ctx -> {
            long uid = session(ctx).userId();
            bank.push.subscribe(uid, ctx.str("endpoint"), ctx.str("p256dh"), ctx.str("auth"));
            ctx.json(Map.of("devices", bank.push.deviceCount(uid)));
        });
        app.post("/api/push/unsubscribe", ctx -> {
            bank.push.unsubscribe(session(ctx).userId(), ctx.str("endpoint"));
            ctx.status(204);
        });
        app.get("/api/push/prefs", ctx -> {
            long uid = session(ctx).userId();
            ctx.json(Map.of("prefs", bank.push.prefs(uid), "devices", bank.push.deviceCount(uid)));
        });
        app.put("/api/push/prefs", ctx -> ctx.json(bank.push.savePrefs(session(ctx).userId(),
                new com.ershein.service.PushService.Prefs(ctx.bool("daily"), ctx.str("time"), ctx.bool("weekly"),
                        ctx.str("weeklyDay"), ctx.bool("budget"), ctx.bool("goals"), ctx.str("quietFrom"),
                        ctx.str("quietTo"), !Boolean.FALSE.equals(ctx.json().get("gameya")),
                        !Boolean.FALSE.equals(ctx.json().get("debt"))))));
        app.post("/api/push/test", ctx -> ctx.json(Map.of("sent", bank.push.sendTest(session(ctx).userId()))));
        app.get("/api/coach/ai", ctx -> ctx.json(Map.of("enabled", bank.ai.enabled())));
        app.post("/api/coach/chat", ctx -> {
            Object messages = ctx.json().get("messages");
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> list = messages instanceof List<?> l
                    ? l.stream().filter(Map.class::isInstance).map(m -> (Map<String, Object>) m).toList() : List.of();
            ctx.json(bank.ai.chat(session(ctx).userId(), list));
        });
        app.post("/api/coach/receipt", ctx -> ctx.json(bank.ai.readReceipt(session(ctx).userId(),
                ctx.str("image"), ctx.str("mimeType"))));

        // ----- savings goals
        app.get("/api/goals", ctx -> ctx.json(
                bank.goals.list(session(ctx).userId()).stream().map(GoalDto::of).toList()));
        app.post("/api/goals", ctx -> ctx.status(201).json(GoalDto.of(bank.goals.create(session(ctx).userId(),
                ctx.lng("accountId"), ctx.str("name"), ctx.decimal("targetAmount"), ctx.str("targetDate")))));
        app.post("/api/goals/{id}/contribute", ctx -> ctx.json(GoalDto.of(
                bank.goals.contribute(session(ctx).userId(), ctx.pathId(), ctx.decimal("amount")))));
        app.post("/api/goals/{id}/withdraw", ctx -> ctx.json(GoalDto.of(
                bank.goals.withdraw(session(ctx).userId(), ctx.pathId(), ctx.decimal("amount")))));
        app.delete("/api/goals/{id}", ctx -> {
            bank.goals.delete(session(ctx).userId(), ctx.pathId());
            ctx.status(204);
        });

        // ----- notifications and the simulated SMS inbox
        app.get("/api/notifications", ctx -> ctx.json(bank.notifications.list(session(ctx).userId())));
        app.post("/api/notifications/read-all", ctx -> {
            bank.notifications.markAllRead(session(ctx).userId());
            ctx.status(204);
        });
        app.get("/api/sms", ctx -> ctx.json(bank.notifications.smsInbox(session(ctx).userId())));

        // ----- admin console
        app.get("/api/admin/overview", ctx -> ctx.json(bank.admin.overview()));
        app.get("/api/admin/reviews", ctx -> ctx.json(bank.admin.reviewQueue()));
        app.post("/api/admin/reviews/{id}/approve", ctx -> {
            Session s = session(ctx);
            bank.admin.approve(s.userId(), s.username(), ctx.pathId());
            ctx.json(Map.of("message", "Approved. The money was sent."));
        });
        app.post("/api/admin/reviews/{id}/reject", ctx -> {
            Session s = session(ctx);
            bank.admin.reject(s.userId(), s.username(), ctx.pathId());
            ctx.json(Map.of("message", "Rejected. The money is back with the customer."));
        });
        app.get("/api/admin/customers", ctx -> ctx.json(bank.admin.customers(ctx.queryParam("q"))));
        app.post("/api/admin/users/{id}/lock", ctx -> {
            bank.admin.setUserLocked(session(ctx).username(), ctx.pathId(), true);
            ctx.json(Map.of("message", "Login locked."));
        });
        app.post("/api/admin/users/{id}/unlock", ctx -> {
            bank.admin.setUserLocked(session(ctx).username(), ctx.pathId(), false);
            ctx.json(Map.of("message", "Login unlocked."));
        });
        app.post("/api/admin/users/{id}/reset-limits", ctx -> {
            bank.admin.resetLimits(session(ctx).username(), ctx.pathId());
            ctx.json(Map.of("message", "Limits reset. The customer can use the full daily limits again."));
        });
        app.post("/api/admin/users/{id}/reset-pin", ctx -> {
            bank.pins.reset(session(ctx).username(), ctx.pathId());
            ctx.json(Map.of("message", "PIN reset. The customer will create a new one."));
        });
        app.post("/api/admin/users/{id}/logout-all", ctx -> {
            String who = session(ctx).username();
            long id = ctx.pathId();
            bank.sessions.invalidateUser(id);
            bank.db.inTransaction(c -> {
                bank.audit.append(c, who, "SESSIONS_ENDED", "user " + id);
                return null;
            });
            ctx.json(Map.of("message", "Signed out on every device."));
        });
        app.post("/api/admin/users/{id}/forget-devices", ctx -> ctx.json(Map.of("forgotten",
                bank.guard.forgetAllDevices(session(ctx).username(), ctx.pathId()))));
        app.post("/api/admin/users/{id}/card", ctx -> ctx.json(bank.cards.adminAction(session(ctx).username(), ctx.pathId(), ctx.str("action"))));
        app.post("/api/admin/message", ctx -> {
            String who = session(ctx).username();
            String title = ctx.str("title");
            String text = ctx.str("message");
            if (title == null || title.isBlank() || text == null || text.isBlank() || title.length() > 60 || text.length() > 500) {
                throw new ValidationException("Write a title (up to 60) and a message (up to 500).");
            }
            Object target = ctx.json().get("userId");
            List<Long> ids = new java.util.ArrayList<>();
            int sent = bank.db.inTransaction(c -> {
                if (target != null && !target.toString().isBlank()) {
                    ids.add(Long.valueOf(target.toString().replaceAll("\\.0$", "")));
                } else {
                    bank.repos.users().findByRole(c, com.ershein.model.Role.CUSTOMER).forEach(u -> ids.add(u.getId()));
                }
                for (long uid : ids) {
                    bank.notifications.notify(c, uid, "INFO", title.trim(), text.trim());
                }
                bank.audit.append(c, who, "STAFF_MESSAGE", (target == null ? "all customers" : "user " + target) + ": " + title.trim());
                return ids.size();
            });
            for (long uid : ids) {
                bank.telegram.send(uid, "📣 " + title.trim() + "\n" + text.trim());
            }
            ctx.json(Map.of("sent", sent));
        });
        app.get("/api/admin/alerts", ctx -> ctx.json(Map.of("alerts", bank.alerts.list("1".equals(ctx.queryParam("open")),
                ctx.queryInt("limit", 50)), "open", bank.alerts.openCount())));
        app.post("/api/admin/alerts/{id}/ack", ctx -> {
            bank.alerts.ack(session(ctx).username(), ctx.pathId());
            ctx.json(Map.of("open", bank.alerts.openCount()));
        });
        app.post("/api/admin/alerts/ack-all", ctx -> {
            bank.alerts.ack(session(ctx).username(), null);
            ctx.json(Map.of("open", 0));
        });
        app.get("/api/admin/stats", ctx -> ctx.json(bank.alerts.stats(ctx.queryInt("days", 14))));
        if (TEST_MODE) {
            // Local tests: feed the bot a Telegram update without Telegram.
            app.post("/api/test/telegram/link-code", ctx -> ctx.json(Map.of("code", bank.telegram.testLinkCode(session(ctx).userId()))));
            app.post("/api/test/telegram/update", ctx -> {
                session(ctx);
                ctx.json(bank.telegram.handle(ctx.json()));
            });
            app.post("/api/test/alerts/scan", ctx -> {
                session(ctx);
                bank.alerts.scan();
                ctx.json(Map.of("open", bank.alerts.openCount()));
            });
        }
        app.post("/api/admin/accounts/{id}/freeze", ctx -> {
            bank.admin.setAccountFrozen(session(ctx).username(), ctx.pathId(), true);
            ctx.json(Map.of("message", "Account frozen."));
        });
        app.post("/api/admin/accounts/{id}/unfreeze", ctx -> {
            bank.admin.setAccountFrozen(session(ctx).username(), ctx.pathId(), false);
            ctx.json(Map.of("message", "Account active again."));
        });
        app.get("/api/admin/cash", ctx -> ctx.json(bank.cash.pendingCash()));
        app.post("/api/admin/cash/confirm", ctx -> {
            var r = bank.cash.confirmCash(session(ctx).username(), ctx.str("reference"), ctx.decimal("amount"));
            bank.life.onMoneyIn(r.userId(), r.accountId(), r.amount());
            ctx.json(r);
        });
        app.get("/api/admin/audit", ctx -> ctx.json(bank.admin.auditLog(Math.min(ctx.queryInt("limit", 100), 500))));
        app.post("/api/admin/audit/verify", ctx -> ctx.json(bank.admin.verifyAudit(session(ctx).username())));
        app.get("/api/admin/rules", ctx -> ctx.json(Map.of("rules", bank.admin.rules(),
                "settings", bank.admin.settingsMap())));
        app.put("/api/admin/settings", ctx -> {
            Map<String, String> changes = new LinkedHashMap<>();
            ctx.json().forEach((k, v) -> changes.put(k, String.valueOf(v)));
            ctx.json(bank.admin.updateSettings(session(ctx).username(), changes));
        });
    }

    /** Every /api/ call except login, register and health needs a valid session; /api/admin/ needs an officer. */
    private void authenticate(Ctx ctx) {
        if (PUBLIC.contains(ctx.path())) {
            return;
        }
        Session s = bank.sessions.validate(bearer(ctx), !"1".equals(ctx.header("X-Passive")));
        ctx.attribute(SESSION, s);
        if (ctx.path().startsWith("/api/admin/") && !s.isAdmin()) {
            throw new ForbiddenException();
        }
    }

    /** Token + user, and remembers the device when the customer ticked "remember this device". */
    private Map<String, Object> loggedIn(com.ershein.model.User user, Ctx ctx) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("token", bank.sessions.create(user).token());
        out.put("user", UserDto.of(user));
        if (ctx.bool("remember")) {
            String ua = ctx.header("User-Agent");
            out.put("deviceToken", bank.guard.trust(user.getId(), deviceLabel(ua)));
        }
        return out;
    }

    private static String deviceLabel(String ua) {
        if (ua == null) {
            return "Device";
        }
        String os = ua.contains("iPhone") ? "iPhone" : ua.contains("Android") ? "Android" : ua.contains("Windows") ? "Windows"
                : ua.contains("Mac OS") ? "Mac" : ua.contains("Linux") ? "Linux" : "Device";
        String br = ua.contains("Edg/") ? "Edge" : ua.contains("Chrome/") ? "Chrome" : ua.contains("Firefox/") ? "Firefox"
                : ua.contains("Safari/") ? "Safari" : "Browser";
        return br + " · " + os;
    }

    /** A payment is confirmed with Face ID / fingerprint (a passkey signature) or the 6-digit PIN. */
    private void confirmIdentity(Ctx ctx, long userId) {
        if (ctx.json().get("passkey") instanceof Map<?, ?> pk) {
            bank.guard.confirmWithPasskey(userId, str(pk.get("id")), str(pk.get("clientDataJSON")),
                    str(pk.get("authenticatorData")), str(pk.get("signature")), origin(ctx), rpId(ctx));
            return;
        }
        bank.pins.check(userId, ctx.str("pin"));
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }

    /** The site name passkeys are bound to (no port). */
    private static String rpId(Ctx ctx) {
        String host = ctx.header("X-Forwarded-Host");
        if (host == null || host.isBlank()) {
            host = ctx.header("Host");
        }
        host = host == null ? "localhost" : host.split(",")[0].trim();
        return host.replaceAll(":\\d+$", "");
    }

    private static String origin(Ctx ctx) {
        String o = ctx.header("Origin");
        if (o != null && !o.isBlank()) {
            return o;
        }
        String proto = ctx.header("X-Forwarded-Proto");
        String host = ctx.header("Host");
        return (proto == null ? "http" : proto) + "://" + host;
    }

    private static Session session(Ctx ctx) {
        return ctx.attribute(SESSION);
    }

    private static String bearer(Ctx ctx) {
        String h = ctx.header("Authorization");
        return h != null && h.startsWith("Bearer ") ? h.substring(7).trim() : null;
    }

    private static TransactionResultDto result(TransactionService.TransactionResult r) {
        return new TransactionResultDto(TransactionDto.of(r.transaction()), RiskDto.of(r.risk()), r.message());
    }

    private static AccountType parseType(String type) {
        try {
            return AccountType.valueOf(type == null ? "" : type.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ValidationException("Choose SAVINGS or CURRENT.");
        }
    }

    private static com.ershein.coach.ExpenseSource expenseSource(String s) {
        if (s == null || s.isBlank()) {
            return com.ershein.coach.ExpenseSource.MANUAL;
        }
        try {
            return com.ershein.coach.ExpenseSource.valueOf(s.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ValidationException("source must be MANUAL, RECEIPT, SMS or BANK.");
        }
    }

    private static Integer intOf(Object o) {
        if (o == null) {
            return null;
        }
        try {
            return (int) Double.parseDouble(o.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

}

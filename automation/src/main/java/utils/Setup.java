package utils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Fast test data through the API, so every UI test starts from a clean, known state. */
public final class Setup {
    private Setup() {
    }

    /** A fresh customer: username, session token and (optionally) one account. */
    public record Customer(String username, String token, long accountId, String accountNumber) {
    }

    /**
     * withPin = true for every test that logs in through the UI: a customer without a PIN is sent to the
     * Create PIN page first (only PinTest needs that).
     */
    public static Customer customer(String prefix, String type, String deposit, boolean withPin) {
        String u = Api.newCustomer(prefix);
        String t = Api.login(u, TestData.PASSWORD);
        long id = 0;
        String number = null;
        if (type != null) {
            Map<String, Object> a = Api.openAccount(t, type, deposit);
            id = ((Number) a.get("id")).longValue();
            number = (String) a.get("accountNumber");
        }
        if (withPin) {
            Api.setPin(t, TestData.PIN);
        }
        return new Customer(u, t, id, number);
    }

    public static String officer() {
        return Api.login(Config.officerUser(), Config.officerPassword());
    }

    /** Changes Fraud rules / limits as the officer, e.g. settings("daily_transfer_limit", "1000"). */
    /**
     * The late-night fraud rule (12 AM - 5 AM) adds 20 risk points to transfers of 2,000 or more.
     * Tests that depend on the risk score turn it off so the result is the same at any time of day,
     * then turn it back on in a finally block.
     */
    public static void nightRuleOff() {
        settings("r4_points", "0");
    }

    public static void nightRuleOn() {
        settings("r4_points", "20");
    }

    public static void settings(String key, String value) {
        Api.Res r = Api.call("PUT", officer(), "/api/admin/settings", Map.of(key, value));
        if (r.status() != 200) {
            throw new IllegalStateException("Settings failed: " + r.body());
        }
    }

    public static long userId(String username) {
        for (Map<String, Object> c : Api.get(officer(), "/api/admin/customers?q=" + username).list()) {
            if (username.equals(c.get("username"))) {
                return ((Number) c.get("id")).longValue();
            }
        }
        throw new IllegalStateException("No customer " + username);
    }

    public static void officerAction(String username, String action) { // lock, unlock, reset-pin ...
        Api.post(officer(), "/api/admin/users/" + userId(username) + "/" + action, Map.of());
    }

    /** Card number, expiry and CVV (the API needs the PIN, like the Show button). */
    public static Map<String, Object> card(String token, String pin) {
        Api.get(token, "/api/card"); // the card is made the first time the customer opens it
        Api.Res r = Api.post(token, "/api/card/reveal", Map.of("pin", pin));
        if (r.status() != 200) {
            throw new IllegalStateException("Card details failed: " + r.body());
        }
        return r.map();
    }

    public static double balance(Customer c) {
        return Api.balance(c.token(), c.accountId());
    }

    public static void transfer(Customer from, String toUsername, String amount) {
        Map<String, Object> b = new HashMap<>(Map.of("fromAccountId", from.accountId(), "toUsername", toUsername,
                "amount", amount, "pin", TestData.PIN));
        Api.post(from.token(), "/api/transactions/transfer", b);
    }

    public static List<Map<String, Object>> notifications(String token) {
        return Api.get(token, "/api/notifications").list();
    }
}

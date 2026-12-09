package utils;

import org.openqa.selenium.json.Json;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Prepares test data through the REST API (much faster than clicking): a new customer, an account,
 * a PIN, and reads the code from the simulated phone inbox. UI tests then check the screens.
 */
public final class Api {
    private Api() {
    }

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final Json JSON = new Json();

    public record Res(int status, String body) {
        @SuppressWarnings("unchecked")
        public Map<String, Object> map() {
            return JSON.toType(body, Map.class);
        }

        @SuppressWarnings("unchecked")
        public List<Map<String, Object>> list() {
            return JSON.toType(body, List.class);
        }
    }

    public static Res call(String method, String token, String path, Object body) {
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(Config.baseUrl() + path))
                    .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json");
            if (token != null) {
                b.header("Authorization", "Bearer " + token);
            }
            b.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(JSON.toJson(body)));
            HttpResponse<String> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
            return new Res(r.statusCode(), r.body());
        } catch (Exception e) {
            throw new IllegalStateException("API call failed: " + method + " " + path, e);
        }
    }

    public static Res post(String token, String path, Object body) {
        return call("POST", token, path, body);
    }

    public static Res get(String token, String path) {
        return call("GET", token, path, null);
    }

    /** Remembered-device tokens of the customers this run created, so later logins skip the new-device step. */
    private static final Map<String, String> DEVICES = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Logs in and returns the session token. New devices get a second step; locally (ERSHEIN_TEST_MODE) the server
     * hands back the code, so the helper can pass it like a customer typing the code from the e-mail.
     */
    @SuppressWarnings("unchecked")
    public static String login(String username, String password) {
        Map<String, Object> body = new java.util.HashMap<>(Map.of("username", username, "password", password));
        if (DEVICES.containsKey(username)) {
            body.put("deviceToken", DEVICES.get(username));
        }
        Res r = post(null, "/api/auth/login", body);
        if (r.status() != 200) {
            throw new IllegalStateException("Login failed for " + username + ": " + r.body());
        }
        Map<String, Object> m = r.map();
        if (m.get("step") instanceof Map<?, ?> step) {
            return passStep(username, (Map<String, Object>) step);
        }
        return (String) m.get("token");
    }

    public static String deviceToken(String username) {
        return DEVICES.get(username);
    }

    private static String passStep(String username, Map<String, Object> step) {
        Object code = step.get("devCode");
        if (code == null) {
            throw new IllegalStateException("The server asked for an e-mail code. Run the app with ERSHEIN_TEST_MODE=true for automation.");
        }
        Res v = post(null, "/api/auth/step/verify", Map.of("challengeId", step.get("challengeId"), "method", "email",
                "code", code, "remember", true));
        if (v.status() != 200) {
            throw new IllegalStateException("Second step failed: " + v.body());
        }
        Map<String, Object> m = v.map();
        if (m.get("deviceToken") != null) {
            DEVICES.put(username, (String) m.get("deviceToken"));
        }
        return (String) m.get("token");
    }

    /** A brand-new customer. Returns the username; the password is TestData.PASSWORD. */
    public static String newCustomer(String prefix) {
        String u = TestData.username(prefix);
        Res r = post(null, "/api/auth/register", Map.of("fullName", "QA " + capital(prefix) + " Tester",
                "email", TestData.email(u), "phone", TestData.mobile(), "username", u, "password", TestData.PASSWORD));
        if (r.status() != 201) {
            throw new IllegalStateException("Register failed: " + r.body());
        }
        if (r.map().get("step") instanceof Map<?, ?> step) {
            @SuppressWarnings("unchecked")
            Map<String, Object> st = (Map<String, Object>) step;
            passStep(u, st); // confirms the e-mail like the customer would
        }
        return u;
    }

    /** Opens an account; type = CURRENT or SAVINGS. Returns {id, accountNumber, ...}. */
    public static Map<String, Object> openAccount(String token, String type, String deposit) {
        Res r = post(token, "/api/accounts", Map.of("type", type, "initialDeposit", deposit));
        if (r.status() != 201) {
            throw new IllegalStateException("Open account failed: " + r.body());
        }
        return r.map();
    }

    public static void setPin(String token, String pin) {
        Res r = post(token, "/api/me/pin", Map.of("password", TestData.PASSWORD, "pin", pin));
        if (r.status() != 200) {
            throw new IllegalStateException("Set PIN failed: " + r.body());
        }
    }

    /** The customer's mobile number (needed at the ATM). */
    public static String phone(String token) {
        return String.valueOf(get(token, "/api/me").map().get("user") instanceof Map<?, ?> u ? u.get("phone") : "");
    }

    /** Money held on the account for transfers waiting for the officer's review. */
    public static double held(String token, long accountId) {
        for (Map<String, Object> a : get(token, "/api/accounts").list()) {
            if (((Number) a.get("id")).longValue() == accountId) {
                return Double.parseDouble(String.valueOf(a.get("holdAmount")));
            }
        }
        throw new IllegalStateException("Account " + accountId + " not found");
    }

    public static double balance(String token, long accountId) {
        for (Map<String, Object> a : get(token, "/api/accounts").list()) {
            if (((Number) a.get("id")).longValue() == accountId) {
                return Double.parseDouble(String.valueOf(a.get("balance")));
            }
        }
        throw new IllegalStateException("Account " + accountId + " not found");
    }

    private static final Pattern SIX = Pattern.compile("\\b(\\d{6})\\b");

    /** Newest 6-digit code in the simulated phone inbox (GET /api/sms). */
    public static String latestCode(String token) {
        List<Map<String, Object>> sms = get(token, "/api/sms").list();
        sms.sort((a, b) -> Long.compare(((Number) b.get("id")).longValue(), ((Number) a.get("id")).longValue()));
        for (Map<String, Object> m : sms) {
            Matcher x = SIX.matcher(String.valueOf(m.get("message")));
            if (x.find()) {
                return x.group(1);
            }
        }
        throw new IllegalStateException("No code in the phone inbox yet");
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}

package com.ershak.qa.utils;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small REST helper: create test data fast and read the OTP from the simulated phone inbox. */
public final class Api {
    private Api() {}

    static { RestAssured.baseURI = Config.baseUrl(); }

    public static Response post(String token, String path, Object body) {
        var req = RestAssured.given().contentType(ContentType.JSON).body(body);
        if (token != null) req.header("Authorization", "Bearer " + token);
        return req.post(path);
    }

    public static Response get(String token, String path) {
        var req = RestAssured.given();
        if (token != null) req.header("Authorization", "Bearer " + token);
        return req.get(path);
    }

    public static String login(String username, String password) {
        Response r = post(null, "/api/auth/login", Map.of("username", username, "password", password));
        if (r.statusCode() != 200) throw new IllegalStateException("Login failed for " + username + ": " + r.asString());
        return r.jsonPath().getString("token");
    }

    /** Registers a brand-new customer and returns its username (password = TestData.STRONG_PASSWORD). */
    public static String registerCustomer(String prefix) {
        String u = TestData.username(prefix);
        Response r = post(null, "/api/auth/register", Map.of(
                "fullName", "QA " + prefix, "email", TestData.email(u), "phone", TestData.mobile(),
                "username", u, "password", TestData.STRONG_PASSWORD));
        if (r.statusCode() != 200) throw new IllegalStateException("Register failed: " + r.asString());
        return u;
    }

    /** Opens an account and returns its id. type = "CURRENT" or "SAVINGS". */
    public static long openAccount(String token, String type, String deposit) {
        Response r = post(token, "/api/accounts", Map.of("type", type, "initialDeposit", deposit));
        if (r.statusCode() != 200) throw new IllegalStateException("Open account failed: " + r.asString());
        return r.jsonPath().getLong("id");
    }

    private static final Pattern SIX_DIGITS = Pattern.compile("\\b(\\d{6})\\b");

    /** Latest OTP code from GET /api/sms (the app's simulated phone inbox). */
    public static String latestOtp(String token) {
        List<Map<String, Object>> sms = new java.util.ArrayList<>(get(token, "/api/sms").jsonPath().getList("$"));
        sms.sort((a, b) -> Long.compare(((Number) b.get("id")).longValue(), ((Number) a.get("id")).longValue())); // newest first
        for (Map<String, Object> m : sms) {
            Matcher x = SIX_DIGITS.matcher(String.valueOf(m.get("message")));
            if (x.find()) return x.group(1);
        }
        throw new IllegalStateException("No OTP in the phone inbox yet");
    }
}

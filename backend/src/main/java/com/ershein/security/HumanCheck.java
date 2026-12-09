package com.ershein.security;

import com.ershein.exception.ValidationException;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * "Are you a person?" at sign-up: Cloudflare Turnstile (free, no puzzles for real people).
 * Turned on by TURNSTILE_SITE_KEY + TURNSTILE_SECRET. A hidden honeypot field also stops simple bots.
 */
public final class HumanCheck {

    private static final String SITE_KEY = env("TURNSTILE_SITE_KEY");
    private static final String SECRET = env("TURNSTILE_SECRET");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

    private HumanCheck() {
    }

    public static String siteKey() {
        return SITE_KEY != null && SECRET != null ? SITE_KEY : "";
    }

    /** Throws if the request looks like a bot. */
    public static void check(String honeypot, String token, String ip) {
        if (honeypot != null && !honeypot.isBlank()) {
            throw new ValidationException("BOT", "We couldn't confirm you're a person. Try again.");
        }
        if (SECRET == null || SITE_KEY == null) {
            return;
        }
        if (token == null || token.isBlank()) {
            throw new ValidationException("BOT", "Please confirm you're not a robot.");
        }
        try {
            String form = "secret=" + URLEncoder.encode(SECRET, StandardCharsets.UTF_8)
                    + "&response=" + URLEncoder.encode(token, StandardCharsets.UTF_8)
                    + (ip == null ? "" : "&remoteip=" + URLEncoder.encode(ip, StandardCharsets.UTF_8));
            HttpRequest req = HttpRequest.newBuilder(URI.create("https://challenges.cloudflare.com/turnstile/v0/siteverify"))
                    .timeout(Duration.ofSeconds(10)).header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form)).build();
            String body = HTTP.send(req, HttpResponse.BodyHandlers.ofString()).body();
            if (!body.replace(" ", "").contains("\"success\":true")) {
                throw new ValidationException("BOT", "We couldn't confirm you're a person. Try again.");
            }
        } catch (ValidationException e) {
            throw e;
        } catch (Exception e) {
            // Cloudflare unreachable: don't block real people because of a network problem.
            System.err.println("[turnstile] " + e.getMessage());
        }
    }

    private static String env(String n) {
        String v = com.ershein.util.Env.get(n);
        return v == null || v.isBlank() ? null : v.trim();
    }
}

package com.ershein.service;

import com.ershein.web.Json;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

/**
 * Sends real e-mail over HTTPS (Brevo's transactional API), so codes and "was this you?" alerts reach the
 * customer outside the app. Hosts like Railway block SMTP ports, so plain SMTP is not used.
 * Turned on by BREVO_API_KEY and MAIL_FROM; without them it does nothing and the app relies on push + the
 * in-app message inbox.
 */
public class MailService {

    private final String key = env("BREVO_API_KEY");
    private final String from = env("MAIL_FROM");
    /** Alternative with no sign-up: a Google Apps Script web app in your own Gmail (MAIL_SCRIPT_URL + MAIL_SCRIPT_SECRET). */
    private final String scriptUrl = env("MAIL_SCRIPT_URL");
    private final String scriptSecret = env("MAIL_SCRIPT_SECRET");
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL).build();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "mail");
        t.setDaemon(true);
        return t;
    });

    public boolean enabled() {
        return (key != null && from != null) || (scriptUrl != null && scriptSecret != null);
    }

    /** Sends in the background; failures are logged, never shown to the customer. */
    public void send(java.util.function.Supplier<String> recipient, String subject, String text) {
        if (!enabled()) {
            return;
        }
        worker.submit(() -> {
            try {
                Thread.sleep(800); // let the caller's database transaction commit first
                String to = recipient.get();
                if (to == null || to.isBlank()) {
                    return;
                }
                String html = "<div style=\"font-family:Arial,sans-serif;font-size:15px;line-height:1.6\">"
                        + escape(text).replace("\n", "<br>")
                        + "<p style=\"color:#888;font-size:12px\">Ershein · قرشين — never share your codes with anyone. الحرص واجب</p></div>";
                if (scriptUrl != null && scriptSecret != null) {
                    String sb = Json.write(Map.of("secret", scriptSecret, "to", to, "subject", subject, "html", html, "text", text));
                    HttpRequest sr = HttpRequest.newBuilder(URI.create(scriptUrl)).timeout(Duration.ofSeconds(20))
                            .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(sb)).build();
                    HttpResponse<String> res = http.send(sr, HttpResponse.BodyHandlers.ofString());
                    if (res.statusCode() >= 300 || !res.body().contains("ok")) {
                        System.err.println("[mail] script " + res.statusCode() + " " + res.body().substring(0, Math.min(200, res.body().length())));
                    }
                    return;
                }
                String body = Json.write(Map.of(
                        "sender", Map.of("email", from, "name", "Ershein قرشين"),
                        "to", List.of(Map.of("email", to)),
                        "subject", subject,
                        "htmlContent", html,
                        "textContent", text)); // a plain-text copy too: mail with HTML only looks more like spam
                HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.brevo.com/v3/smtp/email"))
                        .timeout(Duration.ofSeconds(15))
                        .header("api-key", key)
                        .header("Content-Type", "application/json")
                        .header("Accept", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build();
                HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() >= 300) {
                    System.err.println("[mail] " + res.statusCode() + " " + res.body());
                }
            } catch (Exception e) {
                System.err.println("[mail] " + e.getMessage());
            }
        });
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String env(String name) {
        String v = com.ershein.util.Env.get(name);
        return v == null || v.isBlank() ? null : v.trim();
    }
}

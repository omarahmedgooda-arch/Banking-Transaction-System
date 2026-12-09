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
                String html = html(text);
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

    /** The app's public address, for the logo and the link in each e-mail. */
    private static final String SITE = siteUrl();

    private static String siteUrl() {
        String v = env("ERSHEIN_PUBLIC_URL");
        return v == null ? "https://ershein-production.up.railway.app" : v.replaceAll("/+$", "");
    }

    /**
     * The e-mail in the app's look: a dark header with the logo, the message (a code gets its own box), and a
     * short footer. Built with tables and inline styles because that is what e-mail apps render reliably.
     */
    static String html(String text) {
        String lower = text.toLowerCase();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?<!\\d)\\d{6}(?!\\d)").matcher(text);
        String code = (lower.contains("code") || text.contains("كود")) && m.find() ? m.group() : null;
        StringBuilder body = new StringBuilder();
        if (code != null) {
            body.append("<div style=\"margin:0 0 18px;text-align:center\"><span style=\"display:inline-block;background:#EEF6FC;")
                    .append("border:1px solid #CFE9FA;border-radius:12px;padding:12px 22px;font:700 30px/1 'Courier New',monospace;")
                    .append("letter-spacing:8px;color:#0E1B2A\">").append(code).append("</span></div>");
        }
        for (String line : text.split("\n")) {
            if (line.isBlank()) {
                continue;
            }
            String l = escape(line.trim());
            if (code != null) {
                l = l.replace(code, "<b style=\"color:#1B6FA3\">" + code + "</b>");
            }
            body.append("<p dir=\"auto\" style=\"margin:0 0 12px\">").append(l).append("</p>");
        }
        return "<!doctype html><html><body style=\"margin:0;padding:0;background:#EEF3F7\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:#EEF3F7\">"
                + "<tr><td align=\"center\" style=\"padding:24px 12px\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"max-width:520px;"
                + "background:#ffffff;border-radius:16px;overflow:hidden;font-family:Arial,Tahoma,sans-serif;color:#0E1B2A\">"
                + "<tr><td style=\"background:#0E1B2A;padding:18px 24px\"><img src=\"" + SITE + "/ershein-logo-dark.png\" width=\"150\""
                + " height=\"52\" alt=\"قرشين · Ershein\" style=\"display:block;border:0;color:#8FD3FF;font:700 20px Arial,sans-serif\"></td></tr>"
                + "<tr><td style=\"padding:24px 24px 10px;font-size:15px;line-height:1.7\">" + body + "</td></tr>"
                + "<tr><td style=\"padding:14px 24px 20px;font-size:12px;line-height:1.6;color:#566676;border-top:1px solid #E1E8EE\">"
                + "<p dir=\"ltr\" style=\"margin:0\">Never share your codes with anyone.</p>"
                + "<p dir=\"rtl\" style=\"margin:2px 0 0\">ماتقولش الكود لحد، الحرص واجب.</p>"
                + "<p dir=\"rtl\" style=\"margin:6px 0 0\"><a href=\"" + SITE + "\" style=\"color:#1B6FA3;text-decoration:none;font-weight:700\">"
                + "قرشين · Ershein</a> — صوت ضميرك في فلوسك</p></td></tr></table></td></tr></table></body></html>";
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String env(String name) {
        String v = com.ershein.util.Env.get(name);
        return v == null || v.isBlank() ? null : v.trim();
    }
}

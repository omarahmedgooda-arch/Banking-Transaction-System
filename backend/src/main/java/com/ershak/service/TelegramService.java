package com.ershak.service;

import com.ershak.db.Database;
import com.ershak.web.Json;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Codes and security alerts on Telegram: a real channel outside the app, free, and instant in Egypt.
 * The customer taps "Link Telegram", opens t.me/&lt;bot&gt;?start=&lt;one-time code&gt;, and the bot remembers their chat.
 * Uses long polling (getUpdates), so no public webhook is needed. Turned on by TELEGRAM_BOT_TOKEN.
 */
public class TelegramService {

    private final String token = env("TELEGRAM_BOT_TOKEN");
    private final Database db;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private final Map<String, Long> linkCodes = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private volatile String botName;
    private long offset;

    public TelegramService(Database db) {
        this.db = db;
        db.inTransaction(c -> {
            try (var st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS telegram_links (user_id INTEGER PRIMARY KEY REFERENCES users (id), "
                        + "chat_id INTEGER NOT NULL, linked_at INTEGER NOT NULL)");
            }
            return null;
        });
        if (enabled()) {
            ScheduledExecutorService ex = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "telegram");
                t.setDaemon(true);
                return t;
            });
            ex.scheduleWithFixedDelay(this::poll, 3, 2, TimeUnit.SECONDS);
        }
    }

    public boolean enabled() {
        return token != null;
    }

    public Map<String, Object> status(long userId) {
        return Map.of("enabled", enabled(), "linked", chatId(userId) != null, "bot", botName() == null ? "" : botName());
    }

    /** One-time link for the customer to open in Telegram. */
    public Map<String, Object> link(long userId) {
        if (!enabled() || botName() == null) {
            throw new com.ershak.exception.ValidationException("TELEGRAM_OFF", "Telegram isn't set up on the server yet.");
        }
        byte[] b = new byte[12];
        random.nextBytes(b);
        String code = java.util.HexFormat.of().formatHex(b);
        linkCodes.put(code, userId);
        return Map.of("url", "https://t.me/" + botName() + "?start=" + code);
    }

    public void unlink(long userId) {
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM telegram_links WHERE user_id = ?")) {
                ps.setLong(1, userId);
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** Sends in the background if the customer linked Telegram; silently does nothing otherwise. */
    public void send(long userId, String text) {
        if (!enabled()) {
            return;
        }
        Thread.ofVirtual().start(() -> {
            try {
                Thread.sleep(500);
                Long chat = chatId(userId);
                if (chat != null) {
                    call("sendMessage", "chat_id=" + chat + "&text=" + URLEncoder.encode(text, StandardCharsets.UTF_8));
                }
            } catch (Exception e) {
                System.err.println("[telegram] " + e.getMessage());
            }
        });
    }

    private Long chatId(long userId) {
        return db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT chat_id FROM telegram_links WHERE user_id = ?")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getLong(1) : null;
                }
            }
        });
    }

    private String botName() {
        if (botName == null && enabled()) {
            try {
                Object r = Json.parse(call("getMe", ""));
                if (r instanceof Map<?, ?> m && m.get("result") instanceof Map<?, ?> me) {
                    botName = String.valueOf(me.get("username"));
                }
            } catch (Exception e) {
                System.err.println("[telegram] " + e.getMessage());
            }
        }
        return botName;
    }

    @SuppressWarnings("unchecked")
    private void poll() {
        try {
            Object r = Json.parse(call("getUpdates", "timeout=0&offset=" + offset));
            if (!(r instanceof Map<?, ?> m) || !(m.get("result") instanceof List<?> updates)) {
                return;
            }
            for (Object o : updates) {
                Map<String, Object> u = (Map<String, Object>) o;
                offset = ((Number) u.get("update_id")).longValue() + 1;
                if (!(u.get("message") instanceof Map<?, ?> msg)) {
                    continue;
                }
                String text = String.valueOf(msg.get("text"));
                long chat = ((Number) ((Map<String, Object>) msg.get("chat")).get("id")).longValue();
                if (text.startsWith("/start ")) {
                    Long userId = linkCodes.remove(text.substring(7).trim());
                    if (userId != null) {
                        db.inTransaction(c -> {
                            try (PreparedStatement ps = c.prepareStatement(
                                    "INSERT OR REPLACE INTO telegram_links (user_id, chat_id, linked_at) VALUES (?, ?, ?)")) {
                                ps.setLong(1, userId);
                                ps.setLong(2, chat);
                                ps.setLong(3, System.currentTimeMillis());
                                ps.executeUpdate();
                            }
                            return null;
                        });
                        call("sendMessage", "chat_id=" + chat + "&text=" + URLEncoder.encode(
                                "تمام ✅ حساب قرشك اتربط. هنبعتلك هنا أكواد التأكيد وتنبيهات الأمان بس. Ershak is linked.", StandardCharsets.UTF_8));
                        continue;
                    }
                }
                call("sendMessage", "chat_id=" + chat + "&text=" + URLEncoder.encode(
                        "ده بوت قرشك للأكواد والتنبيهات. اربطه من التطبيق: الملف الشخصي ← أمان الدخول ← تليجرام.", StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            System.err.println("[telegram] " + e.getMessage());
        }
    }

    private String call(String method, String form) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.telegram.org/bot" + token + "/" + method))
                .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        return http.send(req, HttpResponse.BodyHandlers.ofString()).body();
    }

    private static String env(String n) {
        String v = System.getenv(n);
        return v == null || v.isBlank() ? null : v.trim();
    }
}

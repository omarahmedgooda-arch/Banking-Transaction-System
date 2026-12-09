package com.ershein.service;

import com.ershein.db.Database;
import com.ershein.web.Json;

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
            try (var st = c.createStatement()) {
                st.execute("ALTER TABLE telegram_links ADD COLUMN phone_verified_at INTEGER");
            } catch (java.sql.SQLException exists) {
                // already there
            }
            // Sign-ups that still have to prove the mobile number is theirs (REG-1, NTF-3).
            try (var st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS phone_checks (user_id INTEGER PRIMARY KEY REFERENCES users (id), "
                        + "verified INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL)");
            }
            // A customer without Telegram can go on without it: the number then stays unconfirmed.
            try (var st = c.createStatement()) {
                st.execute("ALTER TABLE phone_checks ADD COLUMN skipped INTEGER NOT NULL DEFAULT 0");
            } catch (java.sql.SQLException exists) {
                // already there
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
        return Map.of("enabled", enabled(), "linked", chatId(userId) != null, "phoneVerified", phoneVerified(userId),
                "bot", botName() == null ? "" : botName(), "phoneCheck", phoneCheckPending(userId),
                "phoneUnverified", phoneUnverified(userId));
    }

    /** A new customer must confirm on Telegram that the mobile number is theirs before opening an account. */
    public void requirePhoneCheck(long userId) {
        if (!enabled()) {
            return; // no bot on this server: nothing to check with
        }
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT OR REPLACE INTO phone_checks (user_id, verified, created_at) VALUES (?, 0, ?)")) {
                ps.setLong(1, userId);
                ps.setLong(2, System.currentTimeMillis());
                ps.executeUpdate();
            }
            return null;
        });
    }

    /**
     * True while a new customer has neither confirmed the number nor chosen to go on without Telegram.
     * Accounts from before this check have no row.
     */
    public boolean phoneCheckPending(long userId) {
        return db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT verified, skipped FROM phone_checks WHERE user_id = ?")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() && rs.getInt(1) == 0 && rs.getInt(2) == 0;
                }
            }
        });
    }

    /**
     * True for a customer who went on without Telegram and has not confirmed the number since. The number then
     * can't be used to find or reach them (cardless ATM withdrawal), so nobody can sign up with someone else's
     * number and use it. Accounts from before the check (no row) are not affected.
     */
    public boolean phoneUnverified(long userId) {
        return db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT verified FROM phone_checks WHERE user_id = ?")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() && rs.getInt(1) == 0;
                }
            }
        });
    }

    /** "I don't have Telegram now": the customer goes on, and the number stays unconfirmed until they confirm it later. */
    public void skipPhoneCheck(long userId) {
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE phone_checks SET skipped = 1 WHERE user_id = ? AND verified = 0")) {
                ps.setLong(1, userId);
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** One-time link for the customer to open in Telegram. */
    public Map<String, Object> link(long userId) {
        if (!enabled() || botName() == null) {
            throw new com.ershein.exception.ValidationException("TELEGRAM_OFF", "Telegram isn't set up on the server yet.");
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

    private static final String SHARE_KEYBOARD = "{\"keyboard\":[[{\"text\":\"📱 شارك رقمي · Share my number\",\"request_contact\":true}]],"
            + "\"resize_keyboard\":true,\"one_time_keyboard\":true}";
    private static final String NO_KEYBOARD = "{\"remove_keyboard\":true}";

    /** A reply to send: chat, text and an optional keyboard (JSON). */
    public record Reply(long chat, String text, String markup) {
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
                for (Reply rep : handle(u)) {
                    call("sendMessage", "chat_id=" + rep.chat() + "&text=" + URLEncoder.encode(rep.text(), StandardCharsets.UTF_8)
                            + (rep.markup() == null ? "" : "&reply_markup=" + URLEncoder.encode(rep.markup(), StandardCharsets.UTF_8)));
                }
            }
        } catch (Exception e) {
            System.err.println("[telegram] " + e.getMessage());
        }
    }

    /**
     * What the bot does with one update: /start links the chat, then asks for the phone number with Telegram's own
     * "share contact" button. The number Telegram gives must be the account's number: then the phone is marked
     * verified; otherwise the link is undone. Public so local tests can feed it updates without Telegram.
     */
    @SuppressWarnings("unchecked")
    public List<Reply> handle(Map<String, Object> u) {
        List<Reply> out = new java.util.ArrayList<>();
        if (!(u.get("message") instanceof Map<?, ?> raw)) {
            return out;
        }
        Map<String, Object> msg = (Map<String, Object>) raw;
        long chat = ((Number) ((Map<String, Object>) msg.get("chat")).get("id")).longValue();
        Long fromId = msg.get("from") instanceof Map<?, ?> f && f.get("id") instanceof Number n ? n.longValue() : null;
        String text = msg.get("text") == null ? "" : String.valueOf(msg.get("text"));
        if (msg.get("contact") instanceof Map<?, ?> contact) {
            Long linked = userForChat(chat);
            if (linked == null) {
                out.add(new Reply(chat, "اربط الحساب الأول من التطبيق: الأمان ← اربط تليجرام.", NO_KEYBOARD));
                return out;
            }
            Object cu = contact.get("user_id");
            if (fromId == null || !(cu instanceof Number cn) || cn.longValue() != fromId) {
                out.add(new Reply(chat, "ابعت رقمك إنت بالزرار، مش رقم حد تاني.", SHARE_KEYBOARD));
                return out;
            }
            String shared = egyptian(String.valueOf(contact.get("phone_number")));
            String account = egyptian(accountPhone(linked));
            if (shared != null && shared.equals(account)) {
                db.inTransaction(c -> {
                    try (PreparedStatement ps = c.prepareStatement("UPDATE telegram_links SET phone_verified_at = ? WHERE user_id = ?")) {
                        ps.setLong(1, System.currentTimeMillis());
                        ps.setLong(2, linked);
                        ps.executeUpdate();
                    }
                    try (PreparedStatement ps = c.prepareStatement("UPDATE phone_checks SET verified = 1 WHERE user_id = ?")) {
                        ps.setLong(1, linked);
                        ps.executeUpdate();
                    }
                    return null;
                });
                out.add(new Reply(chat, "تمام ✅ رقمك " + mask(account) + " اتأكد. Your phone number is verified.", NO_KEYBOARD));
            } else {
                unlink(linked);
                out.add(new Reply(chat, "الرقم ده مش هو رقم حساب قرشين، فالربط اتلغى للأمان. "
                        + "لو غيّرت رقمك عدّله في التطبيق الأول، وبعدين اربط تاني. This number doesn't match the account, so the link was removed.", NO_KEYBOARD));
            }
            return out;
        }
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
                out.add(new Reply(chat, "تمام ✅ حساب قرشين اتربط. هنبعتلك هنا الأكواد والتنبيهات والتذكيرات.\n"
                        + "آخر خطوة: دوس «شارك رقمي» تحت علشان نتأكد إن الرقم ده رقمك. Tap Share my number to verify your phone.", SHARE_KEYBOARD));
                return out;
            }
        }
        String cmd = text.trim().toLowerCase(java.util.Locale.ROOT);
        if (cmd.equals("/revoke") || cmd.equals("/stop") || cmd.equals("/unlink")) {
            Long who = userForChat(chat);
            if (who != null) {
                unlink(who);
                out.add(new Reply(chat, "تمام، فكّينا الربط. مش هيوصلك هنا أكواد ولا تنبيهات تاني. "
                        + "Telegram is unlinked; codes and reminders will no longer come here.", NO_KEYBOARD));
            } else {
                out.add(new Reply(chat, "الشات ده مش مربوط بأي حساب. This chat isn't linked to an account.", NO_KEYBOARD));
            }
            return out;
        }
        Long linked = userForChat(chat);
        if (linked != null && !phoneVerified(linked)) {
            out.add(new Reply(chat, "لسه رقمك متأكدش. دوس «شارك رقمي» تحت.", SHARE_KEYBOARD));
        } else {
            out.add(new Reply(chat, linked != null
                    ? "حسابك مربوط ✅ هنبعتلك هنا الأكواد والتنبيهات. علشان تفك الربط ابعت /revoke."
                    : "ده بوت قرشين للأكواد والتنبيهات. اربطه من التطبيق: الأمان ← اربط تليجرام.", null));
        }
        return out;
    }

    /** For local tests: a link code without opening Telegram. */
    public String testLinkCode(long userId) {
        String code = "t" + Long.toHexString(random.nextLong());
        linkCodes.put(code, userId);
        return code;
    }

    public boolean phoneVerified(long userId) {
        return db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT phone_verified_at FROM telegram_links WHERE user_id = ?")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return false;
                    }
                    rs.getLong(1);
                    return !rs.wasNull();
                }
            }
        });
    }

    private Long userForChat(long chat) {
        return db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT user_id FROM telegram_links WHERE chat_id = ? ORDER BY linked_at DESC LIMIT 1")) {
                ps.setLong(1, chat);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getLong(1) : null;
                }
            }
        });
    }

    private String accountPhone(long userId) {
        return db.read(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT phone FROM users WHERE id = ?")) {
                ps.setLong(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getString(1) : null;
                }
            }
        });
    }

    /** "+20 101 234 5678", "201012345678" and "01012345678" all become 01012345678. */
    static String egyptian(String phone) {
        if (phone == null) {
            return null;
        }
        String d = phone.replaceAll("\\D", "");
        if (d.startsWith("0020")) {
            d = d.substring(4);
        } else if (d.startsWith("20") && d.length() == 12) {
            d = d.substring(2);
        }
        if (!d.startsWith("0")) {
            d = "0" + d;
        }
        return d.length() == 11 ? d : null;
    }

    private static String mask(String p) {
        return p == null ? "" : "•••• " + p.substring(p.length() - 4);
    }

    private String call(String method, String form) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.telegram.org/bot" + token + "/" + method))
                .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        return http.send(req, HttpResponse.BodyHandlers.ofString()).body();
    }

    private static String env(String n) {
        String v = com.ershein.util.Env.get(n);
        return v == null || v.isBlank() ? null : v.trim();
    }
}

package com.ershein.security;

import com.ershein.exception.ValidationException;

import java.util.List;
import java.util.Locale;

/**
 * Stops the classic Egyptian bank scams before the money leaves: fake "customer service", prizes, "update your
 * data", investment doubling, someone asking for a code. If the transfer note looks like one, the customer must
 * read a warning, wait, and confirm they really know the person (scamAck) before we send.
 */
public final class ScamShield {

    private static final List<String> WORDS = List.of(
            "جايزة", "جائزة", "كسبت", "ربحت", "مسابقة", "سحب على", "تحديث بيانات", "تحديث البيانات", "خدمة العملاء",
            "موظف البنك", "البنك المركزي", "كود", "رقم سري", "otp", "pin", "prize", "won", "lottery", "winner",
            "customer service", "bank officer", "update your", "verify your", "investment", "استثمار", "مضمون", "ارباح",
            "أرباح", "double", "دبل", "bitcoin", "بيتكوين", "crypto", "كريبتو", "رسوم استلام", "شحن جايزة", "unlock");

    private ScamShield() {
    }

    public static String match(String note) {
        if (note == null || note.isBlank()) {
            return null;
        }
        String n = note.toLowerCase(Locale.ROOT);
        for (String w : WORDS) {
            if (n.contains(w)) {
                return w;
            }
        }
        return null;
    }

    public static void check(String note, boolean acknowledged) {
        String hit = match(note);
        if (hit != null && !acknowledged) {
            throw new ValidationException("SCAM_WARNING",
                    "This looks like a common scam (\"" + hit + "\"). Banks never ask you to transfer money for a prize, a "
                            + "data update or to 'customer service'. Only continue if you know this person.");
        }
    }
}

package com.ershein.coach;

import com.ershein.exception.ValidationException;
import com.ershein.model.SavingsGoal;
import com.ershein.util.BankClock;
import com.ershein.util.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * "أقدر أصرف ده؟": a fair, number-based answer to whether a spend fits this money month, worked out by code (not by
 * the AI) so it is the same every time. Three outcomes: fits (OK), fits on a condition (OK_IF) and doesn't fit
 * (NOT_OK). Money already spoken for by upcoming fixed bills is set aside first. Essential spending is never simply
 * refused: when it doesn't fit, the answer says where to take it from.
 */
public class VerdictService {

    public enum Outcome { OK, OK_IF, NOT_OK }

    public record Verdict(Outcome verdict, String what, BigDecimal amount, boolean essential, BigDecimal budget,
                          boolean budgetFromIncome, BigDecimal left, BigDecimal upcomingBills, BigDecimal free,
                          int daysLeft, BigDecimal perDayNow, BigDecimal perDayAfter, BigDecimal sharePercent,
                          String cutCategoryAr, String cutCategoryEn, BigDecimal cutAmount, String goalName,
                          Integer goalDelayDays, List<String> reasonsAr, List<String> reasonsEn) {
    }

    private static final BigDecimal MAX = new BigDecimal("1000000");

    private final CoachService coach;
    private final MoneyProfileService profile;
    private final Function<Long, List<SavingsGoal>> goals;

    public VerdictService(CoachService coach, MoneyProfileService profile, Function<Long, List<SavingsGoal>> goals) {
        this.coach = coach;
        this.profile = profile;
        this.goals = goals;
    }

    public Verdict check(long userId, BigDecimal amount, String categoryCode, Boolean essentialHint, String what) {
        if (amount == null || amount.signum() <= 0 || amount.compareTo(MAX) > 0) {
            throw new ValidationException("Enter the amount you want to spend.");
        }
        BigDecimal a = Money.of(amount);
        String label = what == null || what.isBlank() ? null : what.strip().replaceAll("[\\r\\n]+", " ");
        if (label != null && label.length() > 60) {
            label = label.substring(0, 60);
        }
        Category cat = categoryCode == null ? null
                : coach.categories(userId).stream().filter(c -> categoryCode.equals(c.code())).findFirst().orElse(null);
        boolean essential = essentialHint != null ? essentialHint : cat != null && cat.essential();

        CoachService.Overview o = coach.overview(userId, null);
        BigDecimal budget = o.budget();
        boolean fromIncome = false;
        if (budget == null) {
            Object income = profile.profile(userId).get("income");
            if (income instanceof BigDecimal inc) {
                budget = MoneyProfileService.suggestedBudget(inc);
                fromIncome = true;
            }
        }
        int days = Math.max(1, o.daysLeft());
        BigDecimal upcoming = profile.upcomingThisMonth(userId);
        List<String> ar = new ArrayList<>();
        List<String> en = new ArrayList<>();

        CoachService.CategoryTotal topWant = o.categories().stream().filter(t -> !t.category().essential()).findFirst().orElse(null);
        String cutAr = topWant == null ? null : topWant.category().nameAr();
        String cutEn = topWant == null ? null : topWant.category().nameEn();

        // Nearest active goal: how many days this amount would push it back if it came out of saving.
        String goalName = null;
        Integer delay = null;
        LocalDate today = BankClock.now().toLocalDate();
        for (SavingsGoal g : goals.apply(userId)) {
            if (!"ACTIVE".equals(String.valueOf(g.getStatus())) || g.getTargetDate() == null) {
                continue;
            }
            BigDecimal remaining = g.getTargetAmount().subtract(g.getSavedAmount());
            long daysToGo = ChronoUnit.DAYS.between(today, LocalDate.parse(g.getTargetDate()));
            if (remaining.signum() <= 0 || daysToGo <= 0) {
                continue;
            }
            BigDecimal perDay = remaining.divide(BigDecimal.valueOf(daysToGo), 4, RoundingMode.HALF_UP);
            if (perDay.signum() > 0) {
                goalName = g.getName();
                delay = a.divide(perDay, 0, RoundingMode.UP).intValue();
                break;
            }
        }

        if (budget == null) {
            ar.add("مفيش ميزانية للشهر ولا دخل متسجل، فمقدرش أحكم بالأرقام. حدد ميزانيتك الأول.");
            en.add("There's no budget or income yet, so there's nothing to measure this against. Set your budget first.");
            return new Verdict(Outcome.OK_IF, label, a, essential, null, false, null, upcoming, null, days, null, null, null,
                    cutAr, cutEn, null, goalName, delay, ar, en);
        }

        BigDecimal left = Money.of(budget.subtract(o.spent()));
        BigDecimal free = Money.of(left.subtract(upcoming));
        BigDecimal after = Money.of(free.subtract(a));
        BigDecimal perDayNow = perDay(free, days);
        BigDecimal perDayAfter = perDay(after, days);
        BigDecimal share = free.signum() > 0 ? a.multiply(BigDecimal.valueOf(100)).divide(free, 0, RoundingMode.HALF_UP) : null;
        BigDecimal cut = null;
        Outcome out;

        if (fromIncome) {
            ar.add("حسبت على ميزانية مقترحة من دخلك (" + egp(budget) + ") لأنك مش محدد ميزانية.");
            en.add("Measured against a budget suggested from your income (" + egpEn(budget) + "), since you haven't set one.");
        }
        if (upcoming.signum() > 0) {
            ar.add("فاضلك " + egp(left) + "، منهم " + egp(upcoming) + " محجوزين لفواتير جاية، يعني الحر " + egp(free) + ".");
            en.add("You have " + egpEn(left) + " left, " + egpEn(upcoming) + " of it held for upcoming bills, so " + egpEn(free) + " is free.");
        } else {
            ar.add("فاضلك " + egp(free) + " لـ " + days + " يوم.");
            en.add("You have " + egpEn(free) + " left for " + days + " days.");
        }

        if (after.signum() < 0) {
            BigDecimal over = after.negate();
            if (essential) {
                out = Outcome.OK_IF;
                cut = over;
                ar.add("ده أساسي، بس هيعدّي ميزانيتك بـ " + egp(over) + (cutAr != null ? "؛ غطيهم من " + cutAr + "." : "."));
                en.add("It's essential, but it puts you " + egpEn(over) + " over" + (cutEn != null ? "; cover it from " + cutEn + "." : "."));
            } else {
                out = Outcome.NOT_OK;
                ar.add("هيعدّي ميزانيتك بـ " + egp(over) + "، ومش من الأساسيات.");
                en.add("It puts you " + egpEn(over) + " over budget, and it isn't essential.");
            }
        } else {
            int s = share == null ? 100 : share.intValue();
            if (essential) {
                out = s <= 60 ? Outcome.OK : Outcome.OK_IF;
            } else {
                out = s <= 25 ? Outcome.OK : s <= 50 ? Outcome.OK_IF : Outcome.NOT_OK;
            }
            ar.add("هياخد " + s + "% من الفلوس الفاضية، ويومك ينزل من " + egp(perDayNow) + " لـ " + egp(perDayAfter) + ".");
            en.add("It takes " + s + "% of your free money; your daily spend drops from " + egpEn(perDayNow) + " to " + egpEn(perDayAfter) + ".");
            if (out == Outcome.OK_IF) {
                cut = topWant == null ? null : Money.of(a.divide(BigDecimal.valueOf(2), 0, RoundingMode.UP));
                if (cutAr != null) {
                    ar.add("ينفع لو التزمت بـ " + egp(perDayAfter) + " في اليوم وقللت " + cutAr + " بحوالي " + egp(cut) + ".");
                    en.add("It works if you keep to " + egpEn(perDayAfter) + " a day and cut " + cutEn + " by about " + egpEn(cut) + ".");
                } else {
                    ar.add("ينفع لو التزمت بـ " + egp(perDayAfter) + " في اليوم لآخر الشهر.");
                    en.add("It works if you keep to " + egpEn(perDayAfter) + " a day until month end.");
                }
            } else if (out == Outcome.NOT_OK) {
                ar.add("ده أكتر من نص الفاضل وهو مش أساسي. لو مستناش، أجّله لأول الشهر الجاي أو حوّش له.");
                en.add("That's over half of what's free and it isn't essential. If it can wait, push it to next month or save for it.");
            }
        }
        if (goalName != null && delay != null && delay > 0 && out != Outcome.OK) {
            ar.add("لو اتاخد من تحويشك، هدف «" + goalName + "» هيتأخر حوالي " + delay + " يوم.");
            en.add("If it came out of your savings, “" + goalName + "” would slip about " + delay + " days.");
        }
        return new Verdict(out, label, a, essential, Money.of(budget), fromIncome, left, upcoming, free, days, perDayNow,
                perDayAfter, share, cutAr, cutEn, cut, goalName, delay, ar, en);
    }

    /** Facts for the AI to word its answer from. */
    public static String forAi(Verdict v) {
        return "الحكم: " + switch (v.verdict()) {
            case OK -> "مناسب";
            case OK_IF -> "مناسب بشرط";
            case NOT_OK -> "مش مناسب";
        } + "\n" + String.join("\n", v.reasonsAr());
    }

    /** Free money for today: what's left after upcoming bills, spread over the days left. */
    public Map<String, Object> today(long userId) {
        CoachService.Overview o = coach.overview(userId, null);
        BigDecimal upcoming = profile.upcomingThisMonth(userId);
        int days = Math.max(1, o.daysLeft());
        if (o.budget() == null) {
            return Map.of("hasBudget", false, "upcomingBills", upcoming, "daysLeft", days, "month", o.month());
        }
        BigDecimal free = Money.of(o.left().subtract(upcoming));
        return Map.of("hasBudget", true, "upcomingBills", upcoming, "daysLeft", days, "free", free,
                "today", perDay(free, days), "month", o.month());
    }

    private static BigDecimal perDay(BigDecimal money, int days) {
        if (money.signum() <= 0) {
            return Money.ZERO;
        }
        return Money.of(money.divide(BigDecimal.valueOf(days), 0, RoundingMode.DOWN));
    }

    private static String egp(BigDecimal v) {
        return CoachMessages.egp(v);
    }

    private static String egpEn(BigDecimal v) {
        return "EGP " + v.setScale(0, RoundingMode.HALF_UP).toPlainString();
    }
}

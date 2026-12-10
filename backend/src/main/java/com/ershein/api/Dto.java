package com.ershein.api;

import com.ershein.fraud.RiskAssessment;
import com.ershein.fraud.RuleResult;
import com.ershein.model.Account;
import com.ershein.model.SavingsGoal;
import com.ershein.model.Transaction;
import com.ershein.model.User;

import java.math.BigDecimal;
import java.util.List;

/** JSON shapes sent to the web app. Kept separate from the models so internals (like password hashes) never leak. */
public final class Dto {

    private Dto() {
    }

    /** Set once at start-up: true when the account still waits for its person's own e-mail and phone. */
    static volatile java.util.function.LongPredicate claimCheck = id -> false;
    /** Set once at start-up: true while a new customer has not confirmed the mobile number on Telegram. */
    static volatile java.util.function.LongPredicate phoneCheck = id -> false;
    /** Set once at start-up: true when the customer went on without Telegram and the number is still unconfirmed. */
    static volatile java.util.function.LongPredicate phoneUnverified = id -> false;
    /** Set once at start-up: true when the customer has no transfer PIN yet. */
    static volatile java.util.function.LongPredicate pinMissing = id -> false;

    public record UserDto(long id, String fullName, String username, String email, String phone, String role,
                          boolean mustChangePassword, boolean completeProfile, boolean phoneCheck,
                          boolean phoneUnverified, boolean needsPin) {
        static UserDto of(User u) {
            boolean claim = claimCheck.test(u.getId());
            boolean customer = !u.isAdmin();
            // phoneCheck: a new customer still has to confirm the mobile number on Telegram (this also links the bot).
            // needsPin: a customer chooses their own transfer PIN right after the first login; nobody is given one.
            return new UserDto(u.getId(), u.getFullName(), u.getUsername(), claim ? "" : u.getEmail(), claim ? "" : u.getPhone(),
                    u.getRole().name(), u.isMustChangePassword(), claim, !claim && customer && Dto.phoneCheck.test(u.getId()),
                    !claim && customer && Dto.phoneUnverified.test(u.getId()), !claim && customer && Dto.pinMissing.test(u.getId()));
        }
    }

    public record AccountDto(long id, String accountNumber, String maskedNumber, String type, BigDecimal balance,
                             BigDecimal holdAmount, BigDecimal availableBalance, BigDecimal overdraftLimit,
                             String status, long openedAt) {
        static AccountDto of(Account a) {
            return new AccountDto(a.getId(), a.getAccountNumber(), a.getMaskedNumber(), a.getType().name(),
                    a.getBalance(), a.getHoldAmount(), a.getAvailableBalance(), a.getOverdraftLimit(),
                    a.getStatus().name(), a.getOpenedAt());
        }
    }

    public record TransactionDto(long id, String reference, String type, String status, BigDecimal amount,
                                 BigDecimal fee, String note, long createdAt, Long completedAt) {
        static TransactionDto of(Transaction t) {
            return new TransactionDto(t.getId(), t.getReference(), t.getType().name(), t.getStatus().name(),
                    t.getAmount(), t.getFee(), t.getNote(), t.getCreatedAt(), t.getCompletedAt());
        }
    }

    public record RiskDto(int score, String level, String decision, List<RuleResult> reasons) {
        static RiskDto of(RiskAssessment r) {
            return new RiskDto(r.score(), r.level(), r.decision().name(), r.triggered());
        }
    }

    public record TransactionResultDto(TransactionDto transaction, RiskDto risk, String message) {
    }

    public record GoalDto(long id, long accountId, String name, BigDecimal targetAmount, BigDecimal savedAmount,
                          String targetDate, String status, int progress) {
        static GoalDto of(SavingsGoal g) {
            return new GoalDto(g.getId(), g.getAccountId(), g.getName(), g.getTargetAmount(), g.getSavedAmount(),
                    g.getTargetDate(), g.getStatus().name(), g.getProgressPercent());
        }
    }
}

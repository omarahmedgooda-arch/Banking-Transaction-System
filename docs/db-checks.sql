-- Ershein · Database tests (Status 404)
-- Open ershein.db in "DB Browser for SQLite" → Execute SQL → paste ONE query → Run.
-- Every query below should return the EXPECTED result written above it. Anything else = a bug.

-- [OAH-DB-01] Passwords are never stored in plain text (PBKDF2 hash + salt).  EXPECTED: 0 rows
SELECT username FROM users WHERE length(password_hash) < 40 OR salt IS NULL OR salt = '';

-- [OAH-DB-02] Remembered devices are stored hashed (64 hex chars), never the raw token.  EXPECTED: 0 rows
SELECT id FROM trusted_devices WHERE length(token_hash) <> 64;

-- [YOU-DB-01] One e-mail = one account, one phone = one account.  EXPECTED: 0 rows
SELECT lower(email) AS e, count(*) FROM users GROUP BY e HAVING count(*) > 1
UNION ALL SELECT phone, count(*) FROM users GROUP BY phone HAVING count(*) > 1;

-- [YOU-DB-02] New customers wait for the e-mail code before they count as verified.  EXPECTED: verified is 0 or 1 only
SELECT verified, count(*) FROM email_checks GROUP BY verified;

-- [OMO-DB-01] No account balance below its allowed minimum (savings never negative).  EXPECTED: 0 rows
SELECT account_number, type, balance FROM accounts WHERE type = 'SAVINGS' AND CAST(balance AS REAL) < 0;

-- [OMO-DB-02] Card numbers are never stored: only the last 4 digits.  EXPECTED: 0 rows
SELECT id FROM cash_requests WHERE card_last4 IS NOT NULL AND length(card_last4) <> 4;

-- [OMO-DB-03] Every completed cash/card/ATM request points to its transaction.  EXPECTED: 0 rows
SELECT reference FROM cash_requests WHERE status = 'DONE' AND transaction_id IS NULL;

-- [OMO-DB-04] Held money = waiting ATM codes + transfers waiting for a code/review.  EXPECTED: 0 rows
SELECT a.account_number, a.hold_amount,
  IFNULL((SELECT SUM(CAST(amount AS REAL)) FROM cash_requests c WHERE c.account_id = a.id AND c.kind = 'ATM_WITHDRAW' AND c.status = 'PENDING'), 0)
  + IFNULL((SELECT SUM(CAST(amount AS REAL) + CAST(fee AS REAL)) FROM transactions t WHERE t.from_account_id = a.id AND t.status IN ('PENDING_OTP', 'PENDING_REVIEW')), 0) AS expected
FROM accounts a
WHERE ABS(CAST(a.hold_amount AS REAL) - expected) > 0.001;

-- [HAN-DB-01] Transfer PINs are hashed with a salt (never 6 plain digits).  EXPECTED: 0 rows
SELECT user_id FROM user_pins WHERE pin_hash GLOB '[0-9][0-9][0-9][0-9][0-9][0-9]' OR length(salt) < 16;

-- [HAN-DB-02] Every transaction reference is unique.  EXPECTED: 0 rows
SELECT reference, count(*) FROM transactions GROUP BY reference HAVING count(*) > 1;

-- [HAN-DB-03] Every transfer to another person charged the EGP 2 fee; own-account moves are free.  EXPECTED: 0 rows
SELECT t.reference, t.fee FROM transactions t
JOIN accounts f ON f.id = t.from_account_id JOIN accounts r ON r.id = t.to_account_id
WHERE t.type = 'TRANSFER' AND t.status = 'COMPLETED'
  AND ((f.user_id <> r.user_id AND CAST(t.fee AS REAL) <> 2) OR (f.user_id = r.user_id AND CAST(t.fee AS REAL) <> 0));

-- [HAN-DB-04] OTP codes are stored hashed (64 hex), never the code.  EXPECTED: 0 rows
SELECT transaction_id FROM otp_codes WHERE length(code_hash) <> 64;

-- [ASM-DB-01] A goal's saved amount never goes above its target or below zero.  EXPECTED: 0 rows
SELECT name, saved_amount, target_amount FROM savings_goals
WHERE CAST(saved_amount AS REAL) < 0 OR CAST(saved_amount AS REAL) > CAST(target_amount AS REAL);

-- [ASM-DB-02] Debts never grow (no interest): paid is between 0 and the amount; settled = fully paid.  EXPECTED: 0 rows
SELECT id, person, amount, paid, status FROM debts
WHERE CAST(paid AS REAL) < 0 OR CAST(paid AS REAL) > CAST(amount AS REAL)
   OR (status = 'SETTLED' AND CAST(paid AS REAL) <> CAST(amount AS REAL));

-- [ASM-DB-03] A gam'eya turn is inside 1..members.  EXPECTED: 0 rows
SELECT id, name, members, my_turn FROM gameyas WHERE my_turn < 1 OR my_turn > members;

-- [SHA-DB-01] The audit log is a hash chain: each row points to the previous row's hash.  EXPECTED: 0 rows
SELECT a.id FROM audit_log a JOIN audit_log p ON p.id = (SELECT MAX(id) FROM audit_log WHERE id < a.id)
WHERE a.previous_hash <> p.hash;

-- [SHA-DB-02] Every held transfer has a Fraud Guard record with score 60+.  EXPECTED: 0 rows
SELECT t.reference FROM transactions t LEFT JOIN fraud_events f ON f.transaction_id = t.id
WHERE t.status = 'PENDING_REVIEW' AND (f.id IS NULL OR f.score < 60);

-- [SHA-DB-03] A cash deposit is only DONE after a teller confirmed it (done_by = officer username).  EXPECTED: 0 rows
SELECT reference FROM cash_requests WHERE kind = 'CASH_DEPOSIT' AND status = 'DONE' AND (done_by IS NULL OR done_by = '');

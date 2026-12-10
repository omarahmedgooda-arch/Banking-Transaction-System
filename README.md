<p align="center">
  <img src="frontend/public/ershein-logo.png" alt="Ershein قِرشين" width="260">
</p>

<h3 align="center">صوت ضميرك في فلوسك</h3>
<p align="center">A personal-finance coach for Egyptian employees and families, with a bank, a virtual card and a Fraud Guard built in.</p>

<p align="center">
  <img alt="Java 21" src="https://img.shields.io/badge/Java-21-123B5E?logo=openjdk&logoColor=white">
  <img alt="React 18" src="https://img.shields.io/badge/React-18-123B5E?logo=react&logoColor=white">
  <img alt="SQLite" src="https://img.shields.io/badge/SQLite-ACID-123B5E?logo=sqlite&logoColor=white">
  <img alt="AI" src="https://img.shields.io/badge/AI-Gemini%20·%20Gemma%20·%20Groq-3AA6E0">
  <img alt="No interest" src="https://img.shields.io/badge/riba-0%25-1F7A55">
  <img alt="License MIT" src="https://img.shields.io/badge/license-MIT-5E6577">
</p>

<p align="center"><b>Live:</b> <a href="https://ershein-production.up.railway.app">ershein-production.up.railway.app</a> · <b>Android:</b> <a href="https://github.com/omarahmedgooda-arch/Ershein-Banking-Transaction-System-and-Money-Coach/releases/download/android-latest/ershein.apk">ershein.apk</a></p>

<p align="center">
  <img src="docs/screenshots/home.jpg" width="180" alt="Home, balance hidden">
  <img src="docs/screenshots/card.jpg" width="180" alt="Ershein card">
  <img src="docs/screenshots/life.jpg" width="180" alt="Gam'eya and debts">
  <img src="docs/screenshots/dark-home.jpg" width="180" alt="Dark mode">
</p>

---

## Why Ershein

Most people don't know where their salary goes until it's gone. **Ershein (قِرشين)** keeps count with you:
you log what you spend in seconds, it shows where the money went and what kind of spender you are, and it tells you,
in Egyptian Arabic, when to slow down. It also fits how Egyptians really handle money: the **gam'eya**, money lent to friends,
splitting the bill, payday, Ramadan and the school season.

No loans, no interest-bearing accounts, no "buy now, pay later". When you want something, Ershein gives you a saving plan instead.

## Features

### Coach
- **Say it or type it:** "200 fuel and 50 bread for the house" becomes two expenses to review and save. Also by hand, from a **bank SMS**, or from a **receipt photo** read by AI.
- **Can I spend this?** A fair answer worked out from your own numbers (fits / fits on a condition / doesn't fit): what's left, bills still to come, the days to go and the delay to your goal. The AI only words it; it never decides it.
- **Free to spend today** on the home screen, after setting aside the bills still to come.
- **First-run questions** (who you spend on, income, payday, fixed bills, goal) and a suggested budget. Your **money month runs from payday to payday**.
- **Fixed bills** (rent, internet, school…) log themselves on their day, with a reminder the day before.
- **Budget** with alerts at 75%, 90% and 100%, and a **flexible top-up** when it runs low: from a goal, from savings, or from somewhere else, all recorded.
- **Insights:** essential vs not, weekly bars, your **money personality**, this month vs last.
- **My monthly plan:** type your income and get where to cut and by how much, as a PDF.
- **Ask Ershein:** an AI coach that knows your spending, commitments and goals, answers in Egyptian Arabic, and builds **real plans** (monthly amount, what to cut, a date) that you apply with one tap. It never moves money.
- **Goals**, **payday auto-save**, **Egyptian seasons**, and a **zakat** calculator.
- **Reminders through the day** in the app, as push notifications and on **Telegram**: gam'eya instalments, debts, "did you log today?", budget alerts and a Friday summary. Quiet hours 23:00–08:00.

### Family
- **The house:** family members join with a code or a WhatsApp link. For each expense you choose "for the house" or personal; personal stays private.
- See who spent what, a **house budget**, where the money went, and **one shopping list** for everyone.

### Life
- **Gam'eya:** monthly instalment, your turn, what you pay and when you collect.
- **Debts:** what you owe and what you are owed, with due dates.
- **Split the bill** between friends.

### Bank
- Savings accounts (no interest) and current accounts; transfers by account number or username, with a recipient name check.
- **Transfer PIN** that each customer chooses right after the first login (nobody is given one), or **Face ID / fingerprint**; balances stay **hidden** until you confirm, then show for 30 seconds.
- **Scam shield:** warns before a transfer that looks like a known scam.
- **Money in and out like a real bank:** cash at the branch confirmed by a teller, card top-up with 3-D Secure, and a **cardless ATM code**.
- **Ershein card:** a virtual debit card with hidden numbers, freeze, monthly limit, online switch and replace, and a demo shop that charges it with a 3-D Secure code. Card payments land in your expenses.
- **Fraud Guard** on every outgoing operation; held transfers wait for an officer.
- Receipts shared as images, statements as PDF or CSV.

### Security
- E-mail verification at sign-up, a robot check (Cloudflare Turnstile) and no duplicate e-mail or phone.
- Remembered devices; a new device needs a second step: e-mail code, Telegram code, an authenticator app (TOTP) or a passkey (Face ID, fingerprint, Windows Hello).
- Codes always go **outside the app** (e-mail, Telegram, SMS inbox). Telegram also verifies the phone number with its *Share my number* button.
  A customer without Telegram can skip it and use the app: the number stays **unconfirmed** (a reminder shows on Home and in Security) and can't be used for the cardless ATM until it is confirmed.
- PBKDF2 passwords, short sessions, rate limits that trust only the proxy's address, a tamper-evident audit log.

### Bank officer console
- **Live alerts** (bell, sound, Telegram): large transfers, held transfers, locked users, many wrong passwords, card declines, waiting reviews and cash deposits.
- Charts for the last 14 days, review queue, customer search, and controls: lock, freeze, reset PIN, sign out everywhere, forget devices, freeze or close the card, message one customer or everyone.
- Tunable fraud rules, tamper-evident audit log with *Verify integrity*.

### Everywhere
Arabic (right-to-left) and English · petrol light and dark themes · phone, tablet and desktop · installable (PWA) and an Android app.

<p align="center">
  <img src="docs/screenshots/insights.jpg" width="180" alt="Expenses">
  <img src="docs/screenshots/plan.jpg" width="180" alt="Monthly plan">
  <img src="docs/screenshots/dark-card.jpg" width="180" alt="Card, dark">
</p>
<p align="center"><img src="docs/screenshots/admin.jpg" width="780" alt="Officer console"></p>

## Android app

[Download ershein.apk](https://github.com/omarahmedgooda-arch/Ershein-Banking-Transaction-System-and-Money-Coach/releases/download/android-latest/ershein.apk), open it on the phone and allow installing from this source.
The app opens the live site in a native shell (Capacitor), so it updates with every deploy, and adds bank-SMS reading (read-only, with permission) and phone reminders.
Every push to `main` that touches `frontend/` rebuilds the APK on GitHub Actions and replaces the `android-latest` release.

## Run it

You only need **Java 21** ([adoptium.net](https://adoptium.net)).

- **Windows:** double-click `run.bat`
- **macOS / Linux:** `./run.sh`
- **Or:** `java -jar release/ershein.jar`

Then open **http://localhost:7070** and register your own account.

**No passwords or team accounts are in this repository.** On the first start the app writes random starting passwords and a PIN
to `ershein-local.properties` next to the database (ignored by git). Seeded users are created only from a private list:
`ERSHEIN_QA_USERS` on a server, or `ershein-qa-users.json` next to the database on a laptop. The team keeps both privately.

## Configuration

| Variable | |
|---|---|
| `PORT` | Port (default `7070`) |
| `ERSHEIN_DB` | Database file (default `jdbc:sqlite:ershein.db`) |
| `ERSHEIN_DEMO_DATA` | Create the seeded users from the private list (`true`) |
| `ERSHEIN_QA_USERS` | The private list of seeded users (JSON) |
| `ERSHEIN_ADMIN_PASSWORD` · `ERSHEIN_TEAM_PASSWORD` · `ERSHEIN_DEMO_PIN` | Starting password for officers, for seeded customers, and their PIN |
| `MAIL_SCRIPT_URL` · `MAIL_SCRIPT_SECRET` | E-mail through a Google Apps Script web app (`docs/ershein-mail.gs`) |
| `BREVO_API_KEY` · `MAIL_FROM` | E-mail through Brevo instead |
| `TELEGRAM_BOT_TOKEN` | The Telegram bot for codes, alerts and reminders |
| `TURNSTILE_SITE_KEY` · `TURNSTILE_SECRET` | Cloudflare Turnstile robot check |
| `GEMINI_API_KEY` · `GROQ_API_KEY` · `AI_EXTRA_PROVIDERS` | AI, see below |
| `ERSHEIN_ALLOWED_ORIGIN` | Frontend URL when hosted separately |

## Hosting

The web app is inside the jar, so one container serves everything (`Dockerfile`).
On **Railway**: deploy from this repository, attach a volume at `/data`, set the variables above in **Variables**, and generate a domain on port `8080`.
`/api/health` answers `{"status":"ok"}`. Without the GitHub app installed, new commits deploy from **Settings → Check for updates**.

## AI (optional)

The app works without AI: the chat falls back to built-in replies and receipts are typed by hand.
To turn it on, set one or both keys before starting the server. Both are free and need no card.

```bash
GEMINI_API_KEY=...   # https://aistudio.google.com/apikey
GROQ_API_KEY=...     # https://console.groq.com/keys
```

Ershein tries each model in turn until one answers:

| Order | Model | Free requests / day |
|---|---|---|
| 1 | Gemini 3.5 Flash Lite | 500 |
| 2 | Gemini 3.1 Flash Lite | 500 |
| 3 | Gemma 4 31B (same Google key) | 14,400 |
| 4 | Gemma 4 26B (same Google key) | 14,400 |
| 5 | Groq · Qwen 3.8 27B | 1,000 |
| 6+ | any OpenAI-compatible provider you add | — |

```bash
AI_EXTRA_PROVIDERS="zai|https://api.z.ai/api/paas/v4|glm-4.7-flash|ZAI_API_KEY|false"
# name | base URL | model | env var holding the key | reads images; separate several with ;
```

**Privacy and safety.** Prompts carry totals per category, the budget, goals, gam'eyas and debts (with the names the customer typed for them), never account numbers, card numbers, notes or merchants.
The model can only propose actions from a fixed list; the server drops anything else (such as a transfer), checks every amount,
and nothing runs until the customer taps *confirm*. Limits: 40 messages and 15 receipts per customer per day.

## The Fraud Guard

Before money leaves an account, six rules score the risk:

| Rule | Fires when | Points |
|---|---|---|
| R1 | Amount ≥ 5× the customer's 30-day average (needs 3+ past transfers) | 30 |
| R2 | 3 or more outgoing transactions within 2 minutes | 30 |
| R3 | First transfer to an account, amount ≥ EGP 5,000 | 30 |
| R4 | Between 00:00 and 05:00, amount ≥ EGP 2,000 | 20 |
| R5 | Amount ≥ 90% of the account balance | 20 |
| R6 | Amount ≥ 80% of what is left of today's limit | 10 |

| Score | What happens |
|---|---|
| 0 – 29 | Goes through |
| 30 – 59 | The customer confirms with a one-time code |
| 60+ | Held until a bank officer approves or rejects it |

Each rule is one class implementing `FraudRule` (Strategy pattern), so a new rule is one new class.

## Architecture

```
frontend/  React 18 + Vite  ──HTTP/JSON──►  backend/  Java 21
                                              ├── web/        tiny HTTP server + JSON (JDK only, no framework)
                                              ├── api/        REST routes, one call into the core each
                                              ├── coach/      expenses, budgets, insights, mood, SMS parser, AI
                                              ├── service/    accounts, transfers, goals, admin, audit
                                              ├── fraud/      FraudEngine + 6 rules
                                              ├── model/      Account → SavingsAccount / CurrentAccount, Transaction, …
                                              ├── dao/        JDBC + prepared statements
                                              ├── security/   PBKDF2, sessions, rate limiting
                                              ├── exception/  InsufficientFunds, InvalidAmount, AccountFrozen, …
                                              └── db/         SQLite, ACID transactions
```

- **Pure Java.** The server, routing, JSON, PDF writer and AI clients sit on the JDK. The only library is the SQLite JDBC driver.
- **OOP:** inheritance and polymorphism (`Account`), Factory (`AccountFactory`), Strategy (`FraudRule`), Singleton (`Database`), a custom exception hierarchy (`BankException`).
- **Money** is always `BigDecimal` with 2 decimals, never `double`.
- **Security:** PBKDF2 hashing, random session tokens with a 5-minute idle timeout, login rate limiting and lockout, prepared statements, ownership checks on every record, strict security headers.

## Develop

Requirements: Java 21, Maven, Node 18+.

```bash
cd backend && mvn test && mvn package     # tests and backend/target/ershein.jar
cd frontend && npm install && npm run dev # http://localhost:5173, proxies /api to :7070
npm run build                             # builds the web app into the Java project
```

## Testing

**282 test cases, all run, all passing. 31 defects, all fixed and closed.** Everything is tracked in Jira (project ERS): every case has steps, test data, expected and actual result, and every defect links to the case that found it.

| Type | Cases | Tool |
| --- | --- | --- |
| Manual | 135 | Written from the SRS with ISTQB techniques (equivalence partitioning, boundary values, decision tables, state transitions, error guessing) |
| Automation | 39 | Selenium + TestNG + Extent Reports, page objects, one package per member (`automation/`) |
| API | 52 | Postman collection with 146 assertions, run with Newman (`api-tests/`, `docs/Ershein.postman_collection.json`) |
| Database | 24 | SQL checks on SQLite after each action (`docs/db-checks.sql`) |
| Penetration | 17 | OWASP Top 10 on a local copy only |
| AI quality | 15 | Made-up numbers, data leaks, prompt injection, interest advice |
| **Total** | **282** | |

Each automation and API case carries the ID of the manual case it mirrors (`AUTO-ACC-05` ↔ `TC-ACC-05`), and every case traces to one of the 72 SRS requirements.

Defects: 20 found by the test cycle (1 critical, 2 high, 8 medium, 9 low) and 11 found during development (ERS-663 to ERS-673).

Unit tests: `backend/src/test` (JUnit, 47 tests) cover accounts, every fraud rule, OTP, holds, lockout, ownership, audit tampering, goals, JSON, the PDF statement, sessions, the SMS parser and the coach.

Test accounts come from `-D` flags, a private `automation/qa.properties` or a private Postman environment. No passwords are in this repository.

## Team

**Status 404** · DEPI (Digital Egypt Pioneers Initiative), Software Testing track. Each member owns one module end to end: writes its cases, reviews a teammate's, runs them, automates them and raises the defects.

| Member | Role | Module | Manual | Auto | API | DB | Pentest | AI | Total | Defects found |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Omar Ahmed | Team lead, developer | Registration, login, PIN, OWASP pentest | 33 | 10 | 12 | 4 | 17 | — | 76 | ERS-647, ERS-648, ERS-649, ERS-654, ERS-655, ERS-656, ERS-657, ERS-658, ERS-675 |
| Omar Mostafa | Tester | Accounts, transfers, Fraud Guard | 29 | 9 | 12 | 5 | — | — | 55 | ERS-659 |
| Mohamed Shaaban | Tester | Card, shop, officer console, AI quality | 21 | 7 | 10 | 3 | — | 15 | 56 | ERS-660, ERS-661, ERS-688, ERS-691 |
| Asmaa Abo Bakr | Tester | Coach: expenses, budget, goals | 17 | 6 | 8 | 7 | — | — | 38 | ERS-662 |
| Mohamed Hany | Tester | Life: gam'eyas, debts, splits, notifications, Telegram | 15 | 4 | 6 | 3 | — | — | 28 | ERS-687 |
| Youel Ayman | Tester | AI assistant, profile | 20 | 3 | 4 | 2 | — | — | 29 | ERS-686, ERS-688, ERS-689, ERS-690, ERS-691, ERS-692 |
| **Total** | | | **135** | **39** | **52** | **24** | **17** | **15** | **282** | **20** |

## License

[MIT](LICENSE) © 2026 Omar Ahmed and the Ershein team.

<sub>Ershein is an educational project. No real money, cards, SMS or bank connections. The Ershein card is not a Visa or Mastercard.</sub>

## Documents

Proposal, BRD, SRS (English and Arabic), project plan and work split, user manual, diagrams, test plans, test cases, the Jira export, the test summary, automation and API reports, slides and the promo video are in [`docs/`](docs/README.md).

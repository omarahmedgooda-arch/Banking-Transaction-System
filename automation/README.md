# Ershein UI automation (Status 404)

Same structure as the course project: **Selenium Java + TestNG + ExtentReports**, Page Object Model.

```
src/main/java/pages/     BasePage (myClick, type, getText, isDisplayed...) + one class per screen
src/main/java/utils/     Config (-D flags), Api + Setup (test data through the REST API), TestData
src/test/java/tests/     BaseTest (Extent report, Chrome per test) + one package per team member
src/test/resources/testng.xml   one <test> per member
```

39 tests, each one automates a manual test case (AUTO-XXX-NN → TC-XXX-NN, same keys as in Jira).
Every member has a README.md (Arabic) inside their package with their tests and how to run them.

| Member | Package | Tests | Modules |
|---|---|---|---|
| Omar Ahmed | `tests.omarahmed` | AUTO-AUTH-01..10 | Sign-up, login lock, new device, profile completion, PIN |
| Omar Mostafa | `tests.omarmostafa` | AUTO-ACC-01..09 | Accounts, transfers, daily limit, Fraud Guard one-time code |
| Mohamed Shaaban | `tests.mohamedshaaban` | AUTO-CARD-01..07 | Card, shop payment, officer console (lock, approve, reject) |
| Asmaa | `tests.asmaa` | AUTO-COACH-01..06 | Expenses, budget, low budget alert, goals |
| Mohamed Hany | `tests.mohamedhany` | AUTO-LIFE-01..04 | Gam'eya, debts |
| Youel | `tests.youel` | AUTO-AI-01..03 | Chat without AI, profile and security, language and theme |

## Run (on your laptop)

1. Double-click **run-for-automation.bat** in the project root. It starts Ershein on http://localhost:7070
   in test mode with a fresh test database every time.
2. In IntelliJ open the `automation` folder as a Maven project, then right-click `testng.xml` → Run
   (or one class / one method from its green arrow).
3. Open **reports/ErsheinReport.html**: PASS / FAIL per test, author = team member, screenshot on every FAIL.

Passwords are never typed or committed: the tests read them from `ershein-local.properties`, the file the app
makes on your laptop next to `ershein-test.db`. `automation/qa.properties` can override them (it is gitignored).

Test mode (`ERSHEIN_TEST_MODE=true`) only exists on your laptop: it shows the e-mail code on screen
(no real e-mail is sent) and relaxes the login rate limit so the whole suite can run. Never on the live site.

Optional flags: `-DbaseUrl=http://localhost:7070 -Dheadless=true -DchromeArgs=--no-sandbox`.

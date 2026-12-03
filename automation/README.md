# Ershak UI automation (Status 404)

Same structure as the course project: **Selenium Java + TestNG + ExtentReports**, Page Object Model.

```
src/main/java/pages/     BasePage (myClick, type, getText, isDisplayed, selectByText...) + one class per screen
src/main/java/utils/     Config (-D flags), Api (fast test data through the REST API), TestData
src/test/java/tests/     BaseTest (Extent report, Chrome per test) + one package per team member
src/test/resources/testng.xml   one <test> per member and module
```

| Member | Package | Modules |
|---|---|---|
| Omar Ahmed | `tests.omarahmed` | Login, new device, password, settings, tour |
| Youel | `tests.youel` | Registration (e-mail code), quick add, expenses, home |
| Asmaa | `tests.asmaa` | Budget, goals, plan, zakat, gam'eya, debts, bill split |
| Omar Mostafa | `tests.omarmostafa` | Accounts, cash deposit, card top-up, cardless ATM, receipt |
| Mohamed Hany | `tests.mohamedhany` | Transfer + PIN, username transfer, scam shield, OTP, hold |
| Mohamed Shaaban | `tests.mohamedshaaban` | Officer: reviews, freeze, reset PIN, audit, cash desk |

## Run (on your laptop)

1. Double-click **run-for-automation.bat** (starts Ershak on http://localhost:7070 in test mode).
2. In IntelliJ: right-click `testng.xml` → Run. Or double-click **run-automation.bat** (`mvn test`).
3. Open **reports/ErshakReport.html**: PASS / FAIL per test, author = team member, screenshot on every FAIL.

Test mode (`ERSHAK_TEST_MODE=true`) only exists on your laptop: it shows the e-mail code on screen
(no real e-mail is sent) and relaxes the login rate limit so the whole suite can run. Never on the live site.

## Known FAILs (real bugs found by automation)
- `BudgetAndGoalsTest.verifyBudgetButtonText`: the budget page's button says "Save expense".
- `PlanAndZakatTest.verifyZakatBelowNisab`: the zakat page stays in Arabic when the app is in English.

# Ershak automation (Selenium + Java + TestNG)

Starter project for team Status 404. It already has the base test, page objects, an API helper (including reading the OTP from the phone inbox) and a read-only database helper, plus a few example tests. Each member adds their own test classes from the "Automation plan" in their test-case file.

## Run

1. Start the app locally: double-click `run.bat` in the repo root (keep the window open).
2. Open this `automation` folder in IntelliJ IDEA as a Maven project (needs Java 21 + Chrome).
3. Run `src/test/resources/testng.xml`, or from a terminal:

```
mvn test
mvn test -Dheadless=true
mvn test -Ddb=../ershak.db
```

## Rules

- Run against the local app. On the live site only `auto.customer` / `auto.officer`, once, never in a loop.
- Every test creates its own fresh user (`Api.registerCustomer`) so no teammate's account is touched or locked.
- Explicit waits only (`BasePage`), no `Thread.sleep`.
- The browser starts in English with the welcome tour skipped, so texts are stable.
- Wait 2 minutes between outgoing operations from the same account, or the Fraud Guard asks for an OTP. Use `Api.latestOtp(token)` when it does.
- Database checks (`Db`) are read-only and local only.

## Structure

```
base/BaseTest.java        opens Chrome, sets English, closes after each test
pages/                    one class per screen (LoginPage, RegisterPage, QuickAddPage …)
utils/Api.java            REST helper: register, login, open account, latest OTP
utils/Db.java             read-only SQL on ershak.db
utils/TestData.java       unique usernames, emails, mobiles
tests/                    test classes (add yours here, one per area)
```

## الملخص بالعربي

- شغّل `run.bat` الأول، وبعدين افتح فولدر `automation` في IntelliJ وشغّل `testng.xml`.
- كل واحد يضيف كلاسات التست بتاعته في `tests`، والصفحات اللي محتاجها في `pages`، ويضيف اسمه في `testng.xml`.
- كل تست بيعمل يوزر جديد لوحده، فمحدش هيقفل حساب حد.

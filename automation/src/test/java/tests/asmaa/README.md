# أوتوميشن Asmaa

الجزء بتاعك: المصاريف، الميزانية، الأهداف. كل التستات هنا Selenium + TestNG بنفس طريقة الدكتور (Page Object، BasePage، BaseTest، ExtentReports).

## التستات بتاعتك

| AUTO | بيغطي | الكلاس → الميثود | بيعمل إيه |
|---|---|---|---|
| AUTO-COACH-01 | TC-COACH-01 | `ExpensesTest` → `verifyCustomerCanAddExpense` | يضيف مصروف 120 من Add expense ويتأكد إنه في القايمة والمجموع 120 |
| AUTO-COACH-02 | TC-COACH-02 | `ExpensesTest` → `verifyAllowedExpenseAmounts` | 0 و -5 و 1,000,001 يترفضوا، و 1,000,000 و 0.01 يتقبلوا |
| AUTO-COACH-03 | TC-COACH-03 | `ExpensesTest` → `verifyExpenseCanBeEditedAndDeleted` | يفتح المصروف، يغير 120 لـ 150 (Save expense)، وبعدها Delete ثم Yes والمجموع يرجع 0 |
| AUTO-COACH-04 | TC-COACH-09 | `BudgetAndGoalsTest` → `verifyMonthlyBudgetCanBeSaved` | يحفظ ميزانية 8,000 ويتأكد إن كارت الميزانية في Home بيستخدمها |
| AUTO-COACH-05 | TC-COACH-11 | `BudgetAndGoalsTest` → `verifyLowBudgetAlert` | ميزانية 5,000 ومصاريف 4,700 (94%) تطلع إشعار "قرشين: فاضل 10% بس" |
| AUTO-COACH-06 | TC-COACH-14 | `BudgetAndGoalsTest` → `verifyMoneyCanBeAddedAndTakenFromGoal` | يضيف 500 للهدف ويرجع 200 للحساب: الهدف 300 والتوفير 4,700 |

## تشغلها إزاي

1. من فولدر المشروع الرئيسي افتح **run-for-automation.bat** وسيبه مفتوح (البرنامج بيشتغل على http://localhost:7070 بداتابيز تست جديدة).
2. في IntelliJ افتح فولدر `automation` كـ Maven project (أول مرة هياخد شوية وقت يحمّل الـ dependencies).
3. افتح الكلاس من `src/test/java/tests/asmaa/` واضغط السهم الأخضر جنب اسم الكلاس (كل التستات) أو جنب الميثود (تست واحد).
4. التقرير بيطلع في `automation/reports/ErsheinReport.html`، ولو تست وقع هتلاقي سكرين شوت جواه.

الباسوردات مش محتاج تكتبها: الأوتوميشن بيقراها لوحده من `ershein-local.properties` اللي البرنامج عمله على جهازك (الملف ده مش بيترفع على GitHub).

## ملاحظات

- AUTO-COACH-03: لما تفتح المصروف بيفتح على طول شاشة Edit، الزرار اسمه Save expense، والمسح Delete ثم Yes.
- AUTO-COACH-05: المصاريف بتتضاف من الـ API عشان التست يبقى سريع، والإشعار نفسه بيتشاف من شاشة Notifications.
- كل تست بيعمل يوزر جديد خاص بيه من الـ API (`Setup.customer`)، فالتستات مش بتعتمد على بعض وتشتغل بأي ترتيب.

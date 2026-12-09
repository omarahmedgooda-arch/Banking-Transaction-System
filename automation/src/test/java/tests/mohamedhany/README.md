# أوتوميشن Mohamed Hany

الجزء بتاعك: الجمعية والديون. كل التستات هنا Selenium + TestNG بنفس طريقة الدكتور (Page Object، BasePage، BaseTest، ExtentReports).

## التستات بتاعتك

| AUTO | بيغطي | الكلاس → الميثود | بيعمل إيه |
|---|---|---|---|
| AUTO-LIFE-01 | TC-LIFE-01 | `LifeTest` → `verifyCustomerCanAddGameya` | يضيف جمعية 1,000 × 10 ودوري 3: المجموع 10,000 وشهر القبض بعد شهرين |
| AUTO-LIFE-02 | TC-LIFE-02 | `LifeTest` → `verifyTurnCannotBeMoreThanMembers` | دوري 7 في جمعية 5 أعضاء يترفض بـ "Your turn must be between 1 and 5." ومفيش حاجة اتحفظت |
| AUTO-LIFE-03 | TC-LIFE-03 | `LifeTest` → `verifyGameyaCardShowsNextPaymentAndReceiveMonth` | كارت الجمعية بيبين القسط الجاي بكرة وشهر القبض والمجموع 10,000 |
| AUTO-LIFE-04 | TC-LIFE-04 | `LifeTest` → `verifyPartialDebtPayment` | دين 800، يدفع 300 من الـ prompt ويتأكد إن الباقي 500 |

## تشغلها إزاي

1. من فولدر المشروع الرئيسي افتح **run-for-automation.bat** وسيبه مفتوح (البرنامج بيشتغل على http://localhost:7070 بداتابيز تست جديدة).
2. في IntelliJ افتح فولدر `automation` كـ Maven project (أول مرة هياخد شوية وقت يحمّل الـ dependencies).
3. افتح الكلاس من `src/test/java/tests/mohamedhany/` واضغط السهم الأخضر جنب اسم الكلاس (كل التستات) أو جنب الميثود (تست واحد).
4. التقرير بيطلع في `automation/reports/ErsheinReport.html`، ولو تست وقع هتلاقي سكرين شوت جواه.

الباسوردات مش محتاج تكتبها: الأوتوميشن بيقراها لوحده من `ershein-local.properties` اللي البرنامج عمله على جهازك (الملف ده مش بيترفع على GitHub).

## ملاحظات

- AUTO-LIFE-04: دفع الدين بيفتح prompt بتاع المتصفح، والتست بيكتب فيه بـ Alert.sendKeys.
- المواعيد (القسط الجاي وشهر القبض) محسوبة من تاريخ النهارده، فالتست يشتغل في أي يوم.
- كل تست بيعمل يوزر جديد خاص بيه من الـ API (`Setup.customer`)، فالتستات مش بتعتمد على بعض وتشتغل بأي ترتيب.

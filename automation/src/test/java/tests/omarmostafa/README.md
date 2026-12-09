# أوتوميشن Omar Mostafa

الجزء بتاعك: الحسابات، التحويلات، Fraud Guard. كل التستات هنا Selenium + TestNG بنفس طريقة الدكتور (Page Object، BasePage، BaseTest، ExtentReports).

## التستات بتاعتك

| AUTO | بيغطي | الكلاس → الميثود | بيعمل إيه |
|---|---|---|---|
| AUTO-ACC-01 | TC-ACC-01 | `AccountsTest` → `verifyCustomerCanOpenSavingsAccount` | يفتح حساب توفير بـ 1,000 ويتأكد من النوع والرصيد |
| AUTO-ACC-02 | TC-ACC-02 | `AccountsTest` → `verifyOverdraftStopsAtMinus2000` | يحول 7,990 من 6,000 (الرصيد -1,992) وبعدها 50 تترفض بـ "Not enough balance. Available: EGP 8.00" |
| AUTO-ACC-03 | TC-ACC-08 | `AccountsTest` → `verifyFrozenAccountCannotSend` | حساب مجمد: الشاشة بتكتب Frozen و"Choose an account."، والسيرفر بيرفض بـ "is frozen"، والرصيد زي ما هو |
| AUTO-ACC-04 | TC-ACC-09 | `TransferTest` → `verifyTransferByUsernameShowsName` | التحويل بالـ username بيظهر "Demo C." قبل الإرسال والرصيد ينقص 102 |
| AUTO-ACC-05 | TC-ACC-10 | `TransferTest` → `verifyTransferByAccountNumber` | التحويل برقم الحساب بيظهر آخر 4 أرقام والمستلم ياخد 100 |
| AUTO-ACC-06 | TC-ACC-14 | `TransferTest` → `verifyDailyTransferLimit` | يخلي الحد اليومي 1,000، يحول 1,000 وبعدها 1 يترفض برسالة الحد اليومي، ويرجّع الحد 200,000 |
| AUTO-ACC-07 | TC-ACC-15 | `TransferTest` → `verifyFailedTransferChangesNoBalance` | تحويل 200 من 150 يترفض بـ "Not enough balance. Available: EGP 150.00" والرصيدين ثابتين |
| AUTO-ACC-08 | TC-ACC-22 | `FraudGuardTest` → `verifyCorrectCodeCompletesTransfer` | تالت تحويل سريع بيطلب كود، الكود الصح (من Phone messages) يكمل التحويل والمستلم ياخد 20 |
| AUTO-ACC-09 | TC-ACC-23 | `FraudGuardTest` → `verifyWrongCodeCancelsTransfer` | 3 أكواد غلط: 2 tries ثم 1 try ثم "Transfer cancelled". وكمان كود منتهي (بعد دقيقتين) يلغي التحويل. ومفيش فلوس اتخصمت |

## تشغلها إزاي

1. من فولدر المشروع الرئيسي افتح **run-for-automation.bat** وسيبه مفتوح (البرنامج بيشتغل على http://localhost:7070 بداتابيز تست جديدة).
2. في IntelliJ افتح فولدر `automation` كـ Maven project (أول مرة هياخد شوية وقت يحمّل الـ dependencies).
3. افتح الكلاس من `src/test/java/tests/omarmostafa/` واضغط السهم الأخضر جنب اسم الكلاس (كل التستات) أو جنب الميثود (تست واحد).
4. التقرير بيطلع في `automation/reports/ErsheinReport.html`، ولو تست وقع هتلاقي سكرين شوت جواه.

الباسوردات مش محتاج تكتبها: الأوتوميشن بيقراها لوحده من `ershein-local.properties` اللي البرنامج عمله على جهازك (الملف ده مش بيترفع على GitHub).

## ملاحظات

- AUTO-ACC-06 بيغير Daily transfer limit لـ 1,000 وبيرجعه 200,000 في الآخر. لو وقفت التست في النص رجّعه بإيدك من Fraud rules.
- AUTO-ACC-02: من 12 بالليل لـ 5 الصبح فيه قاعدة بتزود 20 نقطة خطر. التست بيوقفها وبيرجعها في الآخر عشان النتيجة تبقى واحدة في أي وقت. ولو Fraud Guard طلب كود التست بيجيبه من Phone messages.
- AUTO-ACC-03: الشاشة بتمنع الحساب المجمد من الأول ("Choose an account.")، فالتست بيتأكد كمان إن السيرفر نفسه بيرفض لو حد عدّى الشاشة.
- AUTO-ACC-09 بياخد حوالي دقيقتين ونص لأنه بيستنى الكود يخلص.
- كل تست بيعمل يوزر جديد خاص بيه من الـ API (`Setup.customer`)، فالتستات مش بتعتمد على بعض وتشتغل بأي ترتيب.

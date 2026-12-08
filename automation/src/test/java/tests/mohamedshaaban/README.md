# أوتوميشن Mohamed Shaaban

الجزء بتاعك: الكارت، الشوب، لوحة الأوفيسر. كل التستات هنا Selenium + TestNG بنفس طريقة الدكتور (Page Object، BasePage، BaseTest، ExtentReports).

## التستات بتاعتك

| AUTO | بيغطي | الكلاس → الميثود | بيعمل إيه |
|---|---|---|---|
| AUTO-CARD-01 | TC-CARD-02 | `CardTest` → `verifyCardDetailsOnlyAfterPin` | الرقم والـ CVV متخبيين، وبعد الـ PIN الرقم كامل بيبدأ بـ 981820 والـ CVV 3 أرقام |
| AUTO-CARD-02 | TC-CARD-04 | `CardTest` → `verifyFrozenCardIsDeclined` | الكارت المجمد يترفض بـ "Card frozen"، وبعد فك التجميد الدفع ينجح |
| AUTO-CARD-03 | TC-CARD-07 | `CardTest` → `verifyShopPaymentWithCorrectCode` | دفع 640 في الشوب بالكود، الرصيد 1,360 ومصروف Nile Hyper اتضاف |
| AUTO-CARD-04 | TC-CARD-12 | `OfficerTest` → `verifyCustomerCannotUseOfficerFunctions` | العميل مايفتحش /admin والـ API بيرجع 403 |
| AUTO-CARD-05 | TC-CARD-14 | `OfficerTest` → `verifyOfficerCanLockAndUnlock` | الأوفيسر يقفل الدخول (423) ويفتحه (200) |
| AUTO-CARD-06 | TC-CARD-17 | `OfficerTest` → `verifyOfficerCanApproveHeldTransfer` | تحويل 160,000 بيتوقف للمراجعة، الأوفيسر يوافق، المستلم ياخد الفلوس |
| AUTO-CARD-07 | TC-CARD-18 | `OfficerTest` → `verifyOfficerCanRejectHeldTransfer` | نفس التحويل المتوقف، الأوفيسر يرفض، الفلوس المحجوزة ترجع والمستلم مياخدش حاجة |

## تشغلها إزاي

1. من فولدر المشروع الرئيسي افتح **run-for-automation.bat** وسيبه مفتوح (البرنامج بيشتغل على http://localhost:7070 بداتابيز تست جديدة).
2. في IntelliJ افتح فولدر `automation` كـ Maven project (أول مرة هياخد شوية وقت يحمّل الـ dependencies).
3. افتح الكلاس من `src/test/java/tests/mohamedshaaban/` واضغط السهم الأخضر جنب اسم الكلاس (كل التستات) أو جنب الميثود (تست واحد).
4. التقرير بيطلع في `automation/reports/ErsheinReport.html`، ولو تست وقع هتلاقي سكرين شوت جواه.

الباسوردات مش محتاج تكتبها: الأوتوميشن بيقراها لوحده من `ershein-local.properties` اللي البرنامج عمله على جهازك (الملف ده مش بيترفع على GitHub).

## ملاحظات

- AUTO-CARD-06 و 07: تحويل 160,000 من 170,000 لمستلم جديد = 60 نقطة فيتوقف للمراجعة. قاعدة الليل بتتقفل أثناء التست وبترجع في الآخر.
- بيانات الكارت (الرقم والتاريخ والـ CVV) بتيجي من الـ API بعد الـ PIN، وكود الشوب من "Test mode" اللي على الشاشة.
- كل تست بيعمل يوزر جديد خاص بيه من الـ API (`Setup.customer`)، فالتستات مش بتعتمد على بعض وتشتغل بأي ترتيب.

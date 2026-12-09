# أوتوميشن Youel

الجزء بتاعك: الشات والبروفايل. كل التستات هنا Selenium + TestNG بنفس طريقة الدكتور (Page Object، BasePage، BaseTest، ExtentReports).

## التستات بتاعتك

| AUTO | بيغطي | الكلاس → الميثود | بيعمل إيه |
|---|---|---|---|
| AUTO-AI-01 | TC-AI-06 | `ProfileAndChatTest` → `verifyChatAnswersWithoutAi` | الشات بيرد برد جاهز لما الـ AI مش شغال (الكوبي اللوكال) |
| AUTO-AI-02 | TC-AI-08 | `ProfileAndChatTest` → `verifyProfileAndLoginSecurity` | البروفايل بيظهر الـ username والحساب والـ PIN Set، وصفحة الأمان فيها totp و devices و passkeys |
| AUTO-AI-03 | TC-AI-09 | `ProfileAndChatTest` → `verifyLanguageAndThemeAreRemembered` | يغير اللغة لعربي (rtl) ويرجع English و Dark، وبعد الـ refresh الاختيار محفوظ |

## تشغلها إزاي

1. من فولدر المشروع الرئيسي افتح **run-for-automation.bat** وسيبه مفتوح (البرنامج بيشتغل على http://localhost:7070 بداتابيز تست جديدة).
2. في IntelliJ افتح فولدر `automation` كـ Maven project (أول مرة هياخد شوية وقت يحمّل الـ dependencies).
3. افتح الكلاس من `src/test/java/tests/youel/` واضغط السهم الأخضر جنب اسم الكلاس (كل التستات) أو جنب الميثود (تست واحد).
4. التقرير بيطلع في `automation/reports/ErsheinReport.html`، ولو تست وقع هتلاقي سكرين شوت جواه.

الباسوردات مش محتاج تكتبها: الأوتوميشن بيقراها لوحده من `ershein-local.properties` اللي البرنامج عمله على جهازك (الملف ده مش بيترفع على GitHub).

## ملاحظات

- AUTO-AI-01: على الكوبي اللوكال مفيش مفتاح AI، فالشات بيرد بالردود الجاهزة. ده المطلوب يتأكد منه.
- AUTO-AI-03 بيستخدم refresh عشان يتأكد إن الاختيار محفوظ مش بس ظاهر.
- كل تست بيعمل يوزر جديد خاص بيه من الـ API (`Setup.customer`)، فالتستات مش بتعتمد على بعض وتشتغل بأي ترتيب.

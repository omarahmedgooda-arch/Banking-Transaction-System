# أوتوميشن Omar Ahmed

الجزء بتاعك: التسجيل، الدخول، الـ PIN. كل التستات هنا Selenium + TestNG بنفس طريقة الدكتور (Page Object، BasePage، BaseTest، ExtentReports).

## التستات بتاعتك

| AUTO | بيغطي | الكلاس → الميثود | بيعمل إيه |
|---|---|---|---|
| AUTO-AUTH-01 | TC-AUTH-01 | `RegistrationTest` → `verifyNewUserCanSignUpWithValidData` | يسجل يوزر جديد بإيميل @test.com، يتأكد إن الإيميل ظاهر متخبي، يكتب الكود، يعمل الـ PIN بتاعه في صفحة Create PIN، ويوصل لـ Profile وفورم Open an account |
| AUTO-AUTH-02 | TC-AUTH-05 | `RegistrationTest` → `verifyWeakPasswordsAreRefused` | يجرب 4 باسوردات ضعيفة ويتأكد إن الشرط الناقص مش متعلّم والرسالة "Your password needs all four checks." |
| AUTO-AUTH-03 | TC-AUTH-07 | `RegistrationTest` → `verifyUsedEmailInCapitalLettersIsRefused` | يسجل بـ DEMO@Example.com ويتأكد من رسالة الإيميل المستخدم |
| AUTO-AUTH-04 | TC-AUTH-08 | `RegistrationTest` → `verifyUsedMobileIsRefused` | يسجل بموبايل demo ويتأكد من رسالة الموبايل المستخدم |
| AUTO-AUTH-05 | TC-AUTH-12 | `LoginSecurityTest` → `verifyThreeWrongPasswordsLockLogin` | 3 باسوردات غلط: يتأكد من 2 tries و 1 try والقفل، والباسورد الصح يترفض، وبعد ما الأوفيسر يفتح يلاقي إشعار "التالتة تابتة" |
| AUTO-AUTH-06 | TC-AUTH-15 | `LoginSecurityTest` → `verifyNewDeviceMustEnterEmailCode` | جهاز جديد لازم يكتب الكود، ونفس المتصفح مايتسألش تاني |
| AUTO-AUTH-07 | TC-AUTH-24 | `LoginSecurityTest` → `verifyReadyMadeAccountMustBeCompleted` | qa.youel مايقدرش يفتح Accounts ولا Transfer قبل ما يكمل الإيميل والموبايل، وبعدها يفتحوا |
| AUTO-AUTH-08 | TC-AUTH-27 | `PinTest` → `verifyValidPinCanBeSet` | عميل جديد من غير PIN: أول ما يدخل تفتح صفحة Create PIN ومفيش صفحة تانية بتفتح قبلها، يعمل PIN صح ويتأكد إنه بقى Set وإن التحويل بيطلبه |
| AUTO-AUTH-09 | TC-AUTH-28 | `PinTest` → `verifyWeakPinsAreRefused` | في صفحة Create PIN يجرب 111111 و 123456 و 654321 و 12345 ويتأكد من رسالة كل واحد وإن مفيش PIN اتحفظ |
| AUTO-AUTH-10 | TC-AUTH-30 | `PinTest` → `verifyThreeWrongPinsLockThePin` | 3 PIN غلط يقفلوا التحويل، والـ PIN الصح يترفض وهو مقفول، ومفيش فلوس طلعت |

## تشغلها إزاي

1. من فولدر المشروع الرئيسي افتح **run-for-automation.bat** وسيبه مفتوح (البرنامج بيشتغل على http://localhost:7070 بداتابيز تست جديدة).
2. في IntelliJ افتح فولدر `automation` كـ Maven project (أول مرة هياخد شوية وقت يحمّل الـ dependencies).
3. افتح الكلاس من `src/test/java/tests/omarahmed/` واضغط السهم الأخضر جنب اسم الكلاس (كل التستات) أو جنب الميثود (تست واحد).
4. التقرير بيطلع في `automation/reports/ErsheinReport.html`، ولو تست وقع هتلاقي سكرين شوت جواه.

الباسوردات مش محتاج تكتبها: الأوتوميشن بيقراها لوحده من `ershein-local.properties` اللي البرنامج عمله على جهازك (الملف ده مش بيترفع على GitHub).

## ملاحظات

- AUTO-AUTH-07 محتاج qa.youel لسه متكملش. run-for-automation.bat بيبدأ بداتابيز جديدة كل مرة، فلو التست طلع SKIP اقفل البرنامج وافتحه تاني.
- AUTO-AUTH-10 بيقفل الـ PIN بتاع يوزر جديد بيعمله لنفسه، مش demo، فمش هتستنى 15 دقيقة.
- التسجيل بإيميل @test.com عشان @example.com بيعدي من غير كود.
- كل تست بيعمل يوزر جديد خاص بيه من الـ API (`Setup.customer`)، فالتستات مش بتعتمد على بعض وتشتغل بأي ترتيب.

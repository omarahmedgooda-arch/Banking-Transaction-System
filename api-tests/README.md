# Ershein API Tests (Postman)

52 تست API، كل واحد بنفس الكود اللي على Jira (API-XXX-NN). فيه فولدر لكل واحد في التيم:

| الفولدر | التستات |
|---|---|
| Omar Ahmed - AUTH | API-AUTH-01 .. 12 |
| Omar Mostafa - ACC | API-ACC-01 .. 12 |
| Mohamed Shaaban - CARD | API-CARD-01 .. 10 |
| Asmaa - COACH | API-COACH-01 .. 08 |
| Mohamed Hany - LIFE | API-LIFE-01 .. 06 |
| Youel - AI | API-AI-01 .. 04 |

الريكوستات اللي اسمها `Setup - ...` مش تيست كيسز. دي بتعمل log in وتحفظ الـ token، أو بترجّع حاجة زي ما كانت بعد التست (تفك تجميد الكارت، تفتح يوزر اتقفل). علشان كده كل فولدر بيشتغل لوحده، وتقدر ترنه أكتر من مرة.

## أول مرة

1. افتح Postman واضغط `Import`، واسحب الملفين دول:
   - `Ershein-API.postman_collection.json`
   - `Ershein-Local.postman_environment.json`
2. فوق على اليمين اختار الـ Environment اللي اسمه `Ershein Local`.
3. من `Environments > Ershein Local` املا الخانات دي من ملف `ershein-local.properties` اللي البرنامج عمله على جهازك:

| في Postman | في ershein-local.properties |
|---|---|
| teamPassword | team.password |
| officerPassword | officer.password |
| pin | demo.pin |

   و`baseUrl` خليه البورت اللي الشباك الأسود بيكتبه (مثلاً `http://localhost:7071` لو AnyDesk ماسك 7070). بعدها اضغط `Save`.

   الباسوردات دي بتفضل في Postman على جهازك بس. الملفات نفسها مفيهاش أي باسورد.

## الرن

- شغّل البرنامج بـ `run-for-automation.bat` وسيبه مفتوح.
- كليك يمين على فولدرك (أو على الكولكشن كلها) واختار `Run folder`، وبعدين `Run`.
- كل تست بيطلع جنبه PASS أو FAIL، وتقدر تفتح أي ريكوست وتشوف الـ Body والـ Response.

## ملاحظات

- API-AUTH-01 بيعمل يوزر جديد برقم مختلف كل مرة (api.user + رقم)، علشان الرن يشتغل أكتر من مرة.
- API-ACC-05: لو رنيت الكولكشن مرتين ورا بعض في أقل من دقيقتين، الـ Fraud Guard هيطلب كود ("3 transactions in 2 minutes") والتست هيقع. استنى دقيقتين، أو افتح البرنامج تاني بـ `run-for-automation.bat` علشان يبدأ بداتابيز جديدة.
- API-AI-02 بيطلع 503 AI_OFF على الكوبي اللوكال، وده المطلوب.
- `Ershein-API-Report.html` هو تقرير آخر رن كامل للكولكشن (52 تست و146 check، كلهم PASS)، والباسوردات اللي فيه متخبية.

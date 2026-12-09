# حساباتي — دفتر البيع والشرا والكريدي

تطبيق أندرويد (`ledger/`) كيحسب ليك البيع، الشرا، الكريدي، الخلاص مع الفورنيسورات والزبناء، والمصاريف. كتسجّل الملاحظات فClaude، ومن بعد كتدخّلهم للتطبيق وهو كيزيد وينقص فالحسابات بوحدو.

## كيفاش كتخدم
1. فالتطبيق ضغط **🤖 النص ديال Claude** ← **نسخ**، ولصقو فClaude مرة وحدة (ولا حطّو فـ Project instructions). من تما Claude كيكتب كل عملية فسطر:
   ```
   التاريخ | النوع | الاسم | المبلغ | المدفوع | ملاحظة
   09/12/2026 | بيع | أحمد البقال | 1200 | 500 | 20 قرعة زيت
   09/12/2026 | شراء | شركة النور | 8000 | كريدي | 4 صناديق
   10/12/2026 | قبض | أحمد البقال | 300 |  |
   10/12/2026 | دفع | شركة النور | 2000 |  |
   10/12/2026 | مصروف | كرا المحل | 2500 |  |
   ```
2. قول لClaude «عطيني الملاحظات»، نسخ الجواب، وفالتطبيق: **📥 دخّل الملاحظات** ← **لصق** ← **سجّل**.
   (ولا من تطبيق Claude: Share ← حساباتي.)
3. إلا دخّلتي نفس الملاحظات جوج مرات، السطور لي سبق تسجّلو كيتخطّاو، ما كيتحسبوش عاود.

## الأنواع
| النوع | المعنى | كيأثر على |
|---|---|---|
| بيع | بعت لزبون (المدفوع = لي خلّص دابا، الباقي كريدي عليه) | الصندوق + كريدي الزبون |
| شراء | شريت من فورنيسور (الباقي كريدي عليك) | الصندوق + لي عليك للفورنيسور |
| قبض | زبون خلّصك من الكريدي | الصندوق ↑، كريدي الزبون ↓ |
| دفع | خلّصتي فورنيسور | الصندوق ↓، لي عليك ↓ |
| مصروف | كرا، ضو، نقل… | الصندوق ↓ |

## شنو كاين فالتطبيق
- الصفحة الرئيسية: الفلوس لي خاصها تكون فالصندوق، الكريدي عند الزبناء، لي عليك للفورنيسورات، والمبيعات/المشتريات/المصاريف ديال اليوم، الشهر، العام ولا الكل.
- الزبناء والفورنيسورات: كل واحد شحال عليه، والكشف ديالو بالتفصيل، وزر **📤 شارك** باش تصيفط ليه الكشف فواتساب.
- زيد، بدّل (ضغطة) ولا مسح (ضغطة طويلة) أي عملية باليد.
- ضغطة طويلة على زبون: بدّل السمية ولا جمع جوج حسابات ديال نفس الشخص.
- **💾 نسخة احتياطية**: كتصيفط ملف بجميع العمليات (Drive، Gmail، واتساب…)، وتقدر ترجعو من **📥 ← 📄 ملف**.
- كلشي محفوظ فالتليفون، بلا أنترنيت.

## تحميل
**Actions ← Build APK ← آخر تشغيل ← Artifacts ← Hisabati-apk**، ولا من صفحة Releases: `Hisabati.apk`.

---

# ريموت التلفزيون — Android TV و Samsung

تطبيق أندرويد للجوال يتحكم عبر الواي فاي في:
- تلفزيونات **Android TV / Google TV** (سوني، TCL، شاومي، فيليبس، …) بنفس بروتوكول ريموت Google الرسمي.
- تلفزيونات **Samsung** الذكية (Tizen، موديلات 2016 وأحدث).

ما يحتاج وضع المطوّر ولا ADB.

## المميزات
- يلقى التلفزيونات على نفس الشبكة تلقائياً (mDNS)، أو تكتب عنوان IP يدوياً.
- الاقتران مرة وحدة برمز من 6 خانات يظهر على شاشة التلفزيون، وبعدها يتصل التطبيق تلقائياً.
- الأزرار: تشغيل/إطفاء، الأسهم و OK، رجوع، الرئيسية، القائمة، الصوت وكتم الصوت، القنوات، المصدر، الإعدادات، تشغيل/إيقاف مؤقت، ترجيع وتقديم.
- الضغط المطوّل على أي زر يبقيه مضغوط على التلفزيون (للتمرير أو التقديم السريع).
- أزرار الصوت في الجوال تتحكم في صوت التلفزيون وأنت فاتح الريموت.
- اختصارات لفتح YouTube و Netflix.
- الواجهة بالعربي.

## طريقة الاستخدام
1. خلّ الجوال والتلفزيون على نفس شبكة الواي فاي.
2. افتح التطبيق واختر التلفزيون من القائمة (أو اكتب IP التلفزيون).
3. أول مرة:
   - **Android TV:** بيظهر رمز على التلفزيون، اكتبه في التطبيق واضغط «اقتران».
   - **Samsung:** بيطلع طلب على شاشة التلفزيون، اضغط «سماح» بالريموت الأصلي.
4. خلاص، الريموت جاهز.

## تحميل الـ APK
كل push للمستودع يبني APK تلقائياً عن طريق GitHub Actions:
**Actions ← Build APK ← آخر تشغيل ← Artifacts ← AndroidTvRemote-apk**.
فك الضغط وثبّت `app-debug.apk` على الجوال (لازم تسمح بالتثبيت من مصادر غير معروفة).

## البناء محلياً
```
./gradlew assembleDebug        # APK في app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # اختبارات البروتوكول ضد تلفزيون وهمي
```
يحتاج JDK 17 و Android SDK (أو افتح المشروع في Android Studio).

## How it works (English)
- `protocol/PairingClient.kt` — pairing on TCP 6467 over TLS with a self-signed client certificate; the TV shows a 6-hex-digit code and the secret is `SHA-256(client modulus, client exponent, server modulus, server exponent, code[2:])`.
- `protocol/RemoteClient.kt` — remote channel on TCP 6466: answers the TV's configure / set-active / ping messages and sends key presses and app links.
- `protocol/Proto.kt` — tiny hand-written protobuf encoder/decoder (no protobuf toolchain needed).
- `protocol/CertificateManager.kt` — generates the client certificate once (BouncyCastle) and keeps it in app storage, so the TV stays paired.
- `protocol/SamsungClient.kt` — Samsung Tizen WebSocket API (wss 8002, falls back to ws 8001); the TV asks the user to allow the app once and returns a token that is saved for later. Samsung TVs are discovered with SSDP.
- `app/src/test/.../FakeTvTest.kt`, `FakeSamsungTest.kt` — run pairing and remote sessions against simulated TVs.

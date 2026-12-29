<p align="center">
  <strong><a href="#english">🇬🇧 English</a></strong> &nbsp;·&nbsp; <strong><a href="#العربية">🇪🇬 العربية</a></strong>
</p>

---

<a id="english"></a>

# 🛡️ Tap Pay Guard — v4.2 (🦀 Rust Edition)

A lightweight, open-source Android utility (**~1.9 MB**, zero ads, zero tracking, **no PC and no Shizuku required**) now powered by a **native compiled Rust engine (`libtappay_rust.so` for `arm64-v8a` & `armeabi-v7a`)** that solves banking & NFC payment apps (such as **NBE Tap Pay**, **InstaPay**, and similar banking apps) refusing to run while **Developer Options**, **USB/Wireless Debugging**, or **Accessibility Services** are enabled.

With **one tap**, Tap Pay Guard saves your exact configuration and temporarily turns those settings off so you can pay. With **a second tap** (or automatically via a background countdown timer), it restores every setting and Accessibility service **back to its exact previous state**.

Supports **English & Arabic** automatically (following your system language, plus an instant **`EN / عربي`** switch inside the app).

---

## 📥 Direct Download (APK)

1. Open the **[Latest Release](https://github.com/ibrahimnasrmohamed/tappay-guard/releases/latest)** page.
2. Download and install **`TapPayGuard.apk`** (or **`TapPayGuard-v4.2-rust.apk`** — Android 8.0+ supported; 16 KB page-size aligned for Android 15/16; one-time PC-free wireless self-activation supports **Android 11+**).

---

## ✨ Key Features

- **🦀 Powered by Native Rust (`libtappay_rust.so`):** The entire UI engine, BoringSSL-compatible **SPAKE25519 + SHA-512** wireless pairing crypto, Accessibility service normalizer, countdown engine, and Battery Health logic run in compiled native Rust (`arm64-v8a` & `armeabi-v7a`, 16 KB page-aligned) bridged to a thin Android system shell for Widgets, Quick Settings Tile, and `Settings.Secure`.
- **🔒 1-Tap Pay Mode Toggle:** Snapshots your current state, then cleanly disables in order: Wireless Debugging → USB Debugging → Developer Options → all active Accessibility Services (e.g., Cube ACR Helper, etc.), with **readback verification and automatic retries** so nothing stays stuck enabled.
- **↩️ 100% Exact Restore:** Restores Developer Options, debugging toggles, and your exact original Accessibility Services list with a clean service rebind (including MagicOS / Honor support).
- **📡 Built-In PC-Free Activation (Android 11+, No Shizuku):** Includes a pure-Java Wireless ADB client (`SPAKE25519 + TLS 1.3`) right inside the app — pair once in 10 seconds with the 6-digit code, and you can turn off Wireless Debugging and Developer Options forever afterward.
- **📋 Clipboard Auto-Pair:** Copy the 6-digit pairing code and switch back to the app (or enter it straight from the notification) — Tap Pay Guard automatically detects the pairing port and completes activation.
- **⏱️ Auto-Restore Timer (3 / 5 / 15 min):** Forgot to toggle back after paying? An exact background timer automatically restores your settings even with the screen off.
- **📶 Live NFC Check:** Alerts you if NFC is turned off before you reach the payment terminal, with a 1-tap shortcut to NFC settings.
- **🏦 Quick Banking App Bar:** Pin **Tap Pay**, **InstaPay**, or any banking apps — tapping any app activates Pay Mode and launches it immediately.
- **🧩 3 Fast Triggers:** `1×1` Home Screen Widget + Quick Settings Tile + persistent reminder notification with a **"Restore Now"** button.
- **🎙️ Built-In Cube ACR & Helper Hub:** Shows live installation status for **Cube ACR** and **Cube ACR Helper**, with direct 1-tap official download links (Google Play + direct Helper APK from `cubeacr.app`) and automatic clean pause/restore of Cube Helper during Pay Mode.
- **🔋 Smart Battery Health Estimator & Enabler (Honor / MagicOS):** Automatically estimates each phone's real battery health percentage in Rust using hardware Charge Counter, charge level, and factory `PowerProfile` design capacity (instead of hardcoding 100%), and unlocks Battery Health & Smart Charging settings in one tap.
- **🌐 Bilingual UI (English & Arabic):** Auto-detects phone language with an instant **`EN / عربي`** switcher and full 6-step visual walkthroughs in both languages.
- **🧾 Built-In Diagnostic Log:** Verifies real system state before and after every toggle so you always know everything turned off cleanly.

---

## 📱 One-Time Setup Guide (No PC Required — Android 11+)

| 1. Open App & Tap Direct Activation | 2. Enable Developer Options (×7) |
| :---: | :---: |
| ![Step 1](docs/images/img_step_1_en.png) | ![Step 2](docs/images/img_step_2_en.png) |

| 3. Turn On Wireless Debugging (Wi-Fi) | 4. Tap "Pair device with pairing code" |
| :---: | :---: |
| ![Step 3](docs/images/img_step_3_en.png) | ![Step 4](docs/images/img_step_4_en.png) |

| 5. Pull Down Notification & Enter 6 Digits | 6. Return to App — Ready Forever ✓ |
| :---: | :---: |
| ![Step 5](docs/images/img_step_5_en.png) | ![Step 6](docs/images/img_step_6_en.png) |

### Quick Steps:
1. Download and install `TapPayGuard-v3.4.apk` and open it.
2. Tap **"Direct Activation (Wireless Debugging)"** and allow Notifications.
3. If Developer Options aren't enabled yet: go to **Settings → About phone → tap Build number 7 times**.
4. Make sure you're connected to **Wi-Fi**, open **Developer options → Wireless debugging**, toggle it ON, then tap inside it and choose **"Pair device with pairing code"**.
5. Stay on that screen, pull down the **Notification Shade** → tap **"Enter Code"** on Tap Pay Guard's notification → type the 6 digits and tap Send (or copy the 6 digits and switch back to the app).
6. Within 2 seconds the app activates itself permanently! You can then turn off Wireless Debugging, add the **1×1 Home Widget**, and you're all set.

### Optional PC ADB Fallback (Android 8–10 or if preferred):
```bash
adb shell pm grant com.ibrahim.tappayguard android.permission.WRITE_SECURE_SETTINGS
adb shell appops set com.ibrahim.tappayguard WRITE_SETTINGS allow
```

---

## 🔐 Privacy & Security

- **100% open-source** pure Java with zero third-party SDKs, zero ads, and zero analytics or remote servers.
- The `INTERNET` permission is used **exclusively** for local loopback (`127.0.0.1`) during the one-time Wireless ADB self-pairing step — no data ever leaves your device.
- Does **not** run as an Accessibility Service and never reads your screen or banking apps.

---

## 🛠️ Build from Source (Rust + Android NDK)

No Gradle required — builds `rust/` (`cargo test` + `aarch64-linux-android` & `armv7-linux-androideabi` via official Android NDK) and packages the signed APK directly using Android SDK build tools (`aapt2`, `javac`, `d8`, `zipalign`, `apksigner`):

```powershell
rustup target add aarch64-linux-android armv7-linux-androideabi
.\build.ps1
```

---

<a id="العربية"></a>

<div dir="rtl">

# 🛡️ وضع الدفع السريع — Tap Pay Guard (v4.2 — 🦀 نسخة Rust)

تطبيق أندرويد خفيف ومفتوح المصدر (**حوالي 1.9 MB فقط**، بدون إعلانات، بدون تتبع، وبدون الحاجة لكمبيوتر أو Shizuku) مبني دلوقتي بمحرك **Rust أصلي مترجم (`libtappay_rust.so` لمعالجات `arm64-v8a` و`armeabi-v7a`)** يحل مشكلة توقف تطبيقات الدفع البنكية زي **NBE Tap Pay (البنك الأهلي)** و**إنستاباي** لما يكون **وضع المطور** أو **خدمات إمكانية الوصول** شغالين.

بضغطة واحدة التطبيق بيقفل الإعدادات دي مؤقتاً لحد ما تخلص دفع، وبضغطة تانية (أو أوتوماتيك بعد مؤقّت) بيرجّعلك كل حاجة **زي ما كانت بالظبط**!

يدعم التطبيق **اللغتين العربية والإنجليزية** تلقائياً حسب لغة موبايلك، مع زرار تبديل فوري **`EN / عربي`** جوه الواجهة.

---

## 📥 التحميل المباشر (APK)

1. ادخل على قسم **[Releases](https://github.com/ibrahimnasrmohamed/tappay-guard/releases/latest)** على اليمين (أو اضغط الرابط مباشرة).
2. نزّل ملف **`TapPayGuard.apk`** (أو **`TapPayGuard-v4.2-rust.apk`** — يدعم أندرويد 8+ ومتوافق مع Android 15/16 بحجم صفحة 16 KB، والتفعيل اللاسلكي بدون كمبيوتر يدعم **أندرويد 11 فيما فوق**).

---

## ✨ أهم المميزات

- **🦀 يعمل بمحرك Rust أصلي (`libtappay_rust.so`):** الواجهة بالكامل + تشفير **SPAKE25519 وSHA-512** للتفعيل اللاسلكي + منطق دمج الخدمات والمؤقّت وصحة البطارية مكتوبة ومُترجمة بلغة **Rust** (`arm64-v8a` و`armeabi-v7a`) مع جسر أندرويد خفيف للويدجت وأيقونة الإشعارات وإعدادات النظام.
- **🔒 قفل ورجوع بضغطة واحدة:** يحفظ حالة كل إعداد الأول، وبعدين يقفل بالترتيب: التصحيح اللاسلكي ← تصحيح USB ← وضع المطور ← كل خدمات إمكانية الوصول (زي Cube ACR Helper وغيره) مع **تحقق فعلي وإعادة محاولة** لضمان عدم تعليق أي خدمة.
- **↩️ استرجاع دقيق 100%:** عند الرجوع يعيد تشغيل وضع المطور وخدمات إمكانية الوصول بنفس القائمة الأصلية وبإعادة ربط نظيفة (خاصة على أجهزة Honor MagicOS).
- **📡 تفعيل مباشر بدون كمبيوتر وبدون Shizuku (أندرويد 11+):** مُفعِّل لاسلكي مدمج (`SPAKE25519 + TLS 1.3`) جوه التطبيق نفسه — بتفعّل الصلاحية مرة واحدة بالـ 6 أرقام في 10 ثواني، وبعدها تقدر تقفل التصحيح اللاسلكي ووضع المطور للأبد.
- **📋 لقط تلقائي لكود الإقران من الحافظة:** بمجرد ما تنسخ الـ 6 أرقام وترجع للتطبيق (أو من الإشعار)، التطبيق بيلقط الكود والبورت تلقائياً ويقرن نفسه فوراً.
- **⏱️ مؤقّت الرجوع التلقائي (3 / 5 / 15 دقيقة):** لو خلّصت دفع ونسيت ترجّع إعداداتك، التطبيق بيرجّع كل حاجة لوحده تلقائياً في الخلفية بعد المدة اللي تختارها.
- **📶 فحص مباشر للـ NFC:** بينبّهك لو الـ NFC مقفول قبل ما تقف قدام ماكينة الدفع، وبتقدر تفتح إعداداته بضغطة.
- **🏦 شريط التطبيقات البنكية السريعة:** اختار **Tap Pay** و**إنستاباي** وأي تطبيق بنكي تاني — تدوس على أي واحد منهم يقفل الكل ويفتحهولك مباشرة.
- **🧩 3 طرق تشغيل سريعة:** ويدجت الشاشة الرئيسية (`1×1`) + أيقونة في شريط الإشعارات (`Quick Settings Tile`) + إشعار تذكير فيه زرار **«رجّع الإعدادات الآن»**.
- **🎙️ قسم مدمج لـ Cube ACR وCube ACR Helper:** يعرض حالة تثبيت **Cube ACR** و**Cube ACR Helper** لحظياً مع روابط التحميل الرسمية المباشرة (Google Play + ملف Helper APK مباشر من `cubeacr.app`) وإدارة إيقاف وتشغيل خدمة Helper تلقائياً مع وضع الدفع.
- **🔋 حساب وتفعيل صحة البطارية الحقيقية (لأجهزة Honor / MagicOS):** يحسب النسبة الفعلية المقدّرة لبطارية كل موبايل تلقائياً بـ Rust من قراءة شريحة الشحن (`Charge Counter`) وسعة المصنع (`PowerProfile`) بدل كتابة `100%` ثابتة، ويفتح قائمة صحة البطارية والشحن الذكي بضغطة واحدة.
- **🌐 دعم كامل للعربية والإنجليزية:** يشتغل تلقائياً بلغة جهازك مع زرار تبديل فوري **`EN / عربي`** ودليل مصوّر باللغتين.
- **🧾 سجل عمليات تشخيصي:** يعرضلك الحالة الفعلية قبل وبعد كل ضغطة عشان تبقى مطمّن إن كل حاجة اتقفلت صح.

---

## 📱 خطوات التفعيل (مرة واحدة فقط — بدون كمبيوتر)

| 1. افتح التطبيق واضغط «تفعيل مباشر» | 2. فعّل «خيارات المطور» (×7) |
| :---: | :---: |
| ![الخطوة 1](docs/images/img_step_1.png) | ![الخطوة 2](docs/images/img_step_2.png) |

| 3. شغّل «التصحيح اللاسلكي» (على Wi-Fi) | 4. اضغط «إقران الجهاز برمز إقران» |
| :---: | :---: |
| ![الخطوة 3](docs/images/img_step_3.png) | ![الخطوة 4](docs/images/img_step_4.png) |

| 5. اسحب الإشعارات واكتب الـ 6 أرقام | 6. ارجع للتطبيق — جاهز للأبد ✓ |
| :---: | :---: |
| ![الخطوة 5](docs/images/img_step_5.png) | ![الخطوة 6](docs/images/img_step_6.png) |

### ملخص سريع للخطوات:
1. نزّل وثبّت `TapPayGuard-v3.4.apk` وافتحه.
2. اضغط **«تفعيل مباشر (التصحيح اللاسلكي)»** ووافق على إذن الإشعارات.
3. لو خيارات المطور مش ظاهرة عندك: ادخل **الإعدادات ← حول الهاتف ← اضغط 7 مرات على رقم الإصدار**.
4. اتأكد إنك متصل بشبكة **Wi-Fi**، وادخل **خيارات المطور ← التصحيح اللاسلكي** وشغّله، وبعدين ادخل جواه واضغط **«إقران الجهاز برمز إقران»**.
5. وإنت على نفس الشاشة (ما تقفلهاش)، اسحب **شريط الإشعارات** ← اضغط **«أدخل الكود»** في إشعار تطبيقنا ← اكتب الـ 6 أرقام واضغط إرسال (أو انسخ الكود وارجع للتطبيق).
6. خلال ثانيتين هيتفعّل التطبيق للأبد! تقدر بعدها تقفل التصحيح اللاسلكي وتضيف **الويدجت (1×1)** للشاشة الرئيسية وتستمتع.

### التفعيل عبر الكمبيوتر (بديل لأندرويد 8–10 أو لو حابب):
```bash
adb shell pm grant com.ibrahim.tappayguard android.permission.WRITE_SECURE_SETTINGS
adb shell appops set com.ibrahim.tappayguard WRITE_SETTINGS allow
```

---

## 🔐 الخصوصية والأمان

- الكود **مفتوح المصدر 100%** ومبني بـ Java خالص بدون أي مكتبات خارجية أو إعلانات أو سيرفرات.
- صلاحية `INTERNET` مستخدمة **فقط** للاتصال المحلي (`127.0.0.1`) أثناء خطوة الإقران اللاسلكي مع جهازك نفسه، ولا يرسل التطبيق أي بيانات خارج الهاتف نهائياً.
- التطبيق لا يعمل كخدمة إمكانية وصول (Accessibility) ولا يقرأ محتوى شاشتك أو تطبيقاتك البنكية.

</div>

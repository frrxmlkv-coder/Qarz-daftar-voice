# Rivojlantirish jurnali

Har bir bosqich: o'zgargan fayllar, funksiyalar, test va build natijasi, qolgan muammolar. Reja: `docs/AUDIT.md`.

## 1-bosqich — mavjud funksiyalarni mustahkamlash ✅ (2026-12-24 … 25)

### Bajarildi
- **Ovoz:** qo'shib yozilgan sonlar ("beshyuz ming" = 500 000, oldin 1 000), "bir million besh yuz" = 1 500 000, "tuladi" to'lov deb tushuniladi, noto'g'ri eshitilgan ism eng yaqin mijozga moslanadi (faqat bitta yaqin bo'lsa), Android 13+ da mijoz ismlari nutq tanishga ishora sifatida beriladi.
- **Imzo:** ochiq sinov kaliti (`qarzdaftar-test.jks`) va paroli repodan o'chirildi. APK va AAB faqat GitHub Secrets'dagi maxfiy kalit bilan imzolanadi; CI'da kalit bo'lmasa release build to'xtaydi.
- **Baza sxemalari:** 1, 2, 3-versiyalar `app/schemas` da saqlanadi. Baza tuzilmasi migratsiyasiz o'zgarsa CI to'xtaydi.
- **Testlar:** haqiqiy migratsiya testi (eski bazaga ma'lumot yozib, 1→3 ko'chirish va tekshirish) va qarz mantiqining baza darajasidagi testlari (Room + Robolectric, emulyatorsiz).
- **CI:** `actions/checkout@v5`, `actions/setup-java@v5`.

### O'zgargan fayllar
- `app/src/main/java/uz/qarzdaftar/pro/voice/VoiceParser.kt`, `SpeechEngine.kt`
- `app/src/main/java/uz/qarzdaftar/pro/feature/voice/VoiceViewModel.kt`
- `app/build.gradle.kts` — imzo, test bog'liqliklari, sxemalar debug asset'ida
- `.github/workflows/build.yml` — maxfiy kalit, sxema nazorati
- `app/schemas/uz.qarzdaftar.pro.database.AppDatabase/{1,2,3}.json` — yangi
- `app/src/test/.../AsrRobustnessTest.kt` (28), `DebtUseCasesDbTest.kt` (9), `MigrationDataTest.kt` (3) — yangi
- o'chirildi: `app/qarzdaftar-test.jks`

### Test va build
| | Natija |
|---|---|
| Unit testlar | 110 ta, hammasi ✅ |
| Migratsiya 1→2, 2→3, 1→3 | ✅ ma'lumot saqlanadi |
| Build (APK + AAB) | ✅ maxfiy kalit bilan |
| Sxema nazorati | ✅ |

### Qolgan muammolar
- Secrets'dagi imzo kalitining `.jks` fayli va paroli egasida zaxiralanganini tasdiqlash kerak (Secrets'dan qaytarib olib bo'lmaydi).
- Avval sinov kaliti bilan o'rnatilgan ilovani yangi APK ustiga yozib bo'lmaydi: bir marta zaxira → o'chirish → o'rnatish → tiklash kerak.
- UI (Compose) uchun avtomatik test hali yo'q.
- `gradle/actions/setup-gradle@v4` va `upload-artifact@v4` Node 20 ogohlantirishi (ishlaydi, keyinroq yangilanadi).

## 2-bosqich — mahsulot va ombor ⏳
Bazadagi tayyor jadvallar (`categories`, `products`, `stock_movements`) ustiga repository, use-case va ekranlar.

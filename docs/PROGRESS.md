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

## 2-bosqich — mahsulot va ombor ✅ (2026-12-26)

### Bajarildi
- **Mahsulotlar:** nom, kategoriya, o'lchov birligi (dona, kg, litr, metr, quti, paket, blok), tannarx, sotuv narxi, ustama, minimal qoldiq, yetkazib beruvchi, yaroqlilik muddati, arxiv.
- **Shtrix-kod/QR:** Google Play xizmatlari skaneri (kamera ruxsatisiz); bir shtrix-kod faqat bitta mahsulotga.
- **Ombor:** kirim (o'rtacha og'irlikdagi tannarx bilan), chiqim (qoldiqdan ko'p chiqarib bo'lmaydi), inventarizatsiya; kam qolgan, tugagan va muddati yaqin ro'yxatlari; qoldiqni harakatlar tarixi bo'yicha tekshirish.
- **Bosh sahifa:** "Ombor qiymati" kartasi (faqat mahsulot qo'shilgandan keyin ko'rinadi).
- **Menyu:** "Ko'proq" → Mahsulotlar, Ombor. Pastki menyu o'zgarmadi.
- Kod 2a19c58 ("faqat qarz daftari") da olib tashlangan versiyadan tiklandi; baza jadvallari o'shandan beri bor edi, migratsiya kerak bo'lmadi.

### Tuzatilgan xato
- O'rtacha tannarx hisobida katta miqdorlarda `Long` overflow — `BigInteger` bilan hisoblanadi.

### O'zgargan fayllar
- yangi: `core/Scanner.kt`, `data/CommerceRepository.kt`, `domain/SaleMath.kt`, `domain/usecase/CommerceUseCases.kt`, `feature/products/ProductScreens.kt`, `ProductViewModels.kt`
- o'zgardi: `navigation/AppShell.kt`, `feature/settings/SettingsScreens.kt`, `feature/dashboard/*`, `AndroidManifest.xml`, `app/build.gradle.kts`, `assets/i18n_ru.tsv` (+82 tarjima)
- testlar: `ProductStockDbTest.kt` (10), `SaleMathTest.kt` (qaytarildi)

### Test va build
| | Natija |
|---|---|
| Unit testlar | 124 ta ✅ |
| Qoldiq = harakatlar yig'indisi | ✅ |
| Build, versiya 2.5.0 (7) | ✅ |

### Qolgan muammolar
- Yangi mahsulotni saqlashda takroriy bosishdan himoya faqat tugma darajasida (bazada `requestId` yo'q).
- Skaner birinchi marta ishlaganda internet kerak (Google Play moduli yuklanadi).
- `CommerceUseCases.kt` dagi savdo va qaytarish mantiqi tiklangan, lekin ekrani 3-bosqichda ulanadi.

## 3-bosqich — POS savdo ✅ (2026-12-26)

### Bajarildi
- **Savdo oynasi:** mahsulot qidirish va shtrix-kod, savatcha, kasr miqdor (kg, litr), erkin summa (ro'yxatda yo'q tovar), chegirma.
- **To'lov:** naqd, karta, nasiya, aralash. Nasiya qismi mijoz qarziga avtomatik yoziladi (qaytarish muddati bilan).
- **Chek:** PDF va ulashish. **Savdo tarixi:** davr bo'yicha, foyda bilan.
- **Qaytarish:** tovar omborga qaytadi; pul naqd yoki nasiya qarzidan ayiriladi; chegirma proporsional hisoblanadi.
- **Bosh sahifa:** bugungi savdo va foyda kartasi, tezkor "Savdo" tugmasi (mahsulot bo'lsa). Pastki menyu o'zgarmadi.
- Kod 2a19c58 dan tiklandi va joriy kodga moslandi.

### Kafolatlar (testlar bilan)
- Savdo bitta tranzaksiya: qarz yaratilmasa (masalan noto'g'ri muddat), savdo ham, ombor harakati ham yozilmaydi.
- Bir mahsulot bir necha qatorda bo'lsa, ombor qoldig'i jamlab tekshiriladi.
- Takroriy bosish — bitta savdo, bitta qaytarish. Chek raqamlari ketma-ket.

### O'zgargan fayllar
- yangi: `feature/sales/PosScreen.kt`, `SalesScreens.kt`, `SalesViewModels.kt`, `core/ReceiptPdf.kt`, `test/.../SaleDbTest.kt` (14)
- o'zgardi: `navigation/AppShell.kt`, `feature/settings/SettingsScreens.kt`, `feature/dashboard/*`, `res/xml/file_paths.xml`, `assets/i18n_ru.tsv` (+92), `app/build.gradle.kts`

### Test va build
| | Natija |
|---|---|
| Unit testlar | 138 ta ✅ |
| Build, versiya 2.6.0 (8) | ✅ |

### Qolgan muammolar
- Naqd va karta tushumi hali kassaga yozilmaydi — 4-bosqichda (kassa va moliya) ulanadi.
- CI'da Robolectric kutubxonasi tarmoqdan yuklanadi; bir marta yuklashda vaqtinchalik xato bo'ldi (qayta ishga tushirish bilan o'tdi). Keshlash qo'shiladi.

## 4-bosqich — kassa va moliya ⏳
Kassa va hisoblar (naqd, karta), daromad va xarajatlar, foyda-zarar; savdo va qarz to'lovlari kassaga avtomatik yoziladi.

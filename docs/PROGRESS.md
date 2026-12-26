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

## 4-bosqich — kassa va moliya ✅ (2026-12-26)

### Bajarildi
- **Baza v4:** `cash_entries` jadvali, `MIGRATION_3_4`. Eski ma'lumotlar o'zgarmaydi (1→4 testi bilan).
- **Avtomatik yozuvlar (o'sha tranzaksiyada):** savdo naqd va karta qismi, naqd qaytarish, qarz to'lovlari (qarz berganlar → kirim, o'zim qaytarsam → chiqim). Nasiya va "qarzdan ayirish" pul emas, kassaga yozilmaydi.
- To'lov bekor qilinsa, kassa yozuvi ham bekor bo'ladi. To'lov oynasida **naqd / karta** tanlovi.
- **Qo'lda:** kirim (boshqa daromad, boshlang'ich qoldiq, sarmoya), xarajat (ijara, maosh, kommunal, transport, soliq, tovar xaridi, egasi oldi, boshqa), o'tkazma (naqd ↔ karta), **kassa sanog'i** (farq yoziladi). Bekor qilish sabab bilan, audit bilan.
- **Foyda-zarar:** savdo − qaytarish − tannarx = yalpi foyda; + boshqa daromad ± kassa farqi − xarajatlar = sof foyda. Tovar xaridi, o'tkazma va egasi olgan pul foydaga kirmaydi (ikki marta hisoblanmasin).
- Pul oqimi davr va hisob bo'yicha. Bosh sahifada "Kassada" kartasi. Zaxira nusxaga kassa kiradi.

### O'zgargan fayllar
- yangi: `domain/model/FinanceEnums.kt`, `database/FinanceEntities.kt`, `domain/Finance.kt`, `domain/usecase/FinanceUseCases.kt`, `feature/finance/*`, `test/.../FinanceDbTest.kt` (12), `app/schemas/.../4.json`
- o'zgardi: `AppDatabase.kt`, `AppModule.kt`, `DebtUseCases.kt`, `CommerceUseCases.kt`, `BackupRepository.kt`, `PaymentDialog.kt` va chaqiruvchilari, dashboard, menyu, `i18n_ru.tsv` (+67), migratsiya testlari, `build.yml`

### Test va build
| | Natija |
|---|---|
| Unit testlar | 151 ta ✅ |
| Migratsiya 3→4, 1→4 | ✅ |
| Build, versiya 2.7.0 (9) | ✅ |

### Qolgan muammolar
- Kassa 2.7.0 dan boshlab yuritiladi: eski savdo va to'lovlar orqaga yozilmaydi. Foydalanuvchi bir marta "Sanoq" bilan haqiqiy pulni kiritadi.
- Ombor kirimi (tovar xaridi) kassaga avtomatik yozilmaydi — qo'lda "Xarajat → Tovar xaridi".
- Qarz berishning o'zi (naqd pul qarzga berish) kassadan avtomatik chiqmaydi: qarz tovar bilan ham bo'lishi mumkin.

## 5-bosqich — CRM va xodimlar ✅ (2026-12-26)

### Bajarildi
- **Baza v5:** `staff` jadvali; `audit_logs.actor` va `sales.staffName` ustunlari (`MIGRATION_4_5`, eski yozuvlar egasiniki bo'lib qoladi).
- **Rollar:** egasi (hammasi), menejer (xodim, xavfsizlik, zaxiradan tashqari), sotuvchi (savdo, to'lov qabul qilish, nasiya).
- **Huquqlar ikki joyda:** menyu va ekranlar yopiladi, amallarning o'zi ham `Session.require` bilan tekshiriladi (masalan sotuvchi qarzni bekor qila olmaydi, hatto ovoz orqali ham).
- **Kirish:** xodim o'z 4 xonali PIN-i bilan kiradi (PBKDF2 xesh, ochiq saqlanmaydi). PIN takrorlanmaydi, egasinikiga teng bo'lmaydi. Xodim bo'lsa barmoq izi o'chadi, egasining PIN-ini o'chirib bo'lmaydi. "Chiqish" va "Qulflash (xodimga berish)".
- **Kim bajardi:** audit jurnalida, qarz va mijoz tarixida, chekda va savdo tarixida (sotuvchilar bo'yicha jami).
- **CRM:** mijozlar reytingi (30 kunda ko'p xarid, 30 kundan beri kelmagan, qarzdorlar), o'rtacha chek, qayta kelganlar; mijoz kartasida "Xaridlar" bo'limi.

### O'zgargan fayllar
- yangi: `domain/model/StaffModel.kt`, `domain/Session.kt`, `domain/Crm.kt`, `core/PinHasher.kt`, `database/StaffEntities.kt`, `domain/usecase/StaffUseCases.kt`, `feature/staff/*`, `feature/crm/CrmScreen.kt`, testlar `StaffDbTest` (6), `CrmTest` (2), `app/schemas/.../5.json`
- o'zgardi: use case'lar (ruxsat tekshiruvi), `Security.kt` (kirish), `MainViewModel.kt`, `AppShell.kt` (Guard), menyu, dashboard, mijoz kartasi, savdo tarixi, chek, zaxira nusxa, `i18n_ru.tsv` (+78), CI (Robolectric keshi)

### Test va build
| | Natija |
|---|---|
| Unit testlar | 160 ta ✅ |
| Migratsiya 4→5, 1→5 | ✅ |
| Build, versiya 2.8.0 (10) | ✅ |

### Qolgan muammolar
- Xodim nomi o'zgartirilsa, eski savdolar statistikasi eski nom bilan qoladi (savdoda sotuv paytidagi ism saqlanadi).
- Huquqlar rol bo'yicha belgilangan; har bir xodimga alohida huquq berish hozircha yo'q.
- Xodimlar faqat shu telefonda; boshqa qurilmalarda ishlash 7-bosqichda (server).
- CI: Maven Central GitHub serverlariga 429 (Too Many Requests) qaytargani uchun Robolectric fayllari (Android SDK 34/35, sqlite4java) oldindan yuklanib, SHA1 tekshirilib keshlanadi; testlar oflayn ishlaydi.

## 6-bosqich — savdo va ombor uchun ovoz, SMS ✅ (2026-12-26)

### Bajarildi
- **Ovoz bilan savdo:** "2 ta kola sotildi", "Alisherga nasiyaga 3 ta non sotdim", "1 kilo shakar kartaga sotildi 14 ming", "bugun 300 ming so'mlik savdo qildim". Mahsulot nomi xato eshitilsa ham topiladi ("kola" → "Coca-Cola 1.5L"). Tasdiqlash oynasida mahsulot, miqdor, narx, to'lov turi va mijoz tahrirlanadi; omborda yetmasa ogohlantiradi.
- **Ombor:** "kola qancha qoldi", "omborda shakar necha kilo bor", "nimalar tugadi", "qaysi tovarlar kam qoldi". Mahsulot topilmasa va bu mijoz ismi bo'lsa – qarzi aytiladi.
- **Hisobot:** "bugungi savdo qancha", "kechagi savdo", "haftalik savdo", "bugungi foyda", "bu oydagi foyda".
- **Xarajat:** "ijara uchun 2 million xarajat" – tur (ijara, maosh, kommunal, transport, soliq, tovar) avtomatik aniqlanadi.
- Ovoz buyruqlarida ham huquqlar tekshiriladi (sotuvchi ovoz bilan foyda so'ray olmaydi).
- **SMS:** nasiya savdodan keyin chek oynasida SMS taklif qilinadi (yangi shablon: xarid, umumiy qarz, muddat); istalgan chekdan SMS yuborish mumkin.
- **Eslatma:** har kuni kam qolgan va tugagan tovarlar haqida bildirishnoma.
- Sotuvchi yangi chekni ko'radi, lekin qaytarish tugmasi faqat ruxsati borlarga.

### O'zgargan fayllar
- yangi: `feature/voice/BusinessVoice.kt`, testlar `VoiceBusinessTest` (11), `VoiceSaleDbTest` (6)
- o'zgardi: `voice/VoiceParser.kt`, `feature/voice/VoiceViewModel.kt`, `VoiceUi.kt`, `feature/sales/*`, `SmsRepository.kt`, `Enums.kt` (SmsType.SALE_DEBT), `ReminderWorker.kt`, `AppShell.kt`, `i18n_ru.tsv` (+42)

### Test va build
| | Natija |
|---|---|
| Unit testlar | 177 ta ✅ |
| Build, versiya 2.9.0 (11) | ✅ |

### Qolgan muammolar
- Bitta buyruqda bitta mahsulot: "2 ta kola va 3 ta non" hozircha faqat birinchisini oladi.
- "Ijaraga 2 million to'ladim" (xarajat so'zisiz) qarz qaytarish deb tushuniladi – "xarajat" so'zi kerak.
- Ovozni tanish Google xizmatiga bog'liq: shovqinda xato bo'lishi mumkin, shuning uchun har doim tasdiqlash oynasi chiqadi.

## 7-bosqich — server va bir nechta filial ⏸ (kutilmoqda)
Reja: bulutga shifrlangan kunlik zaxira (server o'qiy olmaydi) va filiallar hisobotini egasining telefonida jamlash. Supabase bepul tarifida 2 ta faol loyiha chegarasi to'lgan (Yaxshimakon, bilim-video) – egasining qarori kutilmoqda: boshqa Gmail bilan yangi Supabase hisobi (tavsiya), loyihani pauza qilish yoki Pro tarif.

## 8-bosqich — hisobotlar va xavfsizlik ✅ (2026-12-26)

### Bajarildi
- **Biznes hisobotlari (PDF va Excel):** savdo kunlar bo'yicha (naqd, karta, nasiya, foyda), tovarlar reytingi (qaytarish va chegirma hisobga olingan), foyda-zarar, ombor qoldig'i (tannarx va sotuv qiymati, holati), kassa harakati. Davr: bugun, 7 kun, 30 kun, 3 oy, 1 yil.
- **Ma'lumotlarni tekshirish:** SQLite yaxlitligi va bog'liqliklar, ombor qoldig'i = harakatlar yig'indisi, chek ichidagi hisob, nasiya savdo = mijoz qarzi, to'lov qarzdan oshmaganligi, savdo = kassa. Hech narsa o'zgartirilmaydi, natija auditga yoziladi.
- **Audit jurnali:** qidiruv, bo'lim va xodim bo'yicha filtr, Excel/PDF eksport (oxirgi 5000 yozuv).
- **Zaxira eslatmasi:** ma'lumot bor, lekin 7 kundan beri zaxira olinmagan bo'lsa, bosh sahifada ogohlantirish.
- **Tiklashdan oldin egasining PIN-i** qayta so'raladi (ochiq qolgan telefondan himoya; noto'g'ri urinishlar bloklash hisobiga kiradi).

### O'zgargan fayllar
- yangi: `domain/BusinessReports.kt`, `domain/Integrity.kt`, `feature/security/SystemCheck.kt`, test `BusinessReportsTest` (8)
- o'zgardi: `ReportsScreen.kt`, `SettingsScreens.kt` (audit, menyu), `AuditLogger.kt`, dashboard, `BackupScreen.kt`, `AppShell.kt`, `i18n_ru.tsv` (+46)

### Test va build
| | Natija |
|---|---|
| Unit testlar | 185 ta ✅ |
| Build, versiya 3.0.0 (12) | ✅ |

### Qolgan muammolar
- Tekshiruv muammoni topadi, lekin avtomatik tuzatmaydi (ataylab: noto'g'ri "tuzatish" ma'lumotni buzishi mumkin).
- Hisobotlar faqat shu telefondagi ma'lumot bo'yicha; filiallar jamlanmasi 7-bosqichda.

## 9-bosqich — yakuniy test va reliz ✅ (2026-12-26)

### Bajarildi
- **Emulyator sinovi (CI):** reliz APK (R8 bilan siqilgan) Android 14 emulyatorida o'rnatiladi, ishga tushiriladi va 3 × 1000 ta tasodifiy bosish (monkey) bilan sinaladi; yiqilsa build qizil bo'ladi. `main`, `reliz*` tarmoqlari va teglarda ishlaydi.
- **Topilgan va tuzatilgan xato:** rus tilida shablonli matn ko'rsatilganda ilova yopilardi – `Translator.fill`dagi regex (`\{(\d)}`) JVM testlarida o'tgan, Android ICU'da esa `PatternSyntaxException`. Tuzatildi va `RegexPortabilityTest` qo'shildi (manba koddagi barcha regexlarni tekshiradi).
- **Butun ish kuni sinovi (`BusinessDayTest`):** kirim, xodim savdosi, nasiya, kartaga to'lov, qaytarish, xarajat, kassa sanog'i → qoldiqlar, qarz, foyda aniq raqamlar bilan tekshiriladi va yaxlitlik tekshiruvi toza chiqadi.
- **Reliz:** `v*` tegi qo'yilsa, sinovlardan o'tgan APK va AAB doimiy GitHub Release'ga joylanadi (artefaktlar 90 kunda o'chadi, Release o'chmaydi).
- **Hujjatlar:** maxfiylik siyosati (yangi ma'lumot turlari, xodim PIN xeshi, skaner), Play tavsifi (uz/ru), reliz izohlari, foydalanuvchi qo'llanmasi (`docs/QOLLANMA.md`).
- GitHub Actions: `upload-artifact` va `setup-gradle` v5 (Node 20 ogohlantirishlari yo'qoldi).

### Test va build
| | Natija |
|---|---|
| Unit va baza testlari | 187 ta ✅ |
| Emulyator (3000 bosish) | ✅ yiqilish yo'q |
| Build, versiya 3.0.1 (13) | ✅ |

### Qolgan muammolar
- Monkey sinovi tasodifiy: har bir ekran va tugma kafolatlangan tarzda bosilmaydi. To'liq qo'lda sinov (haqiqiy telefonda, SIM bilan SMS, mikrofon) – egasi tomonidan.
- 7-bosqich (server) Supabase qarorini kutmoqda.
- Play Market'ga joylash: Play Console hisobi, skrinshotlar va GitHub Pages'da maxfiylik siyosati manzili egasi tomonidan.

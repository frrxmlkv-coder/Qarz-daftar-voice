# Ovozli Qarz Daftar Pro

Do'kon egalari va tadbirkorlar uchun Android moliyaviy daftar. Kotlin, Jetpack Compose, Material 3, Clean Architecture + MVVM, Hilt, Room (SQLCipher bilan shifrlangan). Offline-first.

## 1-bosqich — tayyor
| Bo'lim | Imkoniyatlar |
|---|---|
| Ovozli boshqaruv | O'zbekcha (lotin/kirill) va ruscha. Summa, ism, sana, muddat, operatsiya turini aniqlash. Har pul operatsiyasi tasdiqlash oynasidan o'tadi. Bir xil ismli mijozlarni tanlash. Takroriy bajarilishdan himoya. Ovozli javob. Ovoz ishlamasa matn bilan kiritish. |
| Mijozlar | Qo'shish, tahrirlash, guruhlar, qidiruv (ism va telefon), filtr/saralash, arxiv, o'chirish va tiklash, moliyaviy tarix |
| Qarzlar | Men berdim / men oldim, sana, qaytarish muddati, foizsiz yoki foizli (kunlik/oylik oddiy foiz, avval foiz yopiladi), qisman to'lov, bir nechta qarzga to'lovni taqsimlash, 7 ta holat, bekor qilish (o'chirilmaydi) |
| Bosh sahifa | Olinadigan/to'lanadigan qarz, muddati o'tganlar, bugungi tushum, yaqin to'lovlar, 7 kunlik va 6 oylik grafiklar, eng katta qarzdorlar. Kartochkalarni sozlash mumkin |
| Kalendar | Oylik kalendar, kun bo'yicha to'lovlar, muddati o'tganlar. Har kuni 09:00 da bildirishnoma (WorkManager) |
| SMS | 5 ta tahrirlanadigan shablon, har mijoz uchun yoqish/o'chirish, yuborish tarixi, 24 soatlik takror ogohlantirish |
| Xavfsizlik | SQLCipher AES-256 baza (kalit Android Keystore'da), PIN (PBKDF2), barmoq izi, avtomatik qulflash, xato urinishlarda bloklash, audit jurnali |
| Zaxira | Parol bilan shifrlangan (AES-256-GCM) zaxira fayli va tiklash |
| Dizayn | To'q ko'k / yashil / qizil / moviy, yorug' va qorong'i rejim. Telefonda pastki menyu, planshetda chap panel |

### Ovozli buyruq namunalari
- «Aliyev Aliga 500 ming so'm qarz yoz»
- «Valiyevdan 200 ming so'm qarz oldim»
- «Akmal bugun 100 ming so'm to'ladi»
- «Sardorga 1 million qarz, 10 kunga» (muddat bilan)
- «Valiyevga 100 ming qarzimni qaytardim»
- «Aliyevning qancha qarzi qoldi?»
- «Eng ko'p qarzdor beshta mijozni ko'rsat»
- «Ertaga to'lashi kerak bo'lganlarni ko'rsat»
- «Алиеву 300 тысяч в долг»

## Qo'shimcha imkoniyatlar
- Professional PIN ekrani: salomlashish, animatsiya, vibratsiya, barmoq izi, bloklash taymeri, oson PIN'lardan himoya, skrinshotdan himoya
- Ovoz: Google ovoz xizmatiga to'g'ridan-to'g'ri ulanish (o'zbek tili muammosi hal qilingan), javob ovozi, tezlik va ohangni tanlash
- Avtomatik SMS: bir tugma bilan yuborish va har kuni 09:00 da muddati o'tgan/yaqin qarzdorlarga eslatma (kuniga ≤25 ta, takrorlanishdan himoya)

- Kalkulyator: katta tugmalar, foiz (200 000 + 10%), dollarga aylantirish, natijani bir tugma bilan qarz qilib yozish
- Valyuta kursi: Markaziy bank (cbu.uz) rasmiy kursi — USD, EUR, RUB, KZT, CNY; so'm ↔ dollar konvertori; o'z (bozor) kursingiz. Internet bo'lmasa oxirgi kurs ko'rsatiladi

Pastki menyu: Bosh sahifa · Qarzdorlar · Kalkulyator · Kurs · Ko'proq (Qarzlar va Muddatlar — Ko'proq ichida va bosh sahifada).

- O'zbekcha ovozli javob: telefonda bepul RHVoice (o'zbek ovozi bilan) o'rnatilgan bo'lsa, ilova avtomatik uni ishlatadi. Sozlamalar → Ovoz → «O'zbek ovozini o'rnatish»
- SMS xizmati: SIM-karta yoki Eskiz.uz SMS shlyuzi (login/parol Keystore bilan shifrlab saqlanadi, sinov SMS va balans tekshiruvi)

- Bo'lib to'lash: qarzni 2–60 oyga teng bo'laklarga bo'lish, har bir bo'lak holati (to'langan / qisman / kechikkan), kalendar va eslatmalar keyingi bo'lak bo'yicha
- Hisobotlar: qarzdorlar ro'yxati, barcha qarzlar, oylik hisobot — PDF (A4) va Excel (.xlsx); mijoz uchun akt-sverka (PDF/Excel, imzo joylari bilan)
- Rasmlar va hujjatlar: mijoz va qarzga tilxat/chek rasmini biriktirish (kamera yoki galereya). Rasmlar ilova ichki xotirasida; zaxira fayliga kirmaydi

Ilova faqat qarz daftari sifatida ishlaydi (savdo/ombor bo'limlari yo'q).

## Cheklovlar va tashqi sozlash talab qiladiganlar
- **Ovozni tanish** telefondagi Google nutq xizmatidan foydalanadi. O'zbek tili uchun oflayn paket bo'lmasa, internet kerak. Boshqa barcha funksiyalar internetsiz ishlaydi. Dvigatel `SpeechEngine` interfeysi orqali almashtiriladi.
- **SMS:** standart rejimda SMS ilovasi ochiladi. «Avtomatik yuborish» SEND_SMS ruxsatini talab qiladi — APK orqali o'rnatishda ishlaydi, Google Play'ga chiqarishda esa Google'dan alohida ruxsat (deklaratsiya) olish kerak.
- **Ovozli javob** telefonda o'zbek yoki rus TTS ovozi o'rnatilgan bo'lsa ishlaydi.
- **Imzo:** release APK va AAB faqat GitHub Secrets'dagi maxfiy kalit bilan imzolanadi (`docs/PLAY_MARKET.md`). Repoda kalit saqlanmaydi. Debug build Android'ning standart debug kaliti bilan imzolanadi va tarqatilmaydi.

## APK olish
GitHub → **Actions** → oxirgi «APK yig'ish» → **Artifacts → QarzDaftarPro-APK**. Telefonga `app-debug.apk` yoki `app-release.apk` ni o'rnating.

Release APK'ni lokal yig'ish: `./gradlew assembleRelease` (natija: `app/build/outputs/apk/release/`).

## Tuzilishi (Clean Architecture, bitta modul, paketlarga bo'lingan)
```
uz.qarzdaftar.pro
├── core/          pul (Long, so'm), sanalar, idempotentlik kaliti
├── database/      Room entity, DAO, SQLCipher kaliti
├── domain/        DebtCalculator (foiz va holatlar), use case'lar
├── data/          repository'lar: mijoz, qarz, SMS, sozlamalar, zaxira, audit
├── di/            Hilt modullari
├── voice/         VoiceParser, SpeechEngine, Speaker
├── design/        tema va umumiy komponentlar
├── navigation/    AppShell (telefon/planshet), marshrutlar
└── feature/       dashboard, customers, debts, calendar, voice, sms, security, backup, settings, onboarding
```
Testlar: `app/src/test` — VoiceParserTest, DebtCalculatorTest (bo'lib to'lash bilan), CalcTest, MigrationSchemaTest (1→2→3).

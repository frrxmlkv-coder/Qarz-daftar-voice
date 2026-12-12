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

## 2-bosqich — tayyor
| Bo'lim | Imkoniyatlar |
|---|---|
| Savdo (POS) | Mahsulot tanlash yoki shtrix-kod skaneri, kg/litr uchun kasr miqdor, chegirma, naqd / karta / nasiya / aralash to'lov. Nasiya qismi mijoz qarziga avtomatik qo'shiladi. Hammasi bitta tranzaksiyada |
| Chek | Chek ko'rinishi, PDF (80 mm) yaratish va ulashish |
| Qaytarish | Qisman qaytarish, chegirma ulushi hisobga olinadi, naqd yoki nasiyadan ayirish, tovar omborga qaytadi |
| Mahsulotlar | Nomi, shtrix-kod, kategoriya, birlik, tannarx/sotuv narxi, ustama, minimal qoldiq, yetkazib beruvchi, yaroqlilik muddati, arxiv |
| Ombor | Kirim (o'rtacha tannarx), chiqim, inventarizatsiya, harakatlar tarixi va qoldiqni tarix bo'yicha tekshirish, kam qolgan/tugagan/muddati yaqin ro'yxatlari, ombor qiymati |
| Hisobot | Savdo tarixi: bugun/kecha/7/30 kun, sof savdo, foyda, naqd/karta/nasiya, qaytarishlar |
| Ovoz | «10 dona non sotildi, bittasi 5 ming so'm», «Bugun 2 million so'mlik savdo qildim», «Bugungi foydamni hisobla» |
| Kirish ekrani | Professional PIN ekrani: salomlashish, animatsiya, vibratsiya, barmoq izi, bloklash taymeri, oson PIN'lardan himoya, skrinshotdan himoya |
| Ovoz sozlamalari | Google ovoz xizmatiga to'g'ridan-to'g'ri ulanish (Samsung va boshqalarda o'zbek tili muammosi hal qilingan), javob ovozini, tezlik va ohangni tanlash |
| Avtomatik SMS | Sozlamada yoqilsa: bir tugma bilan yuborish, har kuni 09:00 da muddati o'tgan/yaqin qarzdorlarga eslatma (kuniga ≤25 ta, takrorlanishdan himoya) |

Baza 1→2 versiyaga ma'lumot yo'qotmasdan ko'chiriladi (migratsiya Room sxemasiga test bilan tekshiriladi).

## Keyingi bosqichlar
Kassalar · daromad/xarajat, budjet · hisobotlar va PDF/Excel eksport · xodimlar, rollar, bir nechta do'kon · to'lov jadvali (bo'lib to'lash) · mijoz rasmlari/hujjatlari · interfeysni ruschaga tarjima.

## Cheklovlar va tashqi sozlash talab qiladiganlar
- **Ovozni tanish** telefondagi Google nutq xizmatidan foydalanadi. O'zbek tili uchun oflayn paket bo'lmasa, internet kerak. Boshqa barcha funksiyalar internetsiz ishlaydi. Dvigatel `SpeechEngine` interfeysi orqali almashtiriladi.
- **SMS:** standart rejimda SMS ilovasi ochiladi. «Avtomatik yuborish» SEND_SMS ruxsatini talab qiladi — APK orqali o'rnatishda ishlaydi, Google Play'ga chiqarishda esa Google'dan alohida ruxsat (deklaratsiya) olish kerak.
- **Shtrix-kod skaneri** Google Play xizmatlari orqali ishlaydi; birinchi ishga tushishda modul yuklanadi (internet kerak).
- **Ovozli javob** telefonda o'zbek yoki rus TTS ovozi o'rnatilgan bo'lsa ishlaydi.
- **Imzo:** `app/qarzdaftar-test.jks` faqat sinov uchun. Google Play'ga chiqarishdan oldin o'z maxfiy kalitingizni yarating.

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
Testlar: `app/src/test` — VoiceParserTest, DebtCalculatorTest, SaleMathTest, MigrationSchemaTest.

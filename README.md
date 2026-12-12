# Qarz Daftar — ovozli qarz daftari

Do'konlar uchun Android ilova: mijozlar qarzini **ovoz bilan** yozib boradi.
Kotlin + Jetpack Compose + Room. Internet kerak emas (ovozni tanish uchun telefondagi Google xizmati ishlatiladi).

## Imkoniyatlar
- 🎤 **Ovozli buyruqlar** (o'zbekcha, lotin va kirill):
  - «Alisherga 50 ming qarz yoz» → qarz
  - «Dilnoza opa bir yarim million oldi» → qarz
  - «Alisher 20 ming to'ladi» / «Sardordan 100 ming oldim» → to'lov
  - «Alisherning qarzi qancha?» → javobni aytadi va mijozni ochadi
- Saqlashdan oldin tasdiqlash oynasi: ism, summa, turini tuzatish mumkin
- Mavjud mijozni qo'shimchalar bilan ham taniydi («Alisherga», «Alisherdan», «Alisherning»)
- Yangi ism aytilsa — mijoz avtomatik qo'shiladi
- Jami qarz, qarzdorlar soni, qidiruv
- Mijoz sahifasi: tarix, qo'lda qarz/to'lov qo'shish, tezkor summalar (10k, 50k…)
- Qo'ng'iroq, SMS eslatma, hisobotni ulashish
- Yozuvni o'chirish (bosib turish) va «Qaytarish»
- Ovozli javob (telefonda o'zbek yoki rus TTS bo'lsa)
- Qorong'i rejim

## APK olish (kompyutersiz)
1. Shu papkadagi hamma faylni GitHub repozitoriyaga yuklang.
2. **Actions** bo'limida «APK yig'ish» avtomatik ishga tushadi (~5 daqiqa).
3. Tugagach, pastdagi **Artifacts → QarzDaftar-APK** ni yuklab oling va `app-debug.apk` ni telefonga o'rnating.

## Android Studio'da
Papkani oching → Gradle sinxronlanadi → ▶ Run.

## Tuzilishi
```
app/src/main/java/uz/qarzdaftar/voice/
├── MainActivity.kt          ekranlar, ovozni ishga tushirish
├── data/                    Room: mijozlar, yozuvlar, qoldiq hisobi
├── voice/VoiceParser.kt     o'zbekcha buyruq + son tahlilchisi
├── voice/Speech.kt          ovoz tanish va ovozli javob
└── ui/                      bosh sahifa, mijoz sahifasi, oynalar
```
Ovoz tahlilchisi testlari: `app/src/test/.../VoiceParserTest.kt`.

## Eslatma
Ovozni tanish uchun telefonda **Google** ilovasi va o'zbek tili kerak
(Sozlamalar → Google → Ovoz → Til → O'zbek).

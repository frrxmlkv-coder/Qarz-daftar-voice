# Google Play'ga joylash bo'yicha qo'llanma

## 1. Yig'ilgan fayllar
GitHub → Actions → oxirgi muvaffaqiyatli yig'ish → Artifacts:
- **QarzDaftarPro-GooglePlay-AAB** — Play Console'ga yuklanadigan `.aab` fayl (SEND_SMS ruxsatisiz, API 36).
- **QarzDaftarPro-APK** — to'g'ridan-to'g'ri tarqatish uchun (SIM-kartadan avtomatik SMS bilan).

AAB maxfiy yuklash kaliti bilan imzolanishi uchun repo Settings → Secrets → Actions'da quyidagilar bo'lishi kerak:
`UPLOAD_KEYSTORE_BASE64`, `UPLOAD_STORE_PASSWORD`, `UPLOAD_KEY_ALIAS`, `UPLOAD_KEY_PASSWORD`.
Majburiy: `UPLOAD_KEYSTORE_BASE64` va `UPLOAD_STORE_PASSWORD`. `UPLOAD_KEY_ALIAS` (standart `qarzdaftar`) va `UPLOAD_KEY_PASSWORD` (standart — store paroli) ixtiyoriy. Ular bo'lmasa CI release build'ni **xato bilan to'xtatadi** — imzosiz yoki sinov kaliti bilan fayl chiqmaydi. Shu kalit to'g'ridan-to'g'ri tarqatiladigan APK'ni ham imzolaydi.

## 2. Play Console hisobi
1. play.google.com/console — 25 $ bir martalik to'lov, shaxsiy hisob.
2. Shaxsni tasdiqlash (pasport) va telefon raqami.
3. Yangi shaxsiy hisoblar uchun: **yopiq test — kamida 12 tester, 14 kun**, keyin ishlab chiqarishga ruxsat so'raladi.

## 3. Do'kon sahifasi
**Nomi:** Qarz Daftar Pro — ovozli qarz daftari

**Qisqa tavsif (80 belgi):** Do'kon uchun qarz daftari, kassa va ombor: ovoz bilan, internetsiz.

**To'liq tavsif:**
Qarz Daftar Pro — do'kon va kichik biznes uchun qog'oz daftar, kassa va ombor o'rnini bosuvchi ilova.
• Ovoz bilan ishlang: «Alisherga 50 ming qarz yoz», «2 ta kola sotildi», «kola qancha qoldi», «bugungi foyda» (o'zbek lotin/kirill va rus tili).
• Qarz daftari: muddatlar, bo'lib to'lash, foizli qarzlar, akt-sverka, SMS eslatma.
• Savdo (kassa): naqd, karta, nasiya, aralash to'lov, chegirma, shtrix-kod, chek PDF, tovar qaytarish.
• Ombor: qoldiq, kirim-chiqim, inventarizatsiya, kam qolgan tovar eslatmasi.
• Kassa va moliya: naqd va karta qoldig'i, xarajatlar, foyda-zarar hisoboti.
• Xodimlar: sotuvchi o'z PIN-kodi bilan kiradi va faqat ruxsat berilgan ishlarni qiladi; kim nima qilgani yoziladi.
• Mijozlar reytingi: ko'p xarid qilganlar, uzoq kelmaganlar.
• PDF va Excel hisobotlar: savdo, tovarlar, foyda, ombor, kassa, qarzdorlar.
• Eski qo'lda yozilgan daftarni suratdan ko'chirish.
• Ma'lumotlar faqat telefoningizda, shifrlangan (AES-256); PIN-kod, zaxira nusxa, ma'lumotlarni tekshirish.
• Internetsiz ishlaydi.

**Ruscha (qo'shimcha til):**
Qarz Daftar Pro — тетрадь долгов, касса и склад для магазина. Голосовые команды («продано 2 колы», «сколько осталось сахара»), продажи наличными/картой/в долг, учёт склада, расходы и прибыль, сотрудники с правами доступа, отчёты PDF/Excel, SMS-напоминания. Данные зашифрованы и хранятся только на телефоне, работает без интернета.

**Kategoriya:** Biznes. **Kontakt email:** (o'zingizniki).

**Grafika:** ikonka 512×512, banner 1024×500, kamida 2 ta telefon skrinshoti.

## 4. Maxfiylik siyosati
`docs/privacy.html` — GitHub Pages yoqilsa manzili:
https://frrxmlkv-coder.github.io/qarz-daftar-voice/privacy.html

## 5. Data safety (Ma'lumotlar xavfsizligi) javoblari
- Ma'lumot to'playsizmi yoki ulashasizmi? — **Yo'q** (hamma narsa telefonda qoladi).
- Istisno: foydalanuvchi Eskiz.uz'ni yoqsa, SMS matni va raqam Eskiz.uz'ga yuboriladi — bu foydalanuvchi so'rovi bilan bo'ladigan uzatish; Play qoidasiga ko'ra «foydalanuvchi boshlagan uzatish» deb belgilanadi.
- Ma'lumotlar shifrlanganmi? — **Ha.**
- Foydalanuvchi ma'lumotni o'chira oladimi? — **Ha** (ilova ichida va ilovani o'chirish orqali).

## 6. Kontent reytingi va maqsadli auditoriya
- So'rovnomada: zo'ravonlik, qimor va h.k. — yo'q.
- Maqsadli yosh: 18+.
- Reklama: yo'q.

## 7. Ruxsatlar deklaratsiyasi
- Mikrofon — ovozli buyruqlar uchun.
- Kamera — chek/daftar rasmini olish uchun (shtrix-kod skaneri Google Play xizmatlari orqali, alohida ruxsatsiz).
- Bildirishnomalar — muddat va kam qolgan tovar eslatmalari.
- SMS ruxsati Play versiyasida **yo'q**, shuning uchun SMS deklaratsiya formasi kerak emas.

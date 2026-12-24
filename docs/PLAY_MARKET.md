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

**Qisqa tavsif (80 belgi):** Do'kon uchun qarz daftari: ovoz bilan yozing, SMS eslatma, hisobotlar.

**To'liq tavsif:**
Qarz Daftar Pro — do'kon va tadbirkorlar uchun qog'oz daftar o'rnini bosuvchi ilova.
• Ovoz bilan yozing: «Alisherga 50 ming qarz yoz» — ilova o'zi tushunadi (o'zbek lotin/kirill va rus tili).
• Qo'lda yozilgan eski daftarni suratga olib, qarzlarni bir zumda ko'chiring.
• Muddatlar, bo'lib to'lash jadvali, foizli qarzlar.
• Qarzdorga SMS eslatma — tayyor shablonlar bilan.
• PDF va Excel hisobotlar, akt-sverka.
• Kalkulyator va Markaziy bank dollar kursi.
• Ma'lumotlar faqat telefoningizda, shifrlangan; PIN-kod va barmoq izi bilan himoya.
• Internetsiz ishlaydi.

**Ruscha (qo'shimcha til):**
Qarz Daftar Pro — электронная тетрадь долгов для магазинов. Записывайте долги голосом, переносите старую тетрадь по фото, отправляйте SMS-напоминания, получайте отчёты PDF/Excel. Данные зашифрованы и хранятся только на телефоне.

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
- Kamera — chek/daftar rasmini olish uchun.
- SMS ruxsati Play versiyasida **yo'q**, shuning uchun SMS deklaratsiya formasi kerak emas.

# Qarz Daftar Pro — kod auditi (2026-12-24)

Biznes boshqaruv tizimiga (BMS) o'tishdan oldingi holat. Manba: `main` @ `f78bb14`.

## Umumiy ko'rinish

| Ko'rsatkich | Qiymat |
|---|---|
| Kotlin fayllar | 73 (main) + 7 (test) |
| Kod hajmi | ~10 800 qator |
| Arxitektura | MVVM, Hilt, Room + SQLCipher, Compose, WorkManager |
| Baza versiyasi | 3 (migratsiyalar 1→2, 2→3) |
| Unit testlar | 98 ta, hammasi o'tadi (CI) |
| Instrumental testlar | yo'q |
| Build | CI'da APK (direct debug/release) + AAB (play) |

## Ishlayotgan modullar

Dashboard, mijozlar (guruhlar, arxiv), qarz va to'lovlar (bo'lib to'lash, qaytarish/reversal, `requestId` bilan takrordan himoya, tranzaksiyalar), kalendar, ovozli yordamchi (uz/ru), SMS (SIM va Eskiz, shablonlar, jurnal), hisobotlar (PDF/XLSX), daftarni rasmdan import (ML Kit, offline), kalkulyator, valyuta kursi, PIN/biometrika, zaxira/tiklash, audit jurnali, uz/ru interfeys.

## Topilmalar

### Tayyor, lekin ishlatilmayapti
Bazada **mahsulot, ombor harakati, savdo, savdo qatori, qaytarish** jadvallari bor (1→2 migratsiya), lekin ularni ishlatadigan repository, use-case yoki ekran yo'q (faqat zaxira nusxaga kiradi). Mahsulot/ombor/POS bosqichi shu jadvallar ustiga quriladi — sxemani qayta yaratish shart emas.

### Yo'q modullar
Kassa va hisoblar, daromad/xarajat, foyda-zarar, yetkazib beruvchilar va xarid, xodimlar va rollar, filiallar, server va sinxronlash.

### Xavf va kamchiliklar (muhimlik tartibida)

| # | Muammo | Xavf |
|---|---|---|
| 1 | Sinov imzo kaliti (`qarzdaftar-test.jks`) va paroli public repoda; `direct` APK shu bilan imzolanadi | Yuqori |
| 2 | Play varianti maxfiy kalit bo'lmasa jimgina sinov kalitiga o'tadi | Yuqori |
| 3 | Room sxema fayllari (`app/schemas/*.json`) git'da saqlanmaydi — eski versiyalardan haqiqiy migratsiya testini yozib bo'lmaydi | O'rta |
| 4 | Migratsiya testi faqat SQL matnini solishtiradi, haqiqiy ma'lumot ko'chishini tekshirmaydi | O'rta |
| 5 | Repository/use-case darajasida (tranzaksiya, takror, reversal) avtomatik test yo'q | O'rta |
| 6 | CI action'lari eskirgan (Node 20, `setup-java@v4`) | Past |

## Rivojlantirish tartibi

1. Mavjud funksiyalarni mustahkamlash — yuqoridagi 1–6.
2. Mahsulot va ombor.
3. POS savdo.
4. Kassa va moliya.
5. CRM va xodimlar.
6. Ovoz va SMS (mahsulot/savdo buyruqlari).
7. Server va ko'p filialli tizim — server tanlovi talab qilinadi.
8. Hisobotlar va xavfsizlik.
9. Yakuniy test va release.

Har bir bosqich: o'zgargan fayllar, funksiyalar, test va build natijasi, qolgan muammolar — `docs/PROGRESS.md` ga yoziladi.

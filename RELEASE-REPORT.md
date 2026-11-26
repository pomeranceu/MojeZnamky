# RELEASE REPORT – Moje Známky 1.0.1 (versionCode 21)

Datum: 26. 11. 2026 · Větev: `release/1.0.1` (GitHub `rebelscorestudio/MojeZnamky`, private)

## 1. Stav zdrojového kódu
- Zdroj pravdy: GitHub repozitář `MojeZnamky` (novější než lokální `AndroidStudioProjects\MojeZnamky`,
  obsahuje widget Novinky, budík oznámení, změny rozvrhu, `GradeAverage`, `TimetableDigest`).
- Java, jedna aktivita (`MainActivity.java`, ~10 600 řádků), `NotificationJobService`, `SecurePreferences`,
  `NewsWidget`, `NotificationAlarmReceiver`, `TimetablePdfExporter`.
- AGP 9.4.1, Gradle 9.6.0, JDK 21, compileSdk/targetSdk 37 (požadavek Play ≥ 36 splněn), minSdk 26.
- Lokální starý projekt dostal Git s baseline commitem (nic se v něm dál nemění).

## 2. Provedené opravy
1. **Pád na Androidu 8–11**: `JobInfo.Builder.setExpedited()` (API 31) se volal bez kontroly verze →
   `NoSuchMethodError` v budíku kontroly oznámení. Opraveno kontrolou `SDK_INT >= S` (lint NewApi).
2. **Odkaz na zásady ochrany osobních údajů v aplikaci** (Nastavení) – vyžaduje pravidlo Google Play User Data.
3. versionCode 20 → **21**, versionName 1.0.0 → **1.0.1**.
4. Zásady ochrany osobních údajů – viz bod 6.

## 3. Buildy a testy
| Krok | Výsledek |
|---|---|
| Gradle sync + clean build | OK |
| Unit testy (`test`) | **21/21 OK** (GradeAverage 5, NotificationDedupe 4, SchoolSearchMatcher 8, TimetableDigest 3, Example 1) |
| Android Lint (release) | 0 chyb (původně 1 – opraveno), 129 varování (hlavně SetTextI18n, ObsoleteSdkInt – nekritické) |
| `bundleRelease` | OK → `releases/MojeZnamky-1.0.1-vc21-UNSIGNED.aab` (3,9 MB, SHA-256 `53b39948…18ace9`) |
| Instalace / testy na emulátoru | **NEPROVEDENO** – emulátor nejde spustit: ve Windows není zapnutá HW virtualizace (WHPX) |
| Funkční testy (přihlášení, známky, rozvrh, absence, zprávy, oznámení, režimy, offline, export) | **NEPROVEDENO** – chybí zařízení/emulátor a testovací školní účet |

## 4. Verze
versionName **1.0.1**, versionCode **21**, package `cz.bakaprumery.app`.
AAB **není podepsaný** – build nemá signing config a heslo k upload keystore nemám. Keystore
(`C:\Users\venca\Music\MojeZnámky`) nebyl měněn ani přesunut.

## 5. Zabezpečení (audit kódu)
- Tokeny, uživatelské jméno, profil, cache známek/rozvrhu/zpráv, data widgetu: AES-256-GCM, klíč v Android Keystore.
  Při odhlášení se data smažou a klíč se odstraní (`clearAccountData`, `deleteKey`).
- Heslo se neukládá. Pouze HTTPS (`usesCleartextTraffic=false`), chyby SSL ve WebView → `cancel()`.
- WebView: zakázán přístup k souborům, mixed content zakázán, JS bridge odstraněn; cookies mazány při odhlášení.
- Zálohy vypnuty (`allowBackup=false`, pravidla vylučují vše).
- Oznámení `VISIBILITY_PRIVATE` – na zamčené obrazovce bez obsahu.
- Export PDF/JPG přes `ACTION_CREATE_DOCUMENT` (uživatel volí místo), dočasné soubory v `cacheDir`.
- Externí hosty v kódu: školní server (volí uživatel), `sluzby.bakalari.cz` (katalog škol), `svatkyapi.cz` (jen datum).
  Žádné jiné servery, žádná analytika ani reklamy.
- Drobnosti: výchozí server `https://znamky.panska.cz` je skutečná škola (jen předvyplnění);
  logy neobsahují tokeny ani hesla.

## 6. GDPR a zásady ochrany soukromí
- Obě URL fungují přes HTTPS (200).
- `index.html` (adresa pro Play) **byl v rozporu s kódem**: tvrdil, že cache nejsou šifrovány, a neuváděl
  `sluzby.bakalari.cz` ani `svatkyapi.cz`. Opraveno ve větvi **`policy-update-1.0.1`** (index = podrobné zásady,
  doplněny změny rozvrhu a widget, odstraněna zmínka „verze 1.8“). **Nezveřejněno – čeká na sloučení do `main`.**
- Provozovatel uveden jako „Fyzická osoba“: čl. 13 odst. 1 písm. a) GDPR vyžaduje totožnost správce.
  Riziko je nízké, protože RebelsCore data na svůj server nepřijímá (zpracování probíhá v zařízení),
  ale pokud by byl provozovatel považován za správce, anonymní označení **nemusí stačit**. Rozhodnutí je na
  provozovateli (případně právník). Google Play sám jméno v zásadách nevyžaduje, stačí kontakt.

## 7. Data Safety a deklarace
Připraveno v `play/APP_CONTENT_CS.md` (Data safety, App access, Target audience, Content rating, Permissions, Ads).
Ve Play Console **nevyplněno** – nemám přihlášenou relaci.

## 8. Interní a uzavřené testování
Nezjištěno – Play Console v prohlížeči není přihlášená. Podle zadání: interní vydání „1.0.0 – První testovací verze“,
seznam „Test 1“, 1 tester. Pokud jde o osobní účet založený po 13. 11. 2023: potřeba **≥ 12 skutečných testerů**
v uzavřeném testu **14 dní nepřetržitě** → aktuálně chybí **11 lidí**.

## 9. Produkční přístup
Nezjištěno (bez přístupu do Play Console). Pravděpodobně ještě nesplněn – viz bod 8.

## 10. Produkční vydání
Neodesláno.

## 11. Odkaz na Google Play
Zatím neexistuje veřejně dostupná stránka.

## 12. Zbývající překážky (musí udělat člověk)
1. Sloučit `policy-update-1.0.1` → `main` v `moje-znamky-privacy` (zveřejní opravené zásady).
2. Podepsat AAB: Android Studio → Build → Generate Signed App Bundle → existující keystore → release
   (nebo přidat `keystore.properties` mimo Git).
3. Přihlásit Play Console (v prohlížeči) – ověřit typ účtu, datum založení a upozornění.
4. Zajistit 12 skutečných testerů na 14 dní (uzavřený test), potom požádat o produkční přístup.
5. Zajistit demonstrační školní účet pro recenzi Google (nesmí to být osobní účet).
6. Rozhodnout cílovou věkovou skupinu (pod 13 let = pravidla Families).
7. Pořídit screenshoty s fiktivními daty a dodat hlavní grafiku 1024×500 (není v pracovním prostředí).
8. Pro testy na emulátoru zapnout ve Windows „Platforma hypervisoru Windows“ (vyžaduje restart), nebo připojit telefon s USB laděním.
9. Rozhodnout o uvedení provozovatele v zásadách (bod 6).

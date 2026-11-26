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
5. **Hledání škol**: zkratka (ZŠ, SPŠ) se už netvoří přes části názvu oddělené čárkou
   („ZŠ“ falešně nacházelo „Gymnázium Zlín, Školní 1“). Ověřeny SPŠ, ZŠ, SOŠ a SOU, VOŠ; +5 testů.
6. **Podepisování**: `signingConfigs.upload` čte `keystore.properties` (v .gitignore; šablona
   `keystore.properties.example`, alias `mojeznamky`). `scripts/build-signed-aab.ps1` sestaví AAB,
   ověří `jarsigner -verify` a porovná SHA-256 certifikátu s původním upload klíčem.
7. Poznámky k vydání: `play/RELEASE_NOTES_1.0.1.md`; testování a demo účet: `play/TESTING_CS.md`.

## 3. Buildy a testy
| Krok | Výsledek |
|---|---|
| Gradle sync + clean build | OK |
| Unit testy (`test`) | **26/26 OK** (GradeAverage 5, NotificationDedupe 4, SchoolSearchMatcher 13, TimetableDigest 3, Example 1) |
| Android Lint (release) | 0 chyb (původně 1 – opraveno), 129 varování (hlavně SetTextI18n, ObsoleteSdkInt – nekritické) |
| `bundleRelease` | OK → `releases/MojeZnamky-1.0.1-vc21-UNSIGNED.aab` (3,9 MB, SHA-256 `53b39948…18ace9`) |
| Instalace / testy na emulátoru | **NEPROVEDENO** – emulátor nejde spustit: ve Windows není zapnutá HW virtualizace (WHPX) |
| Funkční testy (přihlášení, známky, rozvrh, absence, zprávy, oznámení, režimy, offline, export) | **NEPROVEDENO** – chybí zařízení/emulátor a testovací školní účet |

## 4. Verze
versionName **1.0.1**, versionCode **21**, package `cz.bakaprumery.app`.
Nejvyšší známý versionCode v Play: 20 (ověřit v Play Console → App bundle explorer).
Upload keystore `C:\Users\venca\Music\MojeZnámky`: PKCS12, 1 klíč `mojeznamky`, vytvořen 20. 10. 2026 – nezměněn.
Certifikát AAB vc20 nahraného do Play: SHA-256
`33:03:8A:27:A9:5B:B6:C4:66:EB:19:78:FA:FB:92:98:E7:9E:EC:CD:47:12:C8:A5:A9:83:FF:73:DB:9B:DD:C7`.
**Podepsaný AAB zatím nevznikl** – potřebuje hesla v `keystore.properties` (zadává člověk);
pak `scripts/build-signed-aab.ps1` vše ověří. Nový klíč nebyl vytvořen.
Závislosti (appcompat 1.6.1, material 1.10.0…) jsou starší, ale funkční; bez testu na zařízení je
záměrně neaktualizuji.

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
  `sluzby.bakalari.cz` ani `svatkyapi.cz`. Opraveno a **zveřejněno** (sloučeno do `main`, ověřeno na GitHub Pages 26. 11. 2026, verze dokumentu 1.2):
  index = podrobné zásady, doplněny změny rozvrhu a widget, odstraněna zmínka „verze 1.8“.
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
1. ~~Sloučit opravené zásady~~ – hotovo.
2. Podepsat AAB: Android Studio → Build → Generate Signed App Bundle → existující keystore → release
   (nebo přidat `keystore.properties` mimo Git).
3. Přihlásit Play Console (v prohlížeči) – ověřit typ účtu, datum založení a upozornění.
4. Zajistit 12 skutečných testerů na 14 dní (uzavřený test), potom požádat o produkční přístup.
5. Zajistit demonstrační školní účet pro recenzi Google (nesmí to být osobní účet).
6. Rozhodnout cílovou věkovou skupinu (pod 13 let = pravidla Families).
7. Pořídit screenshoty s fiktivními daty a dodat hlavní grafiku 1024×500 (není v pracovním prostředí).
8. Pro testy na emulátoru zapnout ve Windows „Platforma hypervisoru Windows“ (vyžaduje restart), nebo připojit telefon s USB laděním.
9. Rozhodnout o uvedení provozovatele v zásadách (bod 6).

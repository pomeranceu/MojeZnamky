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
   `keystore.properties.example`, alias `mojeznamky`). `scripts/sign-release.ps1` sestaví AAB,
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
**Podepsaný AAB (26. 11. 2026, 04:36):** `releases/MojeZnamky-1.0.1-vc21-signed.aab` (3 934 499 B,
SHA-256 `6ae24bb53f4a8cb70d5a415e29dba561da4417c3e49cb0e701ac66b5e4ad373c`), mapping `…-vc21-mapping.txt`.
Ověřeno: `jarsigner` „jar verified.“, certifikát = původní upload klíč (SHA-256 výše), z AAB přečteno
`cz.bakaprumery.app`, versionCode 21, versionName 1.0.1; build včetně 26/26 testů úspěšný; v logu žádná hesla.
Hesla zadal člověk do lokálního okna skriptu `scripts/sign-release.ps1`. Nový klíč nebyl vytvořen.
Předchozí „nepodepsaný“ výsledek: šlo o starý testovací build; původní skript končil předčasně kvůli
`ErrorActionPreference=Stop` v PowerShellu 5.1 (opraveno, viz commit 1d67795).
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

## 7. Data Safety a deklarace (ověřeno v Play Console 26. 11. 2026)
Všechny deklarace v Obsahu aplikace jsou vyplněné (karta „Vyžaduje pozornost“ je prázdná).
| Položka | Stav v Console | Soulad s kódem |
|---|---|---|
| Zásady ochrany soukromí | `https://rebelscorestudio.github.io/moje-znamky-privacy/` | OK (verze 1.2 zveřejněna, odkaz i v aplikaci od 1.0.1) |
| Zabezpečení údajů | Shromažďuje: ID uživatelů, Jiné zprávy v aplikaci; nesdílí; šifrováno při přenosu; účty nelze vytvořit, přihlášení účty vytvořenými školou; žádost o smazání: Ne | OK – známky/rozvrh se jen stahují ze školního serveru, ze zařízení neodcházejí, proto nejsou „shromažďované“ |
| Cílové publikum | 6–17 let → platí zásady pro rodiny | Aplikace je splňuje (bez reklam, analytiky a SDK třetích stran) |
| Přihlašovací údaje (App access) | Omezený přístup: Ano; záznam „Demo account (pending)“ se zástupnými hodnotami | **Chybí demo účet** – viz bod 12 |
| Reklamy, zdravotní/finanční/úřední aplikace, inzertní ID | vyplněno | OK |
| Kategorie | Vzdělávání | OK |
**8 změn není odesláno ke kontrole** (Přehled publikování) – záměrně neodesláno, dokud nebude vyřešen demo účet.

### Záznam v obchodě – změny provedené v Console (uloženo jako koncept, neodesláno)
- Úplný popis: oprava překlepu „přináší přemohl byhled“ → „přináší přehled“; řádek „Orientační predikce
  výsledného hodnocení“ nahrazen „Vlastní známky ukážou, jak by se změnil průměr“ (predikce známky v kódu
  není, existuje jen predikce absence); doplněno „Upozornění na změny v rozvrhu“ a „Widget Novinky“.
- Screenshoty (koncept uložen 26. 11. 2026): **5 snímků telefonu** – Menu, Zprávy (původní, bez osobních
  údajů) a anonymizované `02-znamky.png` (fiktivní průměry), `04-absence.png` (fiktivní absence),
  `05-nastaveni.png` (server `bakalari.example.com`, účet `demo.zak`) nahrané přes Claude v Chromu.
  Bez duplicit; snímky se skutečnými daty v záznamu nejsou. Pozn.: v knihovně podkladů Console zůstávají
  starší oříznuté originály (nejsou v záznamu a nejsou veřejné) – lze je smazat ručně.
- Ikona 512×512 a hlavní grafika 1024×500 jsou nahrány. Krátký popis (53 znaků) ponechán.
- Web v záznamu: `https://moje-znamky.cz` – ověřeno HTTPS 200. Kontaktní e-mail: rebelscore.studio@gmail.com.
- Hodnocení obsahu IARC: Dokončeno (18. 11. 2026).

## 8. Interní a uzavřené testování (ověřeno)
- Typ účtu: **osobní**, status obchodníka: neobchodnický subjekt. Datum založení Console nezobrazuje,
  ale Panel aplikace požadavek uzavřeného testu přímo vyžaduje → účet spadá pod pravidlo pro účty po 13. 11. 2023.
- Interní testování: „1.0.0 – První testovací verze“ (vc 20) – **Dostupné interním testerům**, plné vydávání.
- Nahrané balíčky: vc 19 (1.8, neaktivní), vc 20 (1.0.0, aktivní). Nejvyšší versionCode = 20 → 21 je správně.
- Uzavřené testování – Alpha (ověřeno 26. 11. 2026): kanál **Neaktivní**, vydání **1.0.1 = Koncept**,
  země **Česko** (1 země/oblast, uloženo), seznam „Test 1“ **přiřazen**, kontakt pro zpětnou vazbu
  rebelscore.studio@gmail.com. Úkoly kanálu: 3 ze 4 hotové (zbývá náhled a odeslání ke kontrole).
- **Testeři: v seznamu „Test 1“ je 1 uživatel → chybí nejméně 11 skutečných testerů** (doporučeno 13–14
  kvůli rezervě), pak 14 dní nepřetržitého testu. Žádné e-maily nebyly přidány ani vymyšleny.
  Instrukce: `play/TESTERS_GUIDE_CS.md`; opt-in odkaz (funkční po spuštění testu):
  https://play.google.com/apps/testing/cz.bakaprumery.app

## 9. Produkční přístup
Nesplněn – „Požádat o přístup k produkční verzi“ je dostupné až po 14denním uzavřeném testu s ≥ 12 testery.

## 10. Produkční vydání
Produkce: Neaktivní. Aplikace zatím nebyla odeslána ke kontrole.

## 11. Odkaz na Google Play
Zatím neexistuje veřejná stránka (po publikaci: https://play.google.com/store/apps/details?id=cz.bakaprumery.app).

## 12. Zabezpečení klíčů a GitHubu (kontrola 26. 11. 2026)
- `keystore.properties` je v `.gitignore` (ověřeno `git check-ignore`) a v repozitáři ani historii není.
- V Gitu nejsou žádné `.jks`/`.keystore`/`.aab`/`.apk`/`local.properties`; sken historie nenašel hesla ani klíče.
- Repozitář `MojeZnamky` je soukromý (anonymně 404).
- Veřejný repozitář `moje-znamky-privacy`: aktuální verze je anonymní, ale **historie** (commit 2a7b139)
  obsahuje křestní jméno provozovatele. Odstranění by vyžadovalo přepis historie a force push – nedělám
  (zakázáno zadáním); případně řešit smazáním a novým založením repozitáře.

## 13. Zbývající úkoly pro člověka
Hotovo: podepsaný AAB vc21, vydání 1.0.1 jako koncept v Alpha, země Česko, screenshoty, žádost o demo účet
(koncept `play/DEMO_ACCOUNT_REQUEST_EMAIL_CS.md`, neodesláno).

1. **Testeři (chybí ≥ 11):** dodat e-maily Google účtů skutečných lidí, kteří souhlasí s testováním
   (Android 8+, vlastní účet Bakalářů, ochota mít aplikaci 14 dní). Přidat do Play Console → Nastavení →
   Skupiny testerů → „Test 1“, rozeslat `play/TESTERS_GUIDE_CS.md`.
2. **Demo účet:** odeslat žádost `play/DEMO_ACCOUNT_REQUEST_EMAIL_CS.md` správci školy (doplnit adresáta),
   přiložit `play/DEMO_ACCOUNT_ADMIN_CS.md`; po získání vyplnit záznam „Demo account (pending)“ v App access.
   Změnit heslo k osobnímu školnímu účtu (bylo dříve uložené u Googlu).
3. **Až budou body 1–2 splněné:** se souhlasem provozovatele náhled vydání → odeslat ke kontrole
   (spolu s čekajícími změnami v Přehledu publikování) → spustit uzavřený test.
4. Po 14 dnech testu požádat o produkční přístup.
5. Testy na zařízení: zapnout „Platforma hypervisoru Windows“ (restart) nebo připojit telefon s USB laděním.
6. Rozhodnout o uvedení provozovatele v zásadách (bod 6).
7. Volitelně: smazat z knihovny podkladů Console staré oříznuté screenshoty se skutečnými daty.

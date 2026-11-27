# RELEASE REPORT – Moje Známky 1.0.1 (versionCode 21) a připravovaná 1.0.2 (versionCode 22)

Datum: 26. 11. 2026 · Větve: `release/1.0.1`, `feature/1.0.2-demo-multiaccount` (GitHub `rebelscorestudio/MojeZnamky`, private)

## 0. Verze 1.0.2 – demo režim a více účtů (větev `feature/1.0.2-demo-multiaccount`)
Stav: **hotovo, podepsaný AAB vytvořen a ověřen (26. 11. 2026, 21:37) a nahrán do Play Console** – uzavřené testování
Alpha: koncept vydání **„1.0.2“** (balíček 23 – dříve 22, poznámky cs-CZ z `play/RELEASE_NOTES_1.0.2.md`), balíček 21 z konceptu
odebrán (zůstává v knihovně artefaktů). Kanál Neaktivní, země Česko, nic neodesláno ke kontrole.
Play Console (26. 11. 2026, uloženo, neodesláno): URL zásad = https://moje-znamky.cz/ochrana-soukromi.html;
Přihlašovací údaje = „Demo mode - no login needed“ (jen pokyny k demo režimu, žádné jméno/heslo) –
demonstrační školní účet už není potřeba. Zbývá: ≥ 11 testerů, odeslání ke kontrole, 14 dní testu.

| **Podepsaný AAB 1.0.2 (vc24) – nová ikona aplikace (27. 11. 2026)** | |
|---|---|
| AAB | `releases/MojeZnamky-1.0.2-vc24-signed.aab` (3 600 222 B), SHA-256 `8ee44d27dbbd689637458a57bf5d368392e53b85d5240d39e75369db5c4e5b36`, jarsigner „jar verified.“, upload klíč `33:03:8A…DD:C7` |
| APK (web) | `releases/MojeZnamky-1.0.2-vc24.apk` (3 224 581 B), SHA-256 `d34ad7a337781fe5450ff278f197edf68d0b2e9c504163315f690e4b5475f91e`, podpis v2+v3 → https://moje-znamky.cz/download/moje-znamky-1.0.2-24.apk |
| Ikona | nová ikona od provozovatele: launcher (mipmapy, adaptivní, kulatá), `play/app-icon-512.png`, `play/feature-graphic-1024x500.png`, web (favicony, logo, og-image; obrázky `?v=3`) |
| Play Console | 27. 11. 2026 se souhlasem provozovatele **odesláno ke kontrole** (5 změn): Alpha „1.0.2 (24) – nová ikona“ + záznam v obchodě (ikona, hlavní grafika, úplný popis, snímky). Deklarace AI: ikona a hlavní grafika označeny jako vytvořené pomocí AI (snímky obrazovky ne). Stav: „Probíhá kontrola změn“ |
| Podepisování Play | Play App Signing: klíč aplikace `7B:E4:ED…` ≠ upload klíč → APK z webu a verze z Google Play se navzájem neaktualizují (nutná odinstalace) |

| **Nový podepsaný AAB 1.0.2 (vc23) – obsahuje úklid zdrojů** | |
|---|---|
| Soubor | `releases/MojeZnamky-1.0.2-vc23-signed.aab` (3 596 077 B), mapping `releases/…-vc23-mapping.txt` |
| SHA-256 | `7d23a1d6fd608786ebda0b9837286f61815641f88693a81ed176c8d63b470c24` |
| Podpis | `jarsigner` „jar verified.“, SHA256withRSA, certifikát = původní upload klíč (`33:03:8A…DD:C7`) |
| Obsah | `cz.bakaprumery.app`, versionCode **23**, versionName 1.0.2 (ověřeno z AAB přes aapt2) |
| Build | `clean test bundleRelease` bez hesel (testy 60/60), podepsáno ručně `jarsigner` v okně cmd |
| APK na webu | `releases/MojeZnamky-1.0.2-vc23.apk` (3 220 485 B, SHA-256 `cae55f2b…23390118`, podpis v2+v3, původní upload klíč) → https://moje-znamky.cz/download/moje-znamky-1.0.2.apk; web (tlačítko, verze, součet) aktualizován 26. 11. 2026, stará 1.8 zůstává na serveru |
| Play Console | nahráno 26. 11. 2026; koncept „1.0.2“ v Alpha nyní obsahuje **jen balíček 23** (22 odebrán z vydání, zůstává v knihovně artefaktů); uloženo jako koncept, nic neodesláno ke kontrole |

> Proč vc23: Play nepřijme druhý balíček se stejným versionCode (22 už je nahraný).
> Proč ne `scripts/sign-release.ps1`: Avast (AMSI kontrola PowerShellu) 26. 11. 2026 dvakrát ukončil okno
> skriptu během buildu a soubor skriptu smazal (Windows ho drží ve stavu „čeká na smazání“, obnoví se z gitu
> po restartu). Spolehlivý postup: `gradlew clean test bundleRelease` (bez hesel → nepodepsaný AAB), pak
> `jarsigner -keystore <keystore> -storetype PKCS12 -sigalg SHA256withRSA -digestalg SHA-256
> -signedjar …-signed.aab …-unsigned.aab mojeznamky` – heslo se zadává přímo do jarsigneru.

| Podepsaný AAB 1.0.2 | |
|---|---|
| Soubor | `releases/MojeZnamky-1.0.2-vc22-signed.aab` (3 948 874 B) |
| SHA-256 | `c4568dee2ada95e04fd106e7c5efeed5a5806ce84db548c2067545aca39d52c9` |
| Podpis | `jarsigner` „jar verified.“, certifikát = původní upload klíč (`33:03:8A…DD:C7`) |
| Obsah | `cz.bakaprumery.app`, versionCode 22, versionName 1.0.2; obsahuje demo, správu účtů, nové ikony a odkaz na moje-znamky.cz |
| Build | testy 60/60 OK, BUILD SUCCESSFUL; v logu žádná hesla; mapping v AAB = `releases/…-vc22-mapping.txt` |


**Úklid po vytvoření AAB vc22 (26. 11. 2026, jen v kódu – AAB v Console je starší)**
- Přidána jednobarevná ikona (`ic_louncher_monochrome`) pro tematické ikony Androidu 13+.
- Odstraněny duplicitní ikony menu z `drawable/` (zůstává `drawable-nodpi/`), nepoužívané výchozí
  `ic_launcher*` a omylem pojmenovaná složka `draweble-nodpi/` – APK je menší, vzhled beze změny.
- Záměrně synchronní `commit()` označeny `@SuppressLint("ApplySharedPref")`.
- Ověření: čistý build, unit testy 60/60, lint 0 chyb (varování 138 → 112). Na telefonu zatím neověřeno
  (nebyl připojen). Pro odeslání těchto změn je potřeba nový podepsaný AAB.

**Implementováno**
- Demo režim: „Vyzkoušet aplikaci bez přihlášení“ na přihlašovací obrazovce; lokální ukázkový server
  `DemoBackend` ve formátu API Bakalářů v3 → všechny obrazovky běží na skutečném kódu. Označení DEMO
  v záhlaví i na hlavní stránce, „Obnovit demo data“, „Ukončit demo režim“; po novém spuštění aplikace se otevře přihlášení s volbou dema (na přání provozovatele).
- Více účtů: Nastavení → „Změnit účet“ (seznam, stav přihlášení, AKTIVNÍ/DEMO, „+ Přidat účet“,
  „Odebrat“ s potvrzením). Přepnutí bez nového přihlašování.
- Zabezpečení relací: účet = SHA-256(server + jméno); vlastní SharedPreferences, vlastní klíč Keystore
  pro data i token; šifrovaný seznam účtů; hesla se neukládají; tokeny ani hesla se nelogují.
- Neplatná relace (HTTP 400/401 při obnově tokenu): účet se označí, nabídne se nové přihlášení jen pro něj.
- Pozadí: kontrola oznámení jen pro aktivní účet a zafixovaná na něj; po přepnutí se oznámení jiného
  účtu nezobrazí; přepnutí ruší oznámení, plán kontrol a cookies WebView; widget čte aktivní účet.
- Migrace: účet z verze ≤ 1.0.1 si ponechá `baka_preferences` a původní klíče (uživatel zůstane přihlášen).
- Verze: versionCode **22**, versionName **1.0.2**.

**Výsledky (26. 11. 2026)**
| Kontrola | Výsledek |
|---|---|
| Clean build (debug) | OK |
| Unit testy | **57/57 OK** (nové: AccountRegistry 15, DemoBackend 14, SessionError 2) |
| Android Lint (release) | 0 chyb; v nových souborech jen 2 varování ApplySharedPref (záměrný `commit()`) |
| Instrumentované testy na Samsung Galaxy S24 (SM-S921B, Android 17 / API 37) | **8/8 OK** (`AccountStoreInstrumentedTest` 7 + ukázkový 1): skutečný Android Keystore, migrace 1.0.1, kryptografická izolace účtů, odebrání, restart, šifrovaný seznam účtů |
| Ruční test na stejném telefonu (ladicí balíček `cz.bakaprumery.app.debug` vedle verze z Google Play) | viz tabulka níže |

**Ruční test na telefonu (26. 11. 2026)**
| Scénář | Výsledek |
|---|---|
| Aktualizace 1.0.1 → 1.0.2 s přihlášeným skutečným účtem | OK – bez výzvy k přihlášení, data čitelná, vznikl šifrovaný seznam účtů, `baka_preferences` beze změny |
| Demo: Známky, Rozvrh (zrušená hodina), Zprávy, Absence, Pololetí, označení DEMO | OK |
| Demo: přečtení zprávy (odznak 3 → 2) a „Obnovit demo data“ (zpět 3) | OK |
| Demo: omluvenka – formulář, potvrzení, simulované odeslání, historie | OK – nic neodešlo |
| Demo → skutečný účet a zpět, restart aplikace (aktivní účet zůstane) | OK – bez nového přihlášení |
| Seznam účtů (stav „Přihlášen“, AKTIVNÍ/DEMO) a dialog „+ Přidat účet“, katalog škol z dema | OK |
| Vypršelé přihlášení – výzva „Přihlásit se znovu“ jen pro daný účet | OK (simulováno příznakem) |
| Nalezené a opravené chyby | 1) odznak nepřečtených zpráv chyběl po spuštění (starší chyba – kontrola běžela před načtením tokenu); 2) zkrácený toast u demo omluvenky; 3) zavádějící log „Odesílám omluvenku školnímu serveru“ v demu |
| Druhé kolo (po připomínkách provozovatele) | Odhlášení z Nastavení zamrzalo (čekání na zámek přihlášení na hlavním vlákně) → **opraveno**, ověřeno: bez zamrznutí, účet a jeho data smazány, přepnutí do dema · Ikony v demu přesahovaly obrazovku → **kompaktní pruh DEMO**, ověřeno: menu se vejde celé · Seznam účtů nenabízí demo při přihlášeném účtu · Odkaz na zásady → https://moje-znamky.cz/ochrana-soukromi.html (stránka doplněna o více účtů a demo a nasazena) · **První přihlášení na čisté instalaci** ověřeno: známky, profil i rozvrh se načtou hned bez restartu |
| Grafika (3. kolo) | Nová ikona aplikace (čepice s knihou): adaptivní ikona ověřena v launcheru Samsung (motiv neoříznutý), web moje-znamky.cz (favicony, logo, sdílecí obrázek) nasazen, Play Console: ikona + nová hlavní grafika uloženy jako koncept · Nová ikona Zpráv: bez tečky / s tečkou a počtem nepřečtených – ověřeno na telefonu v obou stavech, stejně i ve webovém demu |
| Spuštění aplikace | Demo se při novém spuštění nepřebírá: otevře se přihlášení s tlačítkem „Vyzkoušet aplikaci bez přihlášení“ (nebo skutečný účet, pokud existuje); přepnutí účtu uvnitř aplikace demo zachová – ověřeno na telefonu, +3 unit testy (celkem 60) |
| Zatím neověřeno | druhý skutečný účet (provozovatel nepožaduje), oznámení a widget po přepnutí |

**Co ještě ověřit na zařízení před vydáním 1.0.2**
1. Dva skutečné účty: přidání, přepínání, izolace dat, odebrání, oznámení a widget po přepnutí.

**Dopady na Google Play a dokumenty**
- App access: místo demonstračního školního účtu lze uvést pokyny k demo režimu – text v
  `play/DEMO_MODE_REVIEW_GUIDE_CS.md` (vyžaduje vydání 1.0.2 v kontrolovaném kanálu).
- Data safety: beze změny kategorií (demo nic neposílá; více účtů = stejné typy dat).
- Zásady ochrany soukromí: doporučeno doplnit větu o více účtech a demo režimu (návrh níže v bodě 6);
  zatím nezveřejněno.
- Poznámky k vydání: `play/RELEASE_NOTES_1.0.2.md` (351 znaků).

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
- **Pro verzi 1.0.2 doplnit do zásad (nezveřejněno, zveřejnit spolu s vydáním 1.0.2):**
  „Aplikace umožňuje přihlásit více školních účtů. Údaje každého účtu se ukládají odděleně a šifrují
  vlastním klíčem Android Keystore; odebrání účtu odstraní jen jeho lokální data. Demonstrační režim
  pracuje pouze se smyšlenými daty uloženými v zařízení a nekomunikuje se školním serverem.“

## 7. Data Safety a deklarace (ověřeno v Play Console 26. 11. 2026)
Všechny deklarace v Obsahu aplikace jsou vyplněné (karta „Vyžaduje pozornost“ je prázdná).
| Položka | Stav v Console | Soulad s kódem |
|---|---|---|
| Zásady ochrany soukromí | `https://rebelscorestudio.github.io/moje-znamky-privacy/` | OK (verze 1.2 zveřejněna, odkaz i v aplikaci od 1.0.1). **Od 1.0.2 aplikace odkazuje na https://moje-znamky.cz/ochrana-soukromi.html – stejnou adresu je nutné nastavit i v Play Console spolu s vydáním 1.0.2.** |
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
- Web v záznamu: `https://moje-znamky.cz` – ověřeno HTTPS 200. Kontaktní e-mail: kontakt@moje-znamky.cz (změněno 26. 11. 2026).
- Hodnocení obsahu IARC: Dokončeno (18. 11. 2026).

## 8. Interní a uzavřené testování (ověřeno)
- Typ účtu: **osobní**, status obchodníka: neobchodnický subjekt. Datum založení Console nezobrazuje,
  ale Panel aplikace požadavek uzavřeného testu přímo vyžaduje → účet spadá pod pravidlo pro účty po 13. 11. 2023.
- Interní testování: „1.0.0 – První testovací verze“ (vc 20) – **Dostupné interním testerům**, plné vydávání.
- Nahrané balíčky: vc 19 (1.8, neaktivní), vc 20 (1.0.0, aktivní). Nejvyšší versionCode = 20 → 21 je správně.
- Uzavřené testování – Alpha (ověřeno 26. 11. 2026): kanál **Neaktivní**, vydání **1.0.1 = Koncept**,
  země **Česko** (1 země/oblast, uloženo), seznam „Test 1“ **přiřazen**, kontakt pro zpětnou vazbu
  kontakt@moje-znamky.cz (změněno 26. 11. 2026). Úkoly kanálu: 3 ze 4 hotové (zbývá náhled a odeslání ke kontrole).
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

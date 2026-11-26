# Moje Známky

Neoficiální Android klient pro školní systém **Bakaláři**. Přehledně ukazuje známky a průměry, rozvrh, absenci a školní zprávy a včas upozorní na novinky.

Aplikace komunikuje přímo se serverem školy přes HTTPS. Nemá žádný vlastní server a studentská data nikam dál neposílá.

## Funkce

**Známky**
- Známky po předmětech s váženým průměrem, „1-“ se počítá jako 1,5.
- Nedávné známky na jednom místě.
- Vlastní známky „co kdyby“ pro výpočet, jak se změní průměr. Oficiální známky zůstanou beze změny.
- Přehled pololetí.

**Rozvrh**
- Aktuální týden, příští týden, stálý rozvrh nebo libovolné datum.
- Zvýrazněné suplování, odpadlé hodiny a změny učeben.
- Export rozvrhu do PDF nebo JPG (A4/A3, barevně i černobíle).

**Absence**
- Absence celkem i po předmětech.
- Predikce absence: kolik hodin zbývá do orientačního limitu.

**Zprávy (Komens)**
- Přijaté zprávy a nástěnka, nepřečtené zprávy označené.
- Počet nepřečtených zpráv v tečce na ikoně Zprávy v menu.
- Odeslání omluvenky.

**Oznámení**
- Nové známky, včetně změny průměru předmětu, např. „průměr 1,80 → 2,10“.
- Nové zprávy a příspěvky na nástěnce.
- Změny v rozvrhu ode dneška: suplování, odpadlé a přidané hodiny, změny učeben.
- Každé oznámení má vlastní ikonu a po klepnutí otevře přímo danou známku, zprávu nebo týden rozvrhu.
- Na zamčené obrazovce se zobrazí jen obecný text bez obsahu.
- Kontrola běží na pozadí asi každých 15 minut. Používá budík, který funguje i v režimu Doze, a expedited job.
- V nastavení je volba „Rychlejší oznámení“, která vypne optimalizaci baterie, a diagnostika kontrol na pozadí.

**Widget Novinky**
- Na ploše ukazuje posledních 5 oznámení (známky, změny rozvrhu, zprávy).
- Klepnutí na řádek otevře příslušné místo v aplikaci.

**Více účtů**
- Nastavení → Změnit účet: seznam účtů se stavem přihlášení a označením aktivního účtu.
- „+ Přidat účet“ přidá další účet (i z jiné školy) bez odhlášení ostatních.
- Přepnutí bez nového přihlašování; každý účet má vlastní známky, rozvrh, absenci, zprávy i nastavení.
- Odebrání účtu s potvrzením; ostatní účty zůstanou. Vypršelé přihlášení nabídne nové přihlášení jen pro daný účet.

**Demo režim**
- „Vyzkoušet aplikaci bez přihlášení“ na přihlašovací obrazovce – všechny funkce na smyšlených datech.
- Jasně označený (DEMO), bez sítě ke školnímu serveru, s možností „Obnovit demo data“.
- Postup pro kontrolu Google Play: [play/DEMO_MODE_REVIEW_GUIDE_CS.md](play/DEMO_MODE_REVIEW_GUIDE_CS.md).

**Další**
- Vyhledání školy podle názvu, města nebo zkratky (katalog sluzby.bakalari.cz), případně vlastní adresa serveru.
- Světlý a tmavý režim.

## Bezpečnost a soukromí

- Heslo se neukládá. Po přihlášení zůstane jen obnovovací token, šifrovaný klíčem v Android Keystore (AES-GCM).
- Data uložená v aplikaci (známky, rozvrh, zprávy, historie oznámení, widget) jsou šifrovaná. Po odhlášení se smažou.
- Každý účet má vlastní úložiště a vlastní klíče Android Keystore (data i token); seznam účtů je také šifrovaný.
  Data jednoho účtu nejdou dešifrovat klíčem jiného a odebrání účtu smaže jen jeho data a klíče.
- Kontrola oznámení na pozadí běží jen pro aktivní účet; po přepnutí se oznámení předchozího účtu nezobrazí.
- Záloha aplikace je vypnutá (`allowBackup="false"`) a nešifrovaný provoz je zakázaný.

Podrobnosti najdeš v [SECURITY_NOTES.md](SECURITY_NOTES.md) a [DATA_SAFETY_REVIEW.md](DATA_SAFETY_REVIEW.md).

## Sestavení

Požadavky:
- JDK 17 nebo novější
- Android SDK Platform 37

Verze sestavení:
- Android Gradle Plugin 9.4.1
- Gradle 9.6.0 (stáhne ho wrapper)

```bash
./gradlew testDebugUnitTest   # unit testy
./gradlew assembleDebug       # APK v app/build/outputs/apk/debug/
./gradlew installDebug        # instalace do připojeného zařízení nebo emulátoru
```

Pokud Gradle nenajde Android SDK, nastav `ANDROID_HOME` nebo `sdk.dir` v `local.properties`.

| | |
|---|---|
| applicationId | `cz.bakaprumery.app` |
| minSdk / targetSdk | 26 (Android 8.0) / 37 |
| Verze | 1.0.2 (versionCode 22) |

Podepsaný AAB vytvoří a ověří `scripts/sign-release.ps1` (hesla zadáš v okně skriptu; viz také [RELEASE_SIGNING_GUIDE_CS.md](RELEASE_SIGNING_GUIDE_CS.md)). Podepisovací klíč do repozitáře nepatří (`*.jks` a `*.keystore` jsou v `.gitignore`).

## Struktura

```
app/src/main/java/cz/bakaprumery/app/
  MainActivity.java              hlavní obrazovka a všechny stránky
  NotificationJobService.java    kontrola na pozadí a oznámení
  NotificationAlarmReceiver.java budík kontroly, obnova po restartu
  NewsWidget.java                widget Novinky
  GradeAverage.java              výpočet váženého průměru
  TimetableDigest.java           změny v rozvrhu pro oznámení
  TimetablePdfExporter.java      export rozvrhu do PDF/JPG
  SecurePreferences.java         šifrované úložiště (klíč a AAD podle účtu)
  AccountRegistry.java           seznam účtů – čistá logika (identita, izolace, migrace)
  AccountStore.java              šifrovaný seznam účtů, úložiště a token aktivního účtu
  DemoBackend.java               lokální ukázkový server pro demo režim
  SchoolSearchMatcher.java       vyhledávání škol
```

## Upozornění

Moje Známky nejsou oficiální aplikací Bakalářů a nejsou s jejich autory nijak spojené. Používají veřejné API Bakaláři v3 školního serveru.

# Moje Známky

> **English:** Unofficial Android client for Bakaláři, a Czech school information system. It shows grades, weighted averages, timetables, absences and school messages, and notifies about changes. The app talks directly to the school server over HTTPS, with no intermediary server. Not affiliated with the authors of Bakaláři.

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

**Další**
- Vyhledání školy podle názvu, města nebo zkratky (katalog sluzby.bakalari.cz), případně vlastní adresa serveru.
- Světlý a tmavý režim.

## Bezpečnost a soukromí

- Heslo se neukládá. Po přihlášení zůstane jen obnovovací token, šifrovaný klíčem v Android Keystore (AES-GCM).
- Data uložená v aplikaci (známky, rozvrh, zprávy, historie oznámení, widget) jsou šifrovaná. Po odhlášení se smažou.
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
| Verze | 1.0.0 (versionCode 20) |

Podepsané vydání pro Google Play popisuje [RELEASE_SIGNING_GUIDE_CS.md](RELEASE_SIGNING_GUIDE_CS.md). Podepisovací klíč do repozitáře nepatří (`*.jks` a `*.keystore` jsou v `.gitignore`).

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
  SecurePreferences.java         šifrované úložiště
  SchoolSearchMatcher.java       vyhledávání škol
```

## Upozornění

Moje Známky nejsou oficiální aplikací Bakalářů a nejsou s jejich autory nijak spojené. Používají veřejné API Bakaláři v3 školního serveru.

## Autor a licence

Autorem je [pomeranceu](https://github.com/pomeranceu). Kód je dostupný pod licencí [MIT](LICENSE).

# Poznámky k vydání – Moje Známky 1.0.2 (versionCode 22)

Stav: zdrojový kód připravený a otestovaný (unit testy + build + lint). **Podepsaný AAB zatím
nevznikl** – vytvoří se až na pokyn provozovatele (`scripts/sign-release.ps1`).

## Pro Google Play (pole „Release notes“, max 500 znaků)

```
<cs-CZ>
• Více účtů: přidej další účty Bakalářů a přepínej mezi nimi bez nového přihlašování (Nastavení → Změnit účet)
• Demo režim: vyzkoušej aplikaci bez přihlášení na ukázkových datech
• Upozornění na vypršelé přihlášení s možností přihlásit se znovu
• Oznámení na změny rozvrhu, widget Novinky a hledání školy podle zkratek
• Opravy a vylepšení stability
</cs-CZ>
```

## Technický changelog (1.0.1 / vc21 → 1.0.2 / vc22)
| Oblast | Změna |
|---|---|
| Účty | Nové `AccountRegistry` (čistá logika) a `AccountStore` (šifrovaný seznam účtů v Android Keystore). Účet = SHA-256(server + uživatelské jméno). |
| Izolace | Každý účet má vlastní soubor SharedPreferences, vlastní klíč pro data a vlastní klíč pro obnovovací token. `SecurePreferences` volí klíč a AAD podle souboru. |
| Migrace | Účet přihlášený ve verzi ≤ 1.0.1 si ponechá soubor `baka_preferences` i původní klíče – po aktualizaci zůstane přihlášený, nic se nekopíruje. |
| Přepínání | Zastaví kontroly a oznámení předchozího účtu, smaže cookies WebView a spustí hlavní obrazovku znovu (žádná data předchozího účtu v paměti). |
| Odebrání | Potvrzovací dialog; smaže jen data a klíče daného účtu; aktivní účet nahradí jiný účet nebo demo. |
| Relace | HTTP 400/401 při obnově tokenu = vypršelé přihlášení: účet se označí a nabídne se nové přihlášení jen pro něj. |
| Pozadí | `NotificationJobService` kontroluje jen aktivní účet, je k němu zafixovaný po celou dobu kontroly a po přepnutí oznámení jiného účtu nezobrazí. Widget čte aktivní účet. |
| Demo | `DemoBackend`: lokální ukázkový server ve formátu API Bakalářů v3 (rodičovský účet, 10 předmětů, rozvrh se suplováním a zrušenou hodinou, absence, vysvědčení, zprávy, nástěnka, omluvenky). Bez sítě; vlastní úložiště a klíč; „Obnovit demo data“. |
| Nastavení | „Změnit školu“ nahrazeno „Změnit účet“ (jiná škola = další účet; dřívější změna školy mazala data účtu). „Odhlásit se“ odebere jen aktivní účet. |
| Testy | +31 unit testů (AccountRegistry 15, DemoBackend 14, SessionError 2 → celkem 57); +7 instrumentovaných testů (Keystore, migrace, izolace) – vyžadují zařízení. |

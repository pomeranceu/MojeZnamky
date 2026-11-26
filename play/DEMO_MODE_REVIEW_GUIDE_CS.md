# Demo režim – průvodce pro kontrolu Google Play (verze 1.0.2)

Od verze **1.0.2 (versionCode 22)** obsahuje aplikace plnohodnotný demonstrační režim.
Pracovník Google Play si v něm vyzkouší všechny obrazovky **bez účtu Bakalářů a bez přístupu
ke školnímu serveru**. Všechna data jsou smyšlená a režim neposílá žádné požadavky na školní server.

## Postup kontroly

1. **Otevřít aplikaci.** Při prvním spuštění se zobrazí okno „Přihlášení do Bakalářů“.
2. **Zvolit demo režim.** Pod přihlašovacím formulářem klepnout na
   **„Vyzkoušet aplikaci bez přihlášení“**. Není potřeba jméno ani heslo.
3. Aplikace se otevře v demo režimu: v záhlaví je štítek **DEMO** a na hlavní stránce pruh
   „DEMO · smyšlená data“ s odkazem „Přihlásit se →“.
4. **Projít funkce** z hlavní nabídky:

| Dlaždice | Co vyzkoušet |
|---|---|
| **Známky** | Známky podle předmětů s vahami a váženým průměrem; přepínač „Nedávné známky“; tlačítko „+ Přidat známku“ (vlastní známka změní průměr, uloží se jen v demu). |
| **Rozvrh** | Aktuální týden včetně suplování (středa 3. hodina) a zrušené hodiny (pátek 5. hodina); přepínání týdnů a stálého rozvrhu; detail hodiny; **Exportovat** do PDF/JPG a tisk. |
| **Zprávy** | Přijaté zprávy (2 nepřečtené) a Nástěnka (1 nepřečtená); otevření zprávy ji označí jako přečtenou; počet nepřečtených v hlavní nabídce. |
| **Absence** | Přehled podle předmětů s procenty, po měsících a záložka **Predikce**; tlačítka pro omluvenky (ukázkový účet je rodičovský). Odeslání omluvenky se jen simuluje – nic neodchází. |
| **Pololetí** | Pololetní vysvědčení předchozího školního roku, přehled průměrů a absence, výchovná opatření. |
| **Nastavení** | Světlý/tmavý režim, velikost aplikace, limit upozornění na absenci, zásady ochrany osobních údajů, **Změnit účet**, **Obnovit demo data**, **Ukončit demo režim**. |

5. **Správa účtů:** Nastavení → **Změnit účet** zobrazí seznam účtů s položkou „Demo režim“ (položka dema se nabízí jen bez přihlášeného skutečného účtu)
   (označenou DEMO/AKTIVNÍ) a tlačítkem „+ Přidat účet“.
6. **Obnovení dat:** Nastavení → **Obnovit demo data** vrátí vlastní známky, přečtené zprávy
   a ukázkové omluvenky do původního stavu.
7. Po zavření a novém spuštění se aplikace otevře na přihlášení; demo se znovu spustí tlačítkem „Vyzkoušet aplikaci bez přihlášení“. Ukázková data (např. přečtené zprávy) zůstávají zachovaná.

## Co demo režim nedělá
- Nepřihlašuje se k Bakalářům a nepoužívá ani neukládá žádné přihlašovací údaje.
- Nekomunikuje se školním serverem (síťová vrstva účtu je v demu zablokovaná; ukázková adresa
  serveru končí rezervovanou doménou `.invalid`).
- Nekontroluje oznámení na pozadí (přepínač oznámení je v demu zakázaný).
- Nenačítá webovou část Bakalářů (docházka v rozvrhu, webová historie zpráv).
- Jediný síťový požadavek v demu je veřejné kalendářní API svátků (`svatkyapi.cz`, posílá se
  jen datum) v detailu dne rozvrhu.
- Data dema jsou v samostatném úložišti s vlastním šifrovacím klíčem a neovlivní skutečné účty.

## Text pro Play Console → Obsah aplikace → Přihlašovací údaje (anglicky)

> The app is a client for the Bakaláři school system and normally requires a school account.
> **No credentials are needed for review:** on the first screen tap
> **"Vyzkoušet aplikaci bez přihlášení"** (Try the app without signing in). The app opens a
> full DEMO mode with fictional data (label "DEMO" in the header). All features are available
> from the home menu: Známky (grades), Rozvrh (timetable, export to PDF/JPG), Zprávy (messages),
> Absence, Pololetí (semester results) and Nastavení (settings, account switching).
> Demo mode does not contact any school server and does not store any credentials.
> After the app is closed and reopened it starts on the sign-in screen again; tap "Vyzkoušet aplikaci bez přihlášení" to return to demo mode.

Doporučení: v Play Console nahradit zástupný záznam „Demo account (pending)“ tímto textem
(volba „Je některá část aplikace omezena? → Ano“ + pokyny bez jména a hesla) – až po schválení
provozovatelem. Demonstrační školní účet pak už není nutný.

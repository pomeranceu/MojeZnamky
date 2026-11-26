# Žádost o demonstrační účet – technické požadavky pro administrátora Bakalářů

**Pro:** správce systému Bakaláři na škole (nebo podpora BAKALÁŘI software s.r.o.)
**Od:** RebelsCore, rebelscore.studio@gmail.com
**Účel:** kontrola aplikace Moje Známky (Android, `cz.bakaprumery.app`) týmem Google Play

## Proč
Google Play před zveřejněním aplikace ručně kontroluje všechny její části. Aplikace je celá za
přihlášením do Bakalářů, proto Google vyžaduje funkční přihlašovací údaje. Nesmí jít o účet
skutečného žáka – proto prosíme o samostatný demonstrační účet s fiktivními daty.

## Požadavky na účet
| Položka | Požadavek |
|---|---|
| Typ účtu | Žák (ideálně i druhý účet typu Rodič kvůli omluvenkám – volitelné) |
| Identita | Fiktivní jméno, např. „Demo Žák“; žádné údaje skutečné osoby (rodné číslo, adresa, telefon, e-mail) |
| Třída | Samostatná nebo testovací třída, aby účet neviděl spolužáky ani skutečné zprávy třídy |
| Přihlášení | Uživatelské jméno + heslo; **bez dvoufázového ověření**, bez vazby na telefon/e-mail |
| Heslo | Silné, vygenerované jen pro tento účet; neexpiruje během kontroly |
| Platnost | Trvale, nebo aspoň do konce školního roku (Google kontroluje i každou aktualizaci) |
| Přístup | Server dostupný z internetu přes **HTTPS** s platným certifikátem, bez VPN a bez omezení IP/země (kontroloři Googlu mohou být mimo ČR) |
| Moduly | Povolené: Známky, Rozvrh, Absence/Docházka, Komens (přijaté zprávy, nástěnka), Pololetní hodnocení |

## Požadovaná fiktivní data (minimum)
- 4–6 předmětů, v každém 3–6 známek s **různými vahami** (aby šel ověřit vážený průměr).
- Aktuální a následující týden rozvrhu, ideálně s jednou změnou (suplování/odpadlá hodina).
- Několik zameškaných hodin ve 2–3 předmětech, v různých měsících.
- 1–2 přijaté zprávy v Komens a 1 položka na nástěnce (neutrální obsah, bez jmen).
- Pololetní hodnocení za 1. pololetí (fiktivní).

## Co aplikace s účtem dělá
- Komunikuje pouze s HTTPS serverem školy (oficiální API Bakalářů); žádný server třetí strany.
- Data ukládá jen šifrovaně v zařízení; heslo neukládá.
- Účet bude zadán výhradně do Google Play Console (sekce „Přihlašovací údaje“), nikam jinam.
- Po ukončení spolupráce lze účet kdykoli zablokovat; prosíme jen o předchozí upozornění.

## Co od vás potřebujeme zpět
1. Adresu serveru (např. `https://bakalari.nazev-skoly.cz`).
2. Uživatelské jméno a heslo – **předat bezpečně** (osobně, telefonicky nebo sdíleným správcem hesel),
   ne v otevřeném e-mailu spolu s uživatelským jménem.
3. Potvrzení, že účet neobsahuje údaje skutečné osoby.

Děkujeme! RebelsCore · https://moje-znamky.cz · rebelscore.studio@gmail.com

---

## Pro vývojáře: po získání účtu
1. Ověřit přihlášení v aplikaci (všechny moduly, žádná skutečná data).
2. Play Console → Obsah aplikace → Přihlašovací údaje → upravit záznam „Demo account (pending)“:
   název „Demo student account“, uživatelské jméno, heslo, pokyny (anglicky):
   `Open the app → "Zadat adresu serveru ručně" → enter <SERVER URL> → sign in. Bottom menu: Známky (grades),
   Rozvrh (timetable), Zprávy (messages), Absence, Pololetí (semester), Nastavení (settings).`
3. Uložit – neodesílat ke kontrole, dokud nejsou splněny ostatní podmínky.

# Testovací plán Moje Známky 1.8 před Google Play

## Přihlášení a škola
- Vybrat město, vyhledat školu podle části názvu a zvolit správnou URL.
- Ověřit ruční HTTPS URL, chybnou URL a školu bez dostupného katalogu.
- Ověřit přihlášení, obnovení tokenu, odhlášení a změnu školy.
- Ověřit, že heslo není uloženo v preferencích ani v logu.

## Školní obsah
- Známky, vlastní známky, váhy a průměry.
- Profil uživatele.
- Rozvrh: stálý, aktuální týden, další týdny, speciální dny, změny.
- Absence: načítání, predikce, ruční zadání hodin a počtu absencí; klávesnice nesmí překrýt právě editované pole.
- Přijaté zprávy, nástěnka a počty nepřečtených položek.
- Odeslání omluvenky s testovacím školním účtem.

## Export
- Stálý rozvrh, tento týden, další týdny, datum.
- PDF/JPG.
- A4/A3.
- Barevně/černobíle.
- Volby učitelů, učeben, celých názvů předmětů.
- Uložit přes systémový výběr souboru; otevřít výsledný soubor; ověřit tisk.
- Ověřit, že export neobsahuje osobní údaje jiných studentů.

## Notifikace a lifecycle
- Udělit/odmítnout POST_NOTIFICATIONS.
- Zapnout/vypnout upozornění.
- Ověřit obsah oznámení (bez citlivého obsahu na zamčené obrazovce).
- Ověřit kontrolu při otevřené aplikaci a systémové kontroly na pozadí.
- Restart telefonu, režim úspory baterie, ztráta sítě a návrat sítě.
- Ověřit, že nová zpráva nepřijde duplicitně a při selhání není označena jako doručená.

## Data a zabezpečení
- Aktualizace ze starší verze: migrace cache a tokenu bez ztráty známek.
- Změna školy a odhlášení odstraní pouze účetní lokální data.
- Chyba dešifrování nesmí automaticky smazat ciphertext.
- Zkontrolovat Logcat: žádná hesla, access/refresh tokeny, obsah známek ani zpráv.
- Exportované soubory zůstávají mimo správu aplikace a musí být ověřeno jejich ukládání.

## Zařízení
- Minimálně Android 8.0 (API 26) a aktuální Android 16/17.
- Samsung One UI a alespoň jedno zařízení jiné značky.
- Malá obrazovka, velká obrazovka/tablet, světlý a tmavý režim, změna velikosti písma.

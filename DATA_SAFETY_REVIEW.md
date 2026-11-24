# Předběžná kontrola Google Play Data safety – Moje Známky 1.8

**Toto není finální vyplnění formuláře.** Google vyžaduje, aby deklaraci potvrdil provozovatel na základě skutečného chování celé aplikace, všech SDK a webového obsahu.

## Co potvrzuje zdrojový kód

### Přenáší se na školní server
- Uživatelské jméno a heslo při přihlášení (`POST /api/login`); heslo se po autentizaci neukládá jako trvalá preference.
- Obnovovací/přístupový token v autorizačních hlavičkách při dalších požadavcích.
- Text omluvenky a údaje o období, když uživatel výslovně potvrdí její odeslání přes Komens.
- Další školní požadavky jsou posílány na HTTPS server vybraný uživatelem.

### Přijímá a používá z vybraného školního serveru
- Profil uživatele.
- Známky a školní klasifikaci.
- Rozvrh a informace o hodinách.
- Absenci.
- Přijaté zprávy a nástěnku.

Tyto hodnoty se ukládají v lokálních cache; citlivé preference jsou šifrovány AES-GCM s klíčem Android Keystore.

### Lokální údaje
- Vlastní známky a nastavení predikce absence.
- Nastavení exportu rozvrhu.
- Lokální cache a historie oznámení.
- PDF/JPG export vzniká v zařízení; cílové umístění vybírá uživatel.

### Další servery
- `sluzby.bakalari.cz`: veřejný katalog měst a škol; odesílá se dotaz na katalog, nikoli školní heslo.
- `svatkyapi.cz`: dotaz na svátek pro zadané datum.
- Vybraný školní server Bakalářů: přihlášení, synchronizace školních dat a uživatelem odeslané omluvenky.

### Knihovny a reklama
V aktuálním `app/build.gradle.kts` jsou AndroidX Activity, AppCompat, ConstraintLayout a Material Components a testovací knihovny. V deklarovaných závislostech není reklamní ani analytické SDK. Před vydáním zkontrolovat výsledný dependency tree a všechny transitive SDK.

## Kategorie Data safety k ověření ve formuláři
- **Authentication info**: přihlašovací údaje / tokeny; ověřit přesné podkategorie a zda je počáteční heslo považováno za ephemeral, protože odchází na školní server.
- **Personal info – User IDs / Name**: podle skutečných polí profilu a toho, co se přenáší.
- **Messages – Other in-app messages**: při odesílání omluvenky přes Komens; ověřit, zda formulář počítá tuto funkci jako přenos uživatelského obsahu.
- **Other info / Other user-generated content**: prověřit jen pokud konkrétní data z aplikace odcházejí ze zařízení; vlastní známky a predikce jsou podle současného kódu lokální.
- **Data sharing**: rozlišit přímou komunikaci s vybraným školním serverem a uživatelem vyžádané odeslání omluvenky. Nepřednastavovat „nesdílí“ bez posouzení definic Play a skutečného API chování.

Google definuje „collect“ jako přenos uživatelských dat z aplikace mimo zařízení; pravidla zahrnují i knihovny/SDK a WebView, které aplikace řídí. Zásady ochrany osobních údajů a Data safety musí být konzistentní. Viz oficiální nápověda Google Play: https://support.google.com/googleplay/android-developer/answer/10787469

## Rozhodnutí, která nelze udělat z kódu samotného
- Kdo je formální provozovatel/správce a jaký je jeho kontaktní e-mail.
- Přesný právní základ a doba uchování dat.
- Zda jsou uživatelé primárně děti pod 13 let, 13–17 nebo dospělí.
- Jakou odpovědnost a podmínky užívání stanovuje konkrétní škola a platforma Bakaláři.

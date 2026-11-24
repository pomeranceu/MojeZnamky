Moje Známky 1.8 – úpravy nastavení

- Z obrazovky Nastavení byly odstraněny volby náhledů oznámení, ruční kontroly upozornění a diagnostiky upozornění.
- Obsah oznámení je vždy obecný. Starší uložená preference povolení náhledů se již nepoužívá.
- Uživatel už nemůže měnit interval automatické aktualizace.
- Automatická aktualizace dat je pevně nastavena na 30 sekund, pouze po dobu, kdy je aplikace otevřená.
- Starší uložená hodnota intervalu v SharedPreferences je ignorována.
- Oznámení na pozadí si zachovávají vlastní systémové plánování JobSchedulerem; to není totéž jako 30sekundová aktualizace obrazovky.
- versionName zůstává 1.8, versionCode byl zvýšen na 16.

Ověření: Java syntaxe prošla parserem, všech 15 XML souborů se správně načetlo a byly provedeny statické kontroly odstraněných položek a pevného intervalu.
Plný Gradle build a test na zařízení nebyly provedeny.


Další úprava nastavení (versionCode 19):
- Z hlavního Nastavení byl odstraněn informační výpis intervalu automatické aktualizace, režimu aktualizace při otevřené aplikaci a času poslední úspěšné aktualizace.
- Samotná automatická aktualizace zůstává pevně nastavena na 30 sekund při otevřené aplikaci.
- Ukládání interního času úspěšné aktualizace zůstává zachováno; pouze se nezobrazuje uživateli.
- Ostatní nastavení ani funkce oznámení se nemění.

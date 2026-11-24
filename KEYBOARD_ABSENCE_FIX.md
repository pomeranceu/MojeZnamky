# Moje Známky 1.8 – oprava klávesnice v predikci absence

## Co bylo příčinou
Předchozí oprava pouze zkoušela posunout aktivní `EditText`, ale hlavní `ScrollView` nedostávalo skutečný spodní překryv klávesnice. Na zařízeních s edge-to-edge (zejména Android 15+ / One UI) tak zůstávala oblast pod klávesnicí započítaná jako viditelná a ScrollView nemělo dostatečný prostor k posunu.

## Co je změněno
- Hlavní obrazovka čte `WindowInsetsCompat.Type.ime()`.
- Zjišťuje skutečný překryv klávesnice s hlavním `ScrollView`.
- Spodní bezpečná oblast ScrollView se zvětší pouze o část klávesnice, která skutečně překrývá obrazovku; při standardním `adjustResize` se výška nezapočítá podruhé.
- Pokud výrobce neposkytne IME inset, použije se jako záloha viditelný rám okna.
- Aktivní číselné pole požádá rodičovský ScrollView o zobrazení své oblasti a po animaci klávesnice se znovu zkontroluje jeho poloha.
- Oprava se aktivuje jen na stránce absence, aby neovlivňovala jiné obrazovky.

## Zachované funkce
- Přímé zadávání počtu hodin a absencí.
- Tlačítka plus a minus.
- Okamžitý přepočet procent a zbývajících hodin.
- Ukládání hodnot predikce.
- Export rozvrhu PDF/JPG, barevná paleta, výběr týdne a ostatní nastavení.

## Verze
- `versionName`: 1.8
- `versionCode`: 17

## Ověření
- Java syntaxe ověřena parserem.
- Všechny XML soubory ověřeny XML parserem.
- Úplný Gradle build ani běh na fyzickém Samsung zařízení v tomto prostředí nebyly dostupné; chování klávesnice je nutné potvrdit instalací a praktickým testem.

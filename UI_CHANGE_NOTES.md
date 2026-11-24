# Doplňující změny rozvrhu a predikce absence (sloučeno do Moje Známky 1.8)

## Rozvrh
- Horní vodorovná řada výběru týdne si ukládá vlastní pozici posunu.
- Při překreslení rozvrhu po obnovení dat nebo docházky se obnoví stejná pozice.
- Odstraněno automatické `smoothScrollTo()` na právě vybranou záložku při každém překreslení.
- Pozice horní řady se ukládá i při obnově obrazovky / otočení telefonu odděleně od posunu samotné tabulky hodin.

## Predikce absence
- Čísla „Počet hodin“ a „Počet absencí“ jsou přímo editovatelná číselná pole.
- Zachována tlačítka + a −; mění právě editovanou hodnotu.
- Hodnoty se ukládají průběžně a výpočet procenta i zbývajících hodin se aktualizuje bez překreslení celé obrazovky.
- Zůstává kontrola `0 <= absence <= celkový počet hodin`; neplatná mezihodnota se při opuštění pole vrátí na poslední platnou hodnotu.
- Klávesnice nabízí akci Hotovo.

## Verze
Tyto změny byly původně připraveny v samostatné vývojové iteraci 1.9. Jsou součástí aktuálního sloučeného sestavení 1.8 (`versionCode = 19`).

## Ověření a omezení
- Provedena kontrola syntaktické struktury Java zdroje a XML souborů.
- Gradle test/build nebylo možné spustit: Wrapper potřeboval stáhnout Gradle 9.6.0, ale síťové DNS nebylo dostupné.
- APK nebylo vytvořeno ani otestováno na fyzickém zařízení. Před distribucí proveď Gradle Sync, `:app:testDebugUnitTest`, `lintRelease` a ruční ověření na telefonu.


## Historická implementační poznámka – tisk rozvrhu (sloučeno do aktuální verze 1.8)

V horní řadě voleb obrazovky Rozvrh je jednoduché tlačítko „Exportovat“. Po stisku otevře nastavení exportu. Dostupné akce:
- Uložit PDF přes systémový výběr umístění souboru.
- Otevřít tiskový dialog Androidu a poslat rozvrh na tiskárnu nebo do virtuální tiskárny PDF.

PDF je navrženo na jednu stránku A4 na šířku. Obsahuje hlavičku s rozsahem dat, tabulku dnů a hodin, časy výuky, zkratky a názvy předmětů, učitele a učebny. Zrušené a změněné hodiny jsou barevně rozlišeny. Exportuje se aktuálně zobrazený rozvrh, včetně stálého rozvrhu.

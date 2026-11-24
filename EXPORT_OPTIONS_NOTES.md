# Moje Známky 1.8 – export rozvrhu

## Výběr zdroje rozvrhu
- Výchozí volba je **Stálý rozvrh**.
- Lze vybrat tento týden, příští týden, týden za 2, 3 nebo 4 týdny.
- Volba „Vybrat konkrétní datum…“ otevře kalendář.
- Export si vybraný rozvrh načte samostatně; nemění týden, který je právě zobrazený v aplikaci.
- Při nedostupnosti serveru se použije uložená cache, pokud je dostupná.

## Formát a vzhled
- PDF nebo JPG, barevně nebo v odstínech šedi, A4 nebo A3 na šířku.
- Lze zapnout/vypnout učitele, učebny a celé názvy předmětů.
- Nastavení exportu se ukládá pro další použití.
- Výstup začíná přímo tabulkou rozvrhu bez titulkového banneru.
- Hlavička zobrazuje pouze číslo hodiny a čas od–do.
- Názvy dnů jsou větší; hlavička hodin a sloupce dnů mají světle šedomodré pozadí, jen mírně tmavší než samotné buňky dnů.
- Patička zachovává informaci o vytvoření a označení stálého/školního rozvrhu.

## Barvy předmětů
Používá se 12 základních pastelových barev přiřazovaných podle názvu předmětu: matematika, český jazyk, angličtina, němčina, fyzika, chemie, biologie, zeměpis, dějepis, informatika, výtvarná výchova a tělesná výchova.

Pokud se předmět nerozpozná podle plného názvu nebo známé zkratky, dostane stabilně odvozenou barvu, která se v rámci daného exportu neopakuje. Pokud je neznámých předmětů více než 12, vytváří se další jemné pastelové odstíny.

## Upravené soubory
- `app/src/main/java/cz/bakaprumery/app/MainActivity.java`
- `app/src/main/java/cz/bakaprumery/app/TimetablePdfExporter.java`
- `app/build.gradle.kts` (`versionName = "1.8"`, `versionCode = 19`)

## Ověření
- Java syntaxe byla zkontrolována parserem JDK.
- Exportní třída byla zkompilována proti pomocným Android/JSON API stubům.
- Plný Gradle build a kontrola výstupu v Android tiskovém rendereru nejsou v tomto prostředí dostupné; po otevření projektu v Android Studiu je nutné otestovat PDF/JPG a tisk na telefonu.

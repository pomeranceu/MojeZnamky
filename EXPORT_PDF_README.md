# Export rozvrhu – Moje Známky 1.8

V horní řadě voleb na obrazovce **Rozvrh** je jednoduché tlačítko **Exportovat**. Samostatná velká karta se nepoužívá.

Po klepnutí lze vybrat zdroj rozvrhu:
- **Stálý rozvrh** (výchozí volba).
- Tento týden, příští týden, za 2, 3 nebo 4 týdny.
- Konkrétní datum v kalendáři.

Výběr exportu je nezávislý na právě otevřeném týdnu v aplikaci. Data se načtou samostatně a uloží do cache. Pokud server není dostupný, aplikace použije uloženou cache, pokud existuje.

Dialog dále nabízí PDF nebo JPG, barevný nebo černobílý výstup, A4 nebo A3 na šířku a přepínače učitelů, učeben a celých názvů předmětů. Volby se zapamatují.

Výsledný dokument nemá horní titulkový banner. Začíná přímo tabulkou rozvrhu. Záhlaví zobrazuje pouze číslo hodiny a interval času, názvy dnů jsou větší a pozadí hlaviček je jemně šedomodré. Pod tabulkou zůstává původní patička s časem vytvoření a označením typu rozvrhu.

Předměty používají 12 tematických pastelových barev. Rozpoznané předměty mají barvu podle názvu/zkratky; nerozpoznané předměty dostanou stabilní vlastní barvu bez opakování v rámci exportu. Při větším počtu předmětů se generují další pastelové odstíny.

PDF je jednostránkový dokument na šířku. JPG se vykresluje ve vyšším rozlišení (A4 2,5×; A3 2×) a ukládá s kvalitou JPEG 94. Soubor se ukládá přes systémový výběr. Tisk používá PDF a systémový tiskový dialog Androidu.

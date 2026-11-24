# Moje Známky 1.8 – vyhledávání škol

## Co se změnilo

- Přihlášení nabízí výběr města a následné vyhledání školy v tomto městě.
- Seznam měst se načítá z veřejného katalogu Bakalářů.
- Po výběru města se načte seznam škol a jejich `schoolUrl`.
- Název školy lze hledat pouze podle části názvu, např. `panska` nebo `masna`.
- Vyhledávání ignoruje velikost písmen, diakritiku i interpunkci. Při zadání více slov musí být každé z nich obsaženo někde v názvu školy.
- Zobrazuje se až 20 odpovídajících škol; při větším počtu aplikace vyzve k upřesnění dotazu.
- Pokud katalog škol neobsahuje nebo není dostupný, je stále možné zadat vlastní HTTPS adresu.
- Stejný výběr školy je dostupný také v akci „Změnit školu“.
- Název vybrané školy a její adresa se uloží pro další přihlášení.
- Adresy škol jsou před použitím ověřeny jako platné HTTPS URL. Přihlašovací údaje se neposílají do katalogu, pouze na vybraný server školy.

## Katalog

Použité veřejné endpointy:

- `GET https://sluzby.bakalari.cz/api/v1/municipality`
- `GET https://sluzby.bakalari.cz/api/v1/municipality/{město-url-encoded}`

Požadavek posílá hlavičku `Accept: application/json`. Odpověď seznamu měst obsahuje `name` a `schoolCount`; seznam škol obsahuje `name` a `schoolUrl`.

Struktura endpointů je popsána komunitní dokumentací Bakaláři API v3:
https://github.com/bakalari-api/bakalari-api-v3/blob/master/schools_list.md

Jde o veřejný katalogový endpoint popsaný komunitní analýzou API, nikoli o garantované rozhraní s veřejným SLA. Proto zůstává ruční zadání URL jako záložní možnost.

## Verze

- `versionName`: `1.8`
- `versionCode`: `18`

# Poznámky k vydání – Moje Známky 1.0.1 (versionCode 21)

## Pro Google Play (pole „Release notes“, max 500 znaků)

```
<cs-CZ>
• Oznámení o změnách rozvrhu a rychlejší kontrola nových známek a zpráv
• Nový widget „Novinky“ na plochu
• Hledání školy podle zkratek (SPŠ, ZŠ, SOŠ…)
• Odkaz na zásady ochrany osobních údajů v Nastavení
• Oprava pádu oznámení na Androidu 8–11
• Drobné opravy a vylepšení stability
</cs-CZ>
```

## Technický changelog (1.0.0 / vc20 → 1.0.1 / vc21)
| Oblast | Změna | Commit |
|---|---|---|
| Oznámení | Budík kontroly (`setAndAllowWhileIdle`), podrobnější oznámení, změny rozvrhu (`TimetableDigest`) | 85b9330 |
| Widget | Widget „Novinky“ (data šifrována, mazána při odhlášení) | 85b9330 |
| Známky | Výpočet průměru vyčleněn do `GradeAverage` + testy | 85b9330 |
| Hledání škol | Zkratky (SPŠ, ZŠ…) | 485d3ae |
| Hledání škol | Zkratka se netvoří přes části názvu oddělené čárkou; +5 testů | release/1.0.1 |
| Stabilita | `setExpedited` jen na API ≥ 31 (pád na Androidu 8–11) | 4592cae |
| Soukromí | Odkaz na zásady v Nastavení | 83cc7ab |
| Build | Podepisování přes `keystore.properties`, skript `scripts/build-signed-aab.ps1` | release/1.0.1 |

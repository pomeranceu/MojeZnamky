# Přejmenování aplikace na Moje Známky

Veřejný název aplikace je nyní **Moje Známky**. Změna se promítla do názvu na launcheru, hlavní obrazovky, oznámení, exportovaných souborů a patičky exportovaného rozvrhu, tiskové úlohy, dialogu O aplikaci a podkladů pro Google Play.

## Záměrně zachované interní identifikátory
- `applicationId` a `namespace`: `cz.bakaprumery.app`
- Java package: `cz.bakaprumery.app`
- Android theme resource IDs `Theme.BakaPrumery`
- Android Keystore aliasy `BakaPrumeryKey` a `BakaPrumerySecureDataKeyV1`

Tyto interní identifikátory nejsou uživatelsky viditelné. Jejich zachování je záměrné: zachová identitu aplikace pro Google Play, kompatibilitu aktualizací a přístup k již uloženým šifrovaným datům na existujících instalacích.

## Ikona
Současná ikona obsahuje obecný symbol promoční čepice a knihy, nikoliv název aplikace, proto nevyžadovala textovou úpravu. Pro Google Play je stále vhodné připravit finální grafickou identitu včetně feature graphic a screenshotů.

## Verze
`versionName` zůstává `1.8`; `versionCode` zůstává `19`.

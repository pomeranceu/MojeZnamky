# Moje Známky 1.8 – checklist vydání na Google Play

## Stav zdrojového projektu
- `applicationId`: `cz.bakaprumery.app` (ponechat beze změny; název balíčku je v Play Console trvalý).
- `versionName`: `1.8`; `versionCode`: `19`.
- `minSdk`: 26; `targetSdk`: 37; `compileSdk`: 37.
- AGP: 9.4.1; Gradle Wrapper: 9.6.0.
- Projekt již nevynucuje JDK 25; Gradle JDK nastav v Android Studiu na JDK 17 nebo novější.
- V projektu není žádný `.jks`, `.keystore` ani heslo k upload klíči.

## Blokery před produkčním vydáním
1. Úspěšně synchronizovat Gradle a provést plný Release build na lokálním počítači s Android SDK 37.
2. Opravit všechny chyby `lintRelease` a kritické varování.
3. Doplnit prominentní in-app vysvětlení před zapnutím kontroly na pozadí: aplikace kontaktuje vybraný školní server, používá uložený token a kontroluje známky, přijaté zprávy a nástěnku.
4. Zpřístupnit zásady ochrany osobních údajů veřejně přes HTTPS a přidat jejich odkaz i do aplikace. HTML šablona v tomto balíčku obsahuje zástupná pole; není připravena ke zveřejnění.
5. Dokončit Data safety podle všech síťových toků a knihoven; návrh je v `DATA_SAFETY_REVIEW.md`.
6. Připravit vyhrazený testovací školní účet pro kontrolu Google Play; neposkytovat osobní školní účet.
7. Pořídit aktuální screenshoty skutečné aplikace bez osobních údajů studentů.
8. Připravit krátký a úplný popis aplikace, kontaktní e-mail a grafické podklady.
9. Vytvořit upload key a podepsaný AAB; upload key uchovávat bezpečně mimo repozitář a ZIP.
10. Nejprve vydat interní/uzavřenou testovací verzi a projít testovací plán.

## Google Play Console
- Vytvořit app listing: název `Moje Známky`, výchozí jazyk čeština, typ aplikace, bezplatná/placená volba.
- Zadat veřejný support e-mail (povinný) a případně web/telefon.
- Nastavit Play App Signing; vytvořit samostatný upload key.
- Doplnit App access, content rating, target audience, ads declaration, Data safety a privacy policy URL.
- Nové osobní účty vytvořené po 13. 11. 2023 musí před žádostí o produkční přístup provozovat uzavřený test s nejméně 12 testery, kteří zůstávají přihlášeni do testu souvisle alespoň 14 dní.

## Store listing assets
- Ikona 512×512 je přítomná v `app/src/main/ic_louncher-playstore.png`.
- Chybí finální feature graphic a skutečné screenshoty ze zařízení.
- Návrh textů je v `STORE_LISTING_DRAFT_CS.md`.

## Věci, které musí vlastník potvrdit
- Cílová věková skupina (zejména zda aplikace cílí i na děti pod 13 let).
- Zda je účet Play Console osobní nebo organizační a kdy byl vytvořen.
- Veřejné jméno vývojáře/provozovatele a kontaktní e-mail.
- Zda má škola / provozovatel Bakalářů nějaká omezení pro používání aplikace třetí strany; v popisu musí být jasně uvedeno, že jde o nezávislou aplikaci.

## Co zatím není potvrzeno
V tomto pracovním prostředí nebyl dokončen Gradle build ani testy na Android zařízení: wrapper nedokázal stáhnout Gradle 9.6.0 kvůli nedostupnému DNS a není zde Android SDK. Projekt tedy zatím není hotový k odeslání do produkce.

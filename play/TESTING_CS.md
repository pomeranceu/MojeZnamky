# Uzavřené testování a demonstrační účet

## 1. Platí pro účet požadavek 12 testerů / 14 dní?
Google vyžaduje pro **osobní** vývojářské účty založené **po 13. 11. 2023** uzavřený test s
**alespoň 12 testery, kteří jsou přihlášeni nepřetržitě 14 dní**, než lze požádat o produkční přístup.
Organizační účty se tento požadavek netýká.
Ověření: Play Console → Nastavení → Účet vývojáře (typ účtu, datum) a Přehled aplikace
(pokud je požadavek aktivní, Dashboard ukazuje kartu „Požádat o přístup do produkčního prostředí“
s počítadlem testerů a dnů).

## 2. Nastavení uzavřeného testu (Play Console)
1. Testování → Uzavřené testování → „Alpha“ (výchozí) → Vytvořit vydání.
2. Nahrát podepsaný `releases/MojeZnamky-1.0.1-vc21-signed.aab`, název vydání „1.0.1“,
   poznámky z `play/RELEASE_NOTES_1.0.1.md`.
3. Karta Testeři → seznam e-mailů (Google účty testerů) nebo Google skupina;
   zemi/oblast: Česko (+ Slovensko podle potřeby).
4. Zkopírovat **odkaz pro přihlášení k testu** (opt-in URL) a poslat testerům.
5. Odeslat vydání ke kontrole (uzavřený test také prochází kontrolou Googlu).
6. 14 dní nepřetržitě: nikoho z prvních 12 neodebírat, testeři se nesmí odhlásit.
   Den 1 = den, kdy je 12. tester přihlášený. Vést tabulku níže.
7. Po 14 dnech: Dashboard → Požádat o produkční přístup (dotazník o průběhu testu a zpětné vazbě –
   proto si průběžně zapisuj, co testeři hlásili a co se opravilo).

| # | Tester (jméno/iniciály) | Přihlášen dne | Nainstalováno | Zpětná vazba |
|---|---|---|---|---|
| 1 | | | | |
| … | | | | |
| 12 | | | | |

## 3. Pozvánka pro testery (zkopíruj)
> Ahoj! Testuju svou aplikaci **Moje Známky** – přehled známek, rozvrhu, absence a zpráv z Bakalářů.
> Než ji Google pustí veřejně, potřebuju 12 lidí, kteří ji budou mít **14 dní** nainstalovanou.
>
> 1. Pošli mi e-mail svého Google účtu, který máš v telefonu (Android 8 a novější).
> 2. Až tě přidám, otevři v telefonu tento odkaz: **<OPT-IN ODKAZ>** a klikni „Stát se testerem“.
> 3. Nainstaluj aplikaci z Google Play (odkaz je na stejné stránce).
> 4. Přihlas se **svým** školním účtem Bakalářů. Aplikace komunikuje jen se serverem tvé školy,
>    heslo neukládá a nemá vlastní server.
> 5. Nech ji nainstalovanou aspoň 14 dní a z testu se neodhlašuj. Občas ji otevři.
> 6. Chybu nebo nápad mi napiš na rebelscore.studio@gmail.com (ideálně se screenshotem
>    **bez** jmen a známek).
>
> Co prosím vyzkoušet: známky a průměry, přidání vlastní známky, rozvrh a přepínání týdnů,
> export rozvrhu do PDF/JPG, absenci, zprávy a nástěnku, oznámení, widget Novinky,
> tmavý režim, odhlášení.

## 4. Demonstrační účet pro kontrolu Google Play
**Nesmí** se použít osobní školní účet žáka ani provozovatele. Požadavek na školu nebo Bakaláře:

- Typ účtu: žák (případně rodič, aby šla ověřit omluvenka).
- Skutečný školní server Bakalářů přístupný přes HTTPS z internetu.
- **Fiktivní data**: smyšlené jméno, několik předmětů se známkami různých vah, rozvrh,
  absence, alespoň 1 přijatá zpráva a 1 položka nástěnky.
- Bez dvoufázového ověření, bez vazby na telefon/e-mail skutečné osoby.
- Platnost minimálně po dobu kontroly a ideálně trvale (Google kontroluje i aktualizace).
- Heslo vygenerované jen pro tento účet; v Play Console se zadává do App content → App access,
  nikam jinam (ne do Gitu, ne do chatu).

Text žádosti škole (návrh):
> Dobrý den, vyvíjím nezávislou aplikaci Moje Známky pro Android (klient systému Bakaláři).
> Pro schválení v Google Play potřebuji demonstrační žákovský účet s fiktivními daty, kterým se
> přihlásí pracovníci Googlu při kontrole aplikace. Účet nesmí obsahovat údaje skutečného žáka.
> Bylo by možné takový účet na vašem serveru zřídit? Děkuji, RebelsCore, rebelscore.studio@gmail.com

Pokud demonstrační účet nebude k dispozici, Google aplikaci s přihlášením pravděpodobně zamítne
(„App access“). Instrukce pro recenzenta jsou v `play/APP_CONTENT_CS.md`.

# Google Play – App content (podklady ověřené z kódu verze 1.0.1)

Vše níže vychází z kódu větve `release/1.0.1`. Formulář musí potvrdit provozovatel.

## Privacy policy
https://moje-znamky.cz/ochrana-soukromi.html
(od verze 1.0.2 odkaz v aplikaci; dříve https://rebelscorestudio.github.io/moje-znamky-privacy/)
(odkaz je nově i v aplikaci: Nastavení → Zásady ochrany osobních údajů)
Opravené znění (verze 1.2) je zveřejněné.

## Ads
Neobsahuje reklamy. (Závislosti: jen AndroidX Activity, AppCompat, ConstraintLayout, Material.)

## App access
Celá aplikace je za přihlášením školním účtem Bakalářů → zvolit „All or some functionality is restricted“.
Je potřeba **demonstrační školní účet** – nesmí to být osobní účet žáka. Požadavek na školu/Bakaláře:
- účet typu žák na skutečném HTTPS serveru Bakalářů, s fiktivními daty (známky, rozvrh, absence, zprávy, nástěnka),
- platný alespoň po dobu kontroly (ideálně trvale), bez 2FA,
- bez skutečných osobních údajů.

Instrukce pro recenzenta (doplnit server, jméno, heslo – nevymýšlet):
1. Spusťte aplikaci → „Zadat adresu serveru ručně“ → `<ADRESA SERVERU>`.
2. Přihlaste se: `<UŽIVATEL>` / `<HESLO>`.
3. Spodní lišta: Známky, Rozvrh, Absence, Pololetí, Zprávy, Nastavení.

## Data safety – doporučené odpovědi

> **Stav v Play Console (26. 11. 2026):** deklarováno jen „ID uživatelů“ a „Jiné zprávy v aplikaci“,
> nesdílí se, šifrováno při přenosu. To je obhajitelné: jméno, známky a absence se pouze stahují ze
> školního serveru a zařízení neopouštějí, takže podle definice Google nejsou „shromažďované“.
> Tabulka níže je konzervativnější varianta – měnit Console není nutné.
„Collect“ = data opouštějí zařízení. Aplikace je posílá jen na školní server zvolený uživatelem
(a datum na svatkyapi.cz, vyhledávací dotaz na sluzby.bakalari.cz – nejde o uživatelská data).

| Kategorie | Typ | Collected | Shared | Povinné | Účel |
|---|---|---|---|---|---|
| Personal info | Name | Ano (načítá se ze školního serveru a ukládá v zařízení) | Ne | Ano | App functionality, Account management |
| Personal info | User IDs (uživatelské jméno) | Ano | Ne | Ano | App functionality, Account management |
| Personal info | Other info (známky, absence, rozvrh) | Ano | Ne | Ano | App functionality |
| Messages | Other in-app messages (zprávy, nástěnka; text omluvenky) | Ano | Ne | Ano / omluvenka volitelná | App functionality |

- Encrypted in transit: **Ano** (pouze HTTPS, cleartext zakázán).
- Way to request deletion: aplikace nevytváří účty; data jsou jen v zařízení a na serveru školy.
  Uveďte, že odhlášení / vymazání dat aplikace odstraní lokální data; školní záznamy spravuje škola.
- Account creation: aplikace **neumožňuje vytvořit účet** (přihlášení existujícím školním účtem) →
  povinnost „account deletion URL“ se nevztahuje.
- Heslo: odesílá se jen při přihlášení a neukládá se.

Shared = Ne: přenos na server školy, kterou si uživatel sám zvolí, je uživatelem iniciovaný přenos
k poskytovateli služby, kterou uživatel očekává (výjimka v definici „sharing“).

## Target audience and content
**Rozhodnutí na provozovateli.** Bakaláře používají i základní školy (žáci od 6 let) a rodiče.
- Pokud zvolíte i skupiny pod 13 let, vztahují se na aplikaci pravidla Families. Aplikace je
  pravděpodobně splňuje (bez reklam, bez analytiky, bez SDK třetích stran), ale kontrola je přísnější.
- Zvolit jen 13+ je v pořádku pouze tehdy, když aplikaci opravdu necílíte na mladší děti
  (popis, grafika ani screenshoty nesmí cílit na malé děti).

## Content rating (IARC)
Kategorie: Reference, News, or Educational. Násilí/sex/drogy/hazard: ne.
Interakce uživatelů: aplikace umožňuje odeslat omluvenku škole a číst školní zprávy – odpovídat
pravdivě „uživatelé mohou komunikovat“ jen pokud to dotazník vyžaduje pro komunikaci se školou;
sdílení polohy: ne; nákupy: ne.

## Permissions
INTERNET, ACCESS_NETWORK_STATE, POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED – žádné citlivé
oprávnění vyžadující deklaraci. Přesné alarmy se nepoužívají (setAndAllowWhileIdle).
Foreground service: ne.

## Ostatní deklarace
Government app: Ne · Financial features: Ne · Health: Ne · News app: Ne ·
COVID: Ne · Data safety pro SDK: žádné SDK třetích stran.

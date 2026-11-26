# E-mail správci školy – žádost o demonstrační účet (KONCEPT, NEODESLÁNO)

**Komu:** správce systému Bakaláři na škole (adresu doplní provozovatel)
**Od:** rebelscore.studio@gmail.com
**Příloha:** `play/DEMO_ACCOUNT_ADMIN_CS.md` (technické požadavky; lze exportovat do PDF)

---

**Předmět:** Žádost o demonstrační žákovský účet v Bakalářích pro kontrolu aplikace v Google Play

Dobrý den,

vyvíjím nezávislou aplikaci **Moje Známky** pro Android (značka RebelsCore), která žákům přehledně
zobrazuje známky, rozvrh, absenci a zprávy ze systému Bakaláři. Aplikace komunikuje výhradně se
školním serverem přes HTTPS, nemá vlastní server a neukládá hesla.

Před zveřejněním v Google Play musí aplikaci zkontrolovat tým Googlu a k tomu potřebuje funkční
přihlašovací údaje. Nechci k tomu použít účet žádného skutečného žáka, proto Vás prosím o zřízení
**samostatného demonstračního účtu s fiktivními daty**:

- typ účtu **žák**, fiktivní jméno (např. „Demo Žák“), bez údajů skutečné osoby;
- samostatná nebo testovací třída, aby účet neviděl spolužáky ani skutečné zprávy;
- přihlášení jménem a heslem, **bez dvoufázového ověření**, heslo neexpirující během kontroly;
- přístup z internetu přes HTTPS bez omezení IP adres nebo země (kontroloři mohou být mimo ČR);
- několik fiktivních známek s různými vahami, rozvrh, pár zameškaných hodin, 1–2 zprávy
  v Komens a 1 položka na nástěnce.

Podrobné technické požadavky přikládám. Účet bude zadán pouze do Google Play Console
(sekce pro kontrolory) a nikam jinam. Kdykoli ho můžete zablokovat – prosím jen o předchozí
upozornění.

**Přihlašovací údaje prosím neposílejte e-mailem.** Předání domluvíme osobně, telefonicky nebo
přes sdíleného správce hesel. E-mailem stačí potvrdit adresu serveru.

Pokud by zřízení účtu na Vaší škole nebylo možné, budu vděčný i za doporučení, na koho se obrátit.

Děkuji za čas a ochotu.

S pozdravem
RebelsCore – vývojář aplikace Moje Známky
rebelscore.studio@gmail.com · https://moje-znamky.cz

---

## Poznámky pro provozovatele (neposílat)
- Doplnit adresáta a případně oslovení konkrétního správce.
- Odesílá provozovatel ze svého e-mailu; Claude e-mail neodesílá.
- Po získání účtu postupovat podle sekce „Pro vývojáře: po získání účtu“ v `play/DEMO_ACCOUNT_ADMIN_CS.md`.
- Osobní účet Bakalářů provozovatele se nepoužívá.

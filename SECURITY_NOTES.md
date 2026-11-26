# Moje Známky 1.8 – bezpečnost a spolehlivost upozornění

Datum úprav: 16. 11. 2026  
Bezpečnostní změny byly původně připraveny v iteraci 1.8. Aktuální sloučené sestavení: `versionName` 1.8, `versionCode` 19.

## Zabezpečení lokálních dat

- Známky, vlastní známky, profil, přijaté zprávy, rozvrh, docházka, podpis rodiče a seznamy již oznámených položek se ukládají pomocí AES-256-GCM.
- Klíč pro tato data je uložen v Android Keystore. Šifrované hodnoty jsou autentizované také názvem preference (AAD), aby nebylo možné zaměnit obsah různých položek.
- Starší prosté textové cache se při aktualizaci migrují. Při chybě migrace zůstane původní hodnota zachována; nepoužije se nešifrovaný fallback.
- Pokud se ciphertext nepodaří dešifrovat, aplikace jej nemaže ani nepřepisuje nově vytvořeným klíčem. Uživatel může být nucen znovu se přihlásit, ale uložená data se automaticky nezničí.
- Refresh token je samostatně šifrován AES-GCM klíčem v Android Keystore. Při chybě dešifrování zůstává uložená hodnota zachována.
- Odhlášení a změna školy odstraní účetní preference synchronním potvrzeným zápisem. Pokud zápis selže, původní hodnoty se obnoví a šifrovací klíče se nesmažou.
- Data známek, zpráv, absence a rozvrhu se již neukládají do `savedInstanceState`. Obnovuje se navigace a stav ovládacích prvků; data se načtou z šifrovaných cache nebo ze serveru.
- Skryté WebView prvky neukládají stav do obnovovaného hierarchického stavu obrazovky. JavaScript bridge `addJavascriptInterface` byl odstraněn; komunikace probíhá přes `evaluateJavascript`.
- Zálohování a přenos dat aplikace jsou vypnuté. Prostý HTTP provoz je zakázaný.

## Síť a WebView

- Požadavky služby upozornění používají HTTPS, pouze zvolený školní hostitel a port a nenásledují přesměrování.
- WebView blokuje cizí originy, smíšený obsah a přístup k souborům; chyby certifikátu vedou ke zrušení spojení.
- JavaScript zůstává zapnutý jen pro funkce webového rozhraní Bakalářů, které ho potřebují. Stránka nemá přímý přístup k metodám Java aplikace.
- Diagnostika nezapisuje obsah zpráv, známek ani přihlašovací údaje.

## Upozornění

- Po zapnutí upozornění nebo po ručním požadavku se naplánuje okamžitá kontrola.
- Po úspěšném běhu se plánuje další jednorázová kontrola přibližně za 15 minut; šestihodinová periodická úloha slouží jako záloha.
- Při síťové chybě se neúspěšná úloha opakuje podle systémového backoffu.
- Nová položka se uloží do historie jako oznámená až poté, co `NotificationManager.notify()` proběhne bez chyby. Při selhání zůstane položka nová a další kontrola ji může zkusit oznámit znovu.
- Oznámení po odemčení ukazují předmět a známku, resp. nadpis a odesílatele zprávy. Na zamčené obrazovce se zobrazí jen obecná verze („Nová známka“ / „Nová zpráva“) bez obsahu (`VISIBILITY_PRIVATE` + `setPublicVersion`). Po odhlášení se všechna oznámení aplikace smažou.
- Diagnostika uvádí stav oprávnění a kanálů oznámení a na podporovaných verzích Androidu i důvod, proč JobScheduler úlohu zatím nespustil.
- Po restartu telefonu se naplánované úlohy zachovávají a při otevření aplikace se ověří jejich dostupnost.

## Omezení doručování

Aplikace stále zjišťuje nové položky dotazováním Bakalářů. Android `JobScheduler` může běhy odložit kvůli Doze, stavu baterie, síťovým podmínkám, limitům aplikace nebo systémovému plánování. Interval 15 minut je požadovaný interval, nikoli záruka doručení do 15 minut. Okamžité push upozornění by vyžadovalo i serverovou podporu, například Firebase Cloud Messaging; samotná klientská aplikace je nemůže vynutit.

## Ověření

- Zkontrolována struktura zdrojového projektu, deklarace služby a pravidla zálohování.
- XML manifestu a prostředků je ověřeno XML parserem.
- Přidány lokální jednotkové testy logiky deduplikace upozornění.
- Pomocí JDK byla provedena kontrola parsování Java zdrojů; úplná kompilace nebyla možná.
- Gradle Wrapper se pokusil stáhnout Gradle 9.6.0, ale prostředí nemělo síťové připojení. Android SDK zde také není dostupné.
- APK proto nebylo sestaveno a aplikace nebyla otestována na fyzickém telefonu. Před distribucí je nutné v Android Studiu provést Gradle Sync, spustit `:app:testDebugUnitTest`, `lintRelease` a sestavit release APK/AAB.
- Na zařízení je nutné ověřit přihlášení, migraci starých dat, známky, vlastní známky, zprávy, nástěnku, rozvrh, docházku, restart, odhlášení, změnu školy a opakované upozornění po simulované chybě.


## Historická implementační poznámka – export rozvrhu (sloučeno do aktuální verze 1.8)
Export PDF se generuje lokálně z dat již načtených v aplikaci. Nová funkce nepřidává síťovou komunikaci, externí knihovny ani oprávnění pro přístup ke sdílenému úložišti. Uložení souboru používá systémový výběr umístění (Storage Access Framework); tisk používá systémové Print Framework Androidu.

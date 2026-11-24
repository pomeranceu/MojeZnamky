MOJE ZNÁMKY 1.8 – PŘÍPRAVA PRO GOOGLE PLAY

Aplikační identita
- Název: Moje Známky
- applicationId: cz.bakaprumery.app
- versionName: 1.8
- versionCode: 19
- minSdk: 26 (Android 8.0)
- compileSdk / targetSdk: 37
- Android Gradle Plugin: 9.4.1
- Gradle Wrapper: 9.6.0

Tento balíček je přípravná verze zdrojového projektu, nikoli hotové vydání.
Není v něm podepisovací klíč, APK ani AAB. Podepisovací klíč musí vytvořit a bezpečně
uchovávat vlastník aplikace; nikdy jej neposílej do chatu ani nevkládej do ZIPu.

PŘED VYDÁNÍM
1. Otevři složku MojeZnamky v kompatibilní verzi Android Studia.
2. V SDK Manageru nainstaluj Android SDK Platform 37 a Build Tools 36.0.0.
3. V Settings > Build Tools > Gradle vyber Gradle JDK 17 nebo novější (doporučený
   je kompatibilní JDK dodávaný s Android Studiem). Projekt už nevynucuje JDK 25.
4. Proveď Gradle Sync.
5. Spusť :app:testDebugUnitTest a :app:lintRelease.
6. Otestuj aplikaci na fyzickém zařízení podle PLAY_STORE_TEST_PLAN.md.
7. Doplň a zveřejni zásady ochrany osobních údajů; potom je vlož do Play Console
   a zpřístupni odkaz i v aplikaci.
8. Připrav demo školní účet pro kontrolu Google Play. Nepoužívej svůj osobní účet.
9. V Android Studiu zvol Build > Generate Signed Bundle / APK > Android App Bundle.
10. Nahraj podepsaný AAB do interního nebo uzavřeného testování v Play Console.

DŮLEŽITÉ O DATOVÉM TOKU
Aplikace se přihlašuje k existujícímu účtu Bakalářů a komunikuje přímo s HTTPS
adresou školy vybranou uživatelem. Neprovozuje centrální server pro studentská data.
Při přihlášení posílá uživatelské jméno a heslo na zvolený školní server; heslo se
v aplikaci trvale neukládá. Obnovovací token je uložen šifrovaně v Android Keystore.
Aplikace načítá ze školního serveru profil, známky, rozvrh, absenci a školní zprávy.
Při zapnutých upozorněních se školního serveru dotazuje i na pozadí. Uživatel může
v aplikaci odeslat omluvenku prostřednictvím Komens.

Pro katalog škol se používá veřejná služba Bakalářů (sluzby.bakalari.cz); pro svátky
svatkyapi.cz. Export PDF/JPG vzniká lokálně a ukládá se na místo vybrané uživatelem.

STAV OVĚŘENÍ
- Zdrojový projekt a konfigurace byly staticky zkontrolovány.
- Wrapper vyžaduje stažení Gradlu 9.6.0; v tomto pracovním prostředí DNS nedovolilo
  přístup na services.gradle.org.
- V pracovním prostředí není Android SDK, takže zde nebylo možné vytvořit APK/AAB,
  spustit lint ani provést instrumentované testy.
- Proto projekt není potvrzen jako buildovatelný ani připravený k veřejnému vydání.

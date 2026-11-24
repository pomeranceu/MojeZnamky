# Podepsaný Android App Bundle – návod

1. Otevři projekt v Android Studiu a proveď Gradle Sync.
2. Zkontroluj `app/build.gradle.kts`: první vydání má `versionName = "1.8"` a `versionCode = 19`.
3. Spusť `:app:testDebugUnitTest` a `:app:lintRelease`.
4. V menu zvol **Build > Generate Signed Bundle / APK**.
5. Vyber **Android App Bundle**.
6. Vytvoř nový upload keystore (RSA, minimálně 2048 bitů, dlouhá unikátní hesla).
7. Ulož `.jks` mimo zdrojový projekt a udělej bezpečnou offline zálohu. Heslo ani keystore neposílej nikomu a nepřidávej je do ZIPu/Git.
8. Vyber build variant `release` a vytvoř `.aab`.
9. V Google Play Console při prvním vydání aktivuj Play App Signing a použij samostatný upload key.
10. AAB nejdřív nahraj do interního nebo uzavřeného testování.

Pokud jsi keystore ztratil, nepřepisuj ho naslepo: při Play App Signing lze požádat o reset upload klíče, ale musí zůstat zachovaný identifikátor aplikace a správný přístup k Play Console.

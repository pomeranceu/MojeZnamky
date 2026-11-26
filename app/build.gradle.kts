import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// Podpis upload klíčem: cesta a hesla jsou jen v keystore.properties v kořeni projektu
// (v .gitignore, nikdy necommitovat). Bez souboru zůstane release build nepodepsaný.
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.isFile) keystorePropsFile.reader(Charsets.UTF_8).use { load(it) }
    // Alternativa bez souboru: proměnné prostředí nastavené jen pro jeden běh
    // (scripts/build-signed-aab.ps1 se na hesla zeptá a nikam je neukládá).
    mapOf(
        "storeFile" to "MZ_STORE_FILE", "storePassword" to "MZ_STORE_PASSWORD",
        "keyAlias" to "MZ_KEY_ALIAS", "keyPassword" to "MZ_KEY_PASSWORD",
    ).forEach { (key, env) ->
        if (getProperty(key).isNullOrBlank()) System.getenv(env)?.let { setProperty(key, it) }
    }
}
val hasUploadKey = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    .all { !keystoreProps.getProperty(it).isNullOrBlank() }

android {
    namespace = "cz.bakaprumery.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "cz.bakaprumery.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 23
        versionName = "1.0.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasUploadKey) {
            create("upload") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Ladicí verze se instaluje vedle verze z Google Play a nesahá na její data ani klíče.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            if (hasUploadKey) signingConfig = signingConfigs.getByName("upload")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    testImplementation(libs.junit)
    // Skutečné org.json pro unit testy (Android v nich má jen prázdné náhrady).
    testImplementation(libs.org.json)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}
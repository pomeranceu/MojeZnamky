plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "cz.bakaprumery.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "cz.bakaprumery.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 21
        versionName = "1.0.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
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
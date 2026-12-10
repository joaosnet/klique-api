// Regras puras do app (sem UI e sem banco): CSV do Gran, SRS, cronômetro, gamificação.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    android {
        namespace = "dev.joaosnet.omniflash.core.domain"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = libs.versions.androidMinSdk.get().toInt()
    }
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.datetime)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

// Tema claro/escuro e componentes gamificados (XP, sequência, barras, card de arrastar).
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.compiler)
}

kotlin {
    android {
        namespace = "dev.joaosnet.omniflash.core.designsystem"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = libs.versions.androidMinSdk.get().toInt()
    }
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(projects.core.domain)
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.ui)
            api(libs.compose.material3)
        }
    }
}

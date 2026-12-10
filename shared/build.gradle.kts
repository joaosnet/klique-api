// Raiz do app: navegação de 4 abas usada pelas cascas Android e desktop.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.compiler)
}

kotlin {
    android {
        namespace = "dev.joaosnet.omniflash.shared"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = libs.versions.androidMinSdk.get().toInt()
    }
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            api(projects.core.data)
            implementation(projects.core.designsystem)
            implementation(projects.feature.cards)
            implementation(projects.feature.questoes)
            implementation(projects.feature.plano)
            implementation(projects.feature.progresso)
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.ui)
            api(libs.compose.material3)
        }
    }
}

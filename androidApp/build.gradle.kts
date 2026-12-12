// Casca Android: só cria o banco, a fonte de CSV e chama a raiz do app (módulo :shared).
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

// Chave de assinatura de release: fica FORA do git.
// Ordem: variável OMNIFLASH_SIGNING (caminho do .properties) ou ~/.omniflash/signing/signing.properties.
// Sem o arquivo, o release sai sem assinatura (útil para CI só compilar).
val signingFile = (System.getenv("OMNIFLASH_SIGNING")
    ?.let { file(it) }
    ?: file("${System.getProperty("user.home")}/.omniflash/signing/signing.properties"))
    .takeIf { it.isFile }
val signingProps = Properties().apply { signingFile?.inputStream()?.use { load(it) } }

android {
    namespace = "dev.joaosnet.omniflash"
    // Compose 1.13 e androidx.core 1.19 exigem compilar contra a API 37.1; o alvo de execução continua 36.
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "dev.joaosnet.omniflash"
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidTargetSdk.get().toInt()
        versionCode = 12
        versionName = "0.6.0"
    }

    signingConfigs {
        if (signingFile != null) {
            create("release") {
                storeFile = file(signingProps.getProperty("storeFile"))
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            if (signingFile != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(projects.shared)
    implementation(projects.core.data)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)
}

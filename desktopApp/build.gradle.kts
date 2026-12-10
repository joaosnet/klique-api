import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// Casca desktop (Windows): cria o banco em ~/.omniflash e lê a pasta do Gran configurada.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

dependencies {
    implementation(projects.shared)
    implementation(projects.core.data)
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
}

compose.desktop {
    application {
        mainClass = "dev.joaosnet.omniflash.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "OmniFlash"
            packageVersion = "0.1.0"
        }
    }
}

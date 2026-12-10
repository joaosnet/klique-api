import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// Casca desktop (Windows): cria o banco em ~/.omniflash e lê a pasta do Gran configurada.
// Distribuição portátil (sem instalador): ./gradlew :desktopApp:createDistributable
// gera desktopApp/build/compose/binaries/main/app/OmniFlash/OmniFlash.exe com o Java embutido.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

dependencies {
    implementation(projects.shared)
    implementation(projects.core.data)
    implementation(projects.core.designsystem)
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
}

compose.desktop {
    application {
        mainClass = "dev.joaosnet.omniflash.desktop.MainKt"
        nativeDistributions {
            // Formatos de instalador ficam declarados, mas o app é distribuído como pasta portátil (zip).
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "OmniFlash"
            packageVersion = "0.4.0"
            description = "OmniFlash: seus erros viram nível"
            vendor = "joaosnet"
            modules("java.instrument", "java.sql", "java.naming", "jdk.unsupported")
            windows {
                iconFile.set(project.file("icons/omniflash.ico"))
                menuGroup = "OmniFlash"
            }
        }
    }
}

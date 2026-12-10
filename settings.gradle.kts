rootProject.name = "omniflash"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com[.]android.*")
                includeGroupByRegex("com[.]google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com[.]android.*")
                includeGroupByRegex("com[.]google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

include(
    ":core:domain",
    ":core:data",
    ":core:designsystem",
    ":feature:cards",
    ":feature:questoes",
    ":feature:plano",
    ":feature:progresso",
    ":shared",
    ":androidApp",
    ":desktopApp",
)

// Налаштування збірки: репозиторії плагінів і залежностей, перелік модулів проєкту
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "EnergyHousing"

// :app  – Android-застосунок (UI на Jetpack Compose)
// :core – бізнес-логіка (чистий Kotlin/JVM-модуль без залежності від Android)
include(":app")
include(":core")

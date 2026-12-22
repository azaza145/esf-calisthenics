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

rootProject.name = "ESF-Calisthenics"

include(":app")
// Pure Kotlin layers (Clean Architecture: model <- domain <- data)
include(":core:model")
include(":core:domain")
include(":core:data")
// Android UI layers
include(":core:designsystem")
include(":feature:assessment")
include(":feature:home")
include(":feature:training")
include(":feature:ranking")
include(":feature:skills")
include(":feature:events")
include(":feature:records")
include(":core:avatar3d")

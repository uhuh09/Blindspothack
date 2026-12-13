pluginManagement {
    includeBuild("build-logic")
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

rootProject.name = "spatial-audio-grounding"

include(":app")

include(":core:model")
include(":core:common")
include(":core:database")
include(":core:preferences")
include(":core:designsystem")

include(":engine:sensors")
include(":engine:detection")
include(":engine:calibration")
include(":engine:intervention")
include(":engine:safety")
include(":engine:audio")
include(":engine:haptics")

include(":feature:onboarding")
include(":feature:home")
include(":feature:grounding")
include(":feature:guardian")
include(":feature:insights")
include(":feature:settings")
include(":feature:support")

include(":wearable")
include(":benchmark")
include(":testing")

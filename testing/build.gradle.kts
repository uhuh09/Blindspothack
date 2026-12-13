plugins {
    alias(libs.plugins.grounding.jvm.library)
}

dependencies {
    api(project(":core:model"))
    api(project(":core:common"))
    api(libs.junit4)
    api(libs.kotlinx.coroutines.test)
    api(libs.turbine)
}

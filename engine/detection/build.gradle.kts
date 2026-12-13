plugins {
    alias(libs.plugins.grounding.jvm.library)
}

dependencies {
    api(project(":core:model"))
    api(project(":core:common"))
    testImplementation(project(":testing"))
}

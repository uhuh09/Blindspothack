plugins {
    alias(libs.plugins.grounding.android.feature)
}

dependencies {
    implementation(project(":core:database"))
    implementation(project(":core:preferences"))

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}

plugins {
    alias(libs.plugins.grounding.android.library)
}

dependencies {
    api(project(":core:model"))
    implementation(libs.androidx.datastore.preferences)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}

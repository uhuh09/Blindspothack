plugins {
    alias(libs.plugins.grounding.android.library)
}

dependencies {
    implementation(project(":core:model"))
    implementation(libs.androidx.datastore.preferences)
}

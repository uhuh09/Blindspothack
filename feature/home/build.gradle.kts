plugins {
    alias(libs.plugins.grounding.android.feature)
}

dependencies {
    implementation(project(":core:preferences"))
    implementation(project(":engine:intervention"))
}

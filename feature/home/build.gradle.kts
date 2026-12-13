plugins {
    alias(libs.plugins.grounding.android.feature)
}

dependencies {
    implementation(project(":feature:support"))
    implementation(project(":engine:intervention"))
}

plugins {
    alias(libs.plugins.grounding.android.feature)
}

dependencies {
    implementation(project(":feature:support"))
    implementation(project(":engine:intervention"))

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}

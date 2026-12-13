plugins {
    alias(libs.plugins.grounding.android.feature)
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:database"))
    implementation(project(":core:preferences"))
    implementation(project(":engine:intervention"))
    implementation(libs.androidx.activity.compose)

    testImplementation(project(":testing"))
    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}

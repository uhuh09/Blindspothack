plugins {
    alias(libs.plugins.grounding.android.library)
}

dependencies {
    implementation(project(":engine:detection"))
    implementation(libs.kotlinx.coroutines.android)
}

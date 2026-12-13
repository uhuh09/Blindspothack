plugins {
    alias(libs.plugins.grounding.android.library)
}

dependencies {
    implementation(project(":engine:intervention"))
    implementation(project(":engine:safety"))
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.kotlinx.coroutines.android)
}

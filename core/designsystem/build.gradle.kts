plugins {
    alias(libs.plugins.grounding.android.library)
    alias(libs.plugins.grounding.android.compose)
}

dependencies {
    api(project(":core:model"))
}

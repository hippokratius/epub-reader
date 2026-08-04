plugins {
    // Kein org.jetbrains.kotlin.android: AGP 9 bringt Kotlin-Support mit.
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

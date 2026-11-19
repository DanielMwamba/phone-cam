plugins {
    // AGP 9 compiles Kotlin itself (built-in Kotlin): no separate kotlin-android plugin.
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

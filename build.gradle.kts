// AGP 9 has Kotlin support built in; only the Compose compiler plugin is separate.
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10" apply false
}

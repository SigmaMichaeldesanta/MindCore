buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        // Override R8/D8 so litertlm-android:0.20.1 (Java 25 / major version 69 bytecode) dexes cleanly on AGP 8.8.2.
        classpath("com.android.tools:r8:9.5.39")
    }
}

plugins {
    id("com.android.application") version "8.8.2" apply false
    id("org.jetbrains.kotlin.android") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}

// Модуль :core – чиста бізнес-логіка житлового комплексу (розрахунки, симуляція, валідація).
// Не залежить від Android SDK, тому легко тестується звичайними JUnit-тестами.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation(libs.junit)
}

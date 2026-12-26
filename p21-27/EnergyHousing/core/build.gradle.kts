// Модуль :core – чиста бізнес-логіка житлового комплексу (розрахунки, симуляція, валідація).
// Не залежить від Android SDK, тому легко тестується звичайними JUnit-тестами.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kover)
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
    implementation(libs.kotlinx.coroutines.core)
    // ПР10–12: мережевий шар (Retrofit, OkHttp, Gson) – чисті JVM-бібліотеки
    api(libs.retrofit)
    api(libs.retrofit.converter.gson)
    api(libs.okhttp)
    api(libs.gson)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

kover { currentProject { createVariant("tests") { add("jvm") } } }

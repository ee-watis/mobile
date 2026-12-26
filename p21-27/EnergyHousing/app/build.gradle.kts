import java.util.Properties

// Модуль :app – Android-застосунок «Енергоефективний житловий комплекс»
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)   // компілятор Compose (замість composeOptions у Kotlin 2.x)
    alias(libs.plugins.roborazzi)        // скріншот-тести без емулятора
    alias(libs.plugins.ksp)              // генерація коду Room (DAO, Database)
    alias(libs.plugins.kover)            // ПР25: покриття коду тестами
}

// ПР27: шлях до keystore і паролі лежать у keystore.properties, який не потрапляє в Git.
// Якщо файлу немає (чужий комп'ютер, CI), release збирається непідписаним.
val keystoreFile = rootProject.file("keystore.properties")
val keystore = Properties().apply { if (keystoreFile.exists()) keystoreFile.inputStream().use(::load) }

android {
    namespace = "ua.kpi.energyhousing"
    compileSdk = 36

    defaultConfig {
        applicationId = "ua.kpi.energyhousing"
        minSdk = 24
        targetSdk = 36
        versionCode = 27
        versionName = "1.27.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystoreFile.exists()) create("release") {
            storeFile = rootProject.file(keystore.getProperty("storeFile"))
            storePassword = keystore.getProperty("storePassword")
            keyAlias = keystore.getProperty("keyAlias")
            keyPassword = keystore.getProperty("keyPassword")
        }
    }

    // ПР27: два варіанти застосунку. dev – з навчальними інструментами (імітація збоїв), prod – для користувачів.
    // Різні applicationId дозволяють встановити обидва на один телефон.
    flavorDimensions += "stand"
    productFlavors {
        create("dev") {
            dimension = "stand"
            isDefault = true
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            resValue("string", "app_name", "ЕкоДім DEV")
            buildConfigField("boolean", "DEMO_TOOLS", "true")
        }
        create("prod") {
            dimension = "stand"
            resValue("string", "app_name", "ЕкоДім")
            buildConfigField("boolean", "DEMO_TOOLS", "false")
        }
    }

    // Типи збірки: debug – для розробки, release – з оптимізацією R8
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
        }
        release {
            isMinifyEnabled = true   // R8: видалення невикористаного коду і обфускація
            isShrinkResources = true // видалення невикористаних ресурсів
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true // потрібно Robolectric для ресурсів
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // Власний модуль з бізнес-логікою
    implementation(project(":core"))

    // AndroidX + Jetpack Compose (версії через BOM)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    // ПР5: навігація між екранами
    implementation(libs.androidx.navigation.compose)

    // ПР7: ViewModel, LiveData, StateFlow у Compose
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.livedata.ktx)
    implementation(libs.androidx.runtime.livedata)
    implementation(libs.kotlinx.coroutines.core)

    // ПР8: локальна база даних Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // ПР11: збереження токена в DataStore (Preferences)
    implementation(libs.androidx.datastore.preferences)

    // ПР14, ПР16: мапа OpenStreetMap (osmdroid) – працює без API-ключа
    implementation(libs.osmdroid)

    // ПР23: поворот фото з метаданих EXIF
    implementation(libs.androidx.exifinterface)

    // ПР18: WorkManager – відкладені (заплановані) локальні сповіщення
    implementation(libs.androidx.work.runtime.ktx)

    // Стороння бібліотека для візуалізації даних (графіки; ПР2, ПР19)
    implementation(libs.vico.compose.m3)

    // Тільки для debug-збірки: інструменти Preview
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)

    // Локальні тести: JUnit + Robolectric + Roborazzi (скріншоти)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.work.testing)
}

// ПР25: у звіт про покриття входить і модуль :core; згенерований код (Room, Compose) не рахуємо
dependencies { kover(project(":core")) }
kover {
    // Окремий варіант: інакше звіт запускав би тести всіх чотирьох збірок
    currentProject { createVariant("tests") { add("devDebug") } }
    reports {
        filters {
            excludes {
                classes("*_Impl*", "*ComposableSingletons*", "*.BuildConfig", "*.R", "*.R$*")
                annotatedBy("androidx.compose.ui.tooling.preview.Preview")
            }
        }
    }
}

// Усі перевірки однією командою: ./gradlew qualityCheck
tasks.register("qualityCheck") {
    group = "verification"
    description = "Тести :core і :app, Android Lint та звіт про покриття"
    dependsOn(":core:test", "testDevDebugUnitTest", "lintProdRelease", "koverHtmlReportTests", "koverXmlReportTests")
}

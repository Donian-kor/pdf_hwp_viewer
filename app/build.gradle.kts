import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val signingProps = Properties().apply {
    val f = rootProject.file("signing.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun signingValue(propKey: String, envKey: String): String? =
    signingProps.getProperty(propKey) ?: System.getenv(envKey)

val storePath = signingValue("release.storeFile", "SIGNING_STORE_FILE")
val storePass = signingValue("release.storePassword", "SIGNING_STORE_PASSWORD")
val keyAliasValue = signingValue("release.keyAlias", "SIGNING_KEY_ALIAS")
val keyPass = signingValue("release.keyPassword", "SIGNING_KEY_PASSWORD")
val hasSigning = listOf(storePath, storePass, keyAliasValue, keyPass).all { !it.isNullOrBlank() }

android {
    namespace = "kr.docuview.app"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "kr.docuview.app"
        minSdk = 28
        targetSdk = 36
        versionCode = 7
        versionName = "1.6.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        compose = true
    }

    signingConfigs {
        if (hasSigning) {
            create("release") {
                storeFile = rootProject.file(storePath!!)
                storePassword = storePass
                keyAlias = keyAliasValue
                keyPassword = keyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (hasSigning) signingConfigs.getByName("release") else null
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        android {
            compilerOptions {
                jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
            }
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    // Keep the in-app privacy policy in sync with the single source of truth at the project root.
    val privacyAssetsDir = layout.buildDirectory.dir("generated/assets/privacy")
    val copyPrivacyPolicy = tasks.register("copyPrivacyPolicy", Copy::class) {
        from(rootProject.file("privacy-policy.html"))
        into(privacyAssetsDir)
    }
    sourceSets {
        getByName("main") {
            assets.srcDir { privacyAssetsDir }
        }
        // MigrationTestHelper가 v1/v2 스키마 JSON을 찾으려면 androidTest 에셋에
        // 스키마 디렉터리가 포함돼야 한다.
        getByName("androidTest") {
            assets.srcDir("schemas")
        }
    }
    tasks.matching {
        it.name == "mergeDebugAssets" ||
            it.name == "mergeReleaseAssets" ||
            it.name == "generateReleaseLintVitalReportModel" ||
            it.name == "lintVitalAnalyzeRelease"
    }.configureEach { dependsOn(copyPrivacyPolicy) }
}

gradle.taskGraph.whenReady {
    val wantsRelease = allTasks.any { it.name == "assembleRelease" || it.name == "bundleRelease" }
    if (wantsRelease && !hasSigning) {
        throw GradleException(
            "릴리즈 서명 정보가 없습니다. signing.properties 또는 SIGNING_* 환경 변수를 설정하세요.",
        )
    }
}

// Room 스키마 JSON을 app/schemas/에 내보낸다. DB 버전을 올릴 때 마이그레이션
// 검증(MigrationTestHelper)의 기준이 되며, 과거 스키마가 사라지는 것을 막는다.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Room 2.8.5의 스키마 번들 클래스(SchemaBundle/FieldBundle 등)는 kotlinx.serialization
// 1.8.1로 컴파일돼 있다. 그런데 android.dependency.useConstraints=true인 이 프로젝트에서
// AGP가 주입하는 strictly 1.7.3 하한이 1.8.1을 억눌러, MigrationTestHelper가 스키마 JSON을
// 파싱할 때 AbstractMethodError(GeneratedSerializer.typeParametersSerializers)가 났다.
// Room이 선언한 버전을 그대로 쓰도록 serialization을 1.8.1로 고정한다.
configurations.configureEach {
    resolutionStrategy {
        force("org.jetbrains.kotlinx:kotlinx-serialization-core:1.8.1")
        force("org.jetbrains.kotlinx:kotlinx-serialization-core-jvm:1.8.1")
        force("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
        force("org.jetbrains.kotlinx:kotlinx-serialization-json-jvm:1.8.1")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    testImplementation("junit:junit:4.13.2")
    debugImplementation("androidx.compose.ui:ui-tooling")

    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.room:room-testing:2.8.5")
}

import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

fun computeRelayServerBuildSha256(serverDir: java.io.File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val files = if (serverDir.exists()) {
        serverDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.relativeTo(serverDir).invariantSeparatorsPath }
            .toList()
    } else {
        emptyList()
    }
    if (files.isEmpty()) {
        digest.update("ghost-relay-wire-v2".toByteArray(Charsets.UTF_8))
    } else {
        for (file in files) {
            val relPath = file.relativeTo(serverDir).invariantSeparatorsPath
            val normalized = file.readText(Charsets.UTF_8).replace("\r\n", "\n")
            digest.update(relPath.toByteArray(Charsets.UTF_8))
            digest.update(0.toByte())
            digest.update(normalized.toByteArray(Charsets.UTF_8))
            digest.update(0.toByte())
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

val relayBuildSha256 = computeRelayServerBuildSha256(
    file("src/main/java/com/ghostkey/relay/server")
)

val syncWebUiAssets by tasks.registering(Sync::class) {
    from(rootProject.file("../server/public")) {
        include(
            "index.html",
            "app.css",
            "app.js",
            "ghostkey-core.mjs",
            "ghostkey-ui.mjs",
            "ghostkey-i18n.mjs",
            "openpgp.min.js"
        )
    }
    into(layout.buildDirectory.dir("generated/webui-assets/webui"))
}

android {
    namespace = "com.ghostkey.relay"
    compileSdk = 34

    sourceSets {
        getByName("main") {
            assets.srcDir(layout.buildDirectory.dir("generated/webui-assets"))
        }
    }

    val ciVersionCode = (project.findProperty("versionCode") as? String)?.toIntOrNull() ?: 1
    val ciVersionName = (project.findProperty("versionName") as? String)
        ?.takeIf { it.isNotBlank() }
        ?: "1.0.0"

    signingConfigs {
        create("release") {
            val ksFile = System.getenv("RELEASE_KEYSTORE_PATH")
            if (!ksFile.isNullOrBlank()) {
                storeFile = file(ksFile)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD") ?: ""
                keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: "ghostkey"
                keyPassword = System.getenv("RELEASE_KEYSTORE_PASSWORD") ?: ""
            }
        }
    }

    defaultConfig {
        applicationId = "com.ghostkey.relay"
        minSdk = 26
        targetSdk = 34
        versionCode = ciVersionCode
        versionName = ciVersionName

        buildConfigField("String", "RELAY_BUILD_SHA256", "\"$relayBuildSha256\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Use release keystore when available (CI); omit signing otherwise
            // so F-Droid can apply its own signature cleanly.
            val releaseConfig = signingConfigs.findByName("release")
            signingConfig = if (releaseConfig?.storeFile != null) releaseConfig else null
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/DEPENDENCIES"
            excludes += "META-INF/INDEX.LIST"
            excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
            excludes += "META-INF/versions/**"
            excludes += "META-INF/*.version"
            excludes += "META-INF/*.kotlin_module"
            excludes += "kotlin/**/*.kotlin_builtins"
        }
    }
}

dependencies {
    // AndroidX & Lifecycle (100% FOSS)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("androidx.activity:activity-compose:1.9.1")

    // Jetpack Compose BOM (matches :app)
    val composeBom = platform("androidx.compose:compose-bom:2024.08.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    // Kotlin Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // QR Code Matrix Generation (FOSS, no CameraX / Play Services)
    implementation("com.google.zxing:core:3.5.3")

    // Unit testing (JVM)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

tasks.named("preBuild") {
    dependsOn(syncWebUiAssets)
}

import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

fun readDotEnvValue(key: String): String {
    val files = listOf(rootProject.file(".env"), rootProject.file(".env.example"))
    for (file in files) {
        if (!file.exists()) continue
        val props = Properties()
        file.inputStream().use { props.load(it) }
        val value = props.getProperty(key)?.trim().orEmpty()
        if (value.isNotEmpty()) return value
    }
    return ""
}

android {
    namespace = "com.usic.player"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.aistudio.usicplayer.kxmzqr"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        val googleClientId = readDotEnvValue("VITE_GOOGLE_CLIENT_ID")
        buildConfigField("String", "GOOGLE_CLIENT_ID", "\"${googleClientId.replace("\"", "\\\"")}\"")
        val lyprioBaseUrl = readDotEnvValue("LYPRIO_BASE_URL")
        buildConfigField("String", "LYPRIO_BASE_URL", "\"${lyprioBaseUrl.replace("\"", "\\\"")}\"")
        val lyprioHmacKey = readDotEnvValue("LYPRIO_HMAC_KEY")
        buildConfigField("String", "LYPRIO_HMAC_KEY", "\"${lyprioHmacKey.replace("\"", "\\\"")}\"")

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            // Required for 16 KB page-size alignment of native .so libraries (Android 15+ / Play).
            useLegacyPackaging = false
        }
    }

    sourceSets.getByName("main").java.directories.add("build/generated/source/uniffi")
}

val rustCoreDir = rootProject.file("rust_core")
val rustBuildScript = rootProject.file("rust_core/build-android.sh")

fun hasExecutableOnPath(name: String): Boolean {
    val pathEnv = System.getenv("PATH").orEmpty()
    val dirs = pathEnv.split(File.pathSeparatorChar).filter { it.isNotBlank() }
    val userCargo = File(System.getProperty("user.home"), ".cargo/bin/$name")
    if (userCargo.exists() && userCargo.canExecute()) return true
    return dirs.any { dir ->
        val candidate = File(dir, name)
        candidate.exists() && candidate.canExecute()
    }
}

fun hasAndroidNdk(): Boolean {
    val direct = System.getenv("ANDROID_NDK_HOME") ?: System.getenv("ANDROID_NDK_ROOT")
    if (!direct.isNullOrBlank() && File(direct).isDirectory) return true
    val sdkRoots = listOfNotNull(System.getenv("ANDROID_SDK_ROOT"), System.getenv("ANDROID_HOME"))
    return sdkRoots.any { root ->
        val ndkDir = File(root, "ndk")
        ndkDir.isDirectory && !ndkDir.listFiles().isNullOrEmpty()
    }
}

val buildRustCore = tasks.register<Exec>("buildRustCore") {
    group = "rust"
    description = "Builds rust_core (libusic_core.so) via cargo-ndk and generates UniFFI Kotlin bindings."
    workingDir = rustCoreDir
    environment("RUSTFLAGS", "-C link-arg=-Wl,-z,max-page-size=16384")
    commandLine("bash", rustBuildScript.absolutePath)

    inputs.dir(rustCoreDir.resolve("src"))
    inputs.file(rustCoreDir.resolve("Cargo.toml"))
    inputs.file(rustCoreDir.resolve("uniffi.toml"))
    outputs.dir(layout.projectDirectory.dir("src/main/jniLibs"))
    outputs.dir(layout.buildDirectory.dir("generated/source/uniffi"))

    onlyIf {
        val ready = rustBuildScript.exists() &&
            hasExecutableOnPath("cargo") &&
            hasExecutableOnPath("cargo-ndk") &&
            hasAndroidNdk()
        if (!ready) {
            logger.lifecycle("Skipping buildRustCore: cargo, cargo-ndk, or Android NDK not installed; using Kotlin fallback.")
        }
        ready
    }
}

tasks.named("preBuild") {
    dependsOn(buildRustCore)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.coil.compose)
    implementation(libs.okhttp)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.palette.ktx)
    implementation(libs.androidx.browser)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.haze)
    implementation(libs.innertubex)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.ktor.client.encoding)

    val uniffiGeneratedDir = file("build/generated/source/uniffi")
    if (uniffiGeneratedDir.exists() && !uniffiGeneratedDir.listFiles().isNullOrEmpty()) {
        implementation("net.java.dev.jna:jna:5.17.0@aar")
    }

    coreLibraryDesugaring(libs.desugar.jdk.libs)

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

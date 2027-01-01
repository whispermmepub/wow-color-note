import java.security.MessageDigest
import java.util.Base64
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing comes from the environment or an untracked
// keystore.properties file in the project root:
//   storeFile / storePassword / keyAlias / keyPassword
// (or WOW_RELEASE_STORE_FILE / _STORE_PASSWORD / _KEY_ALIAS / _KEY_PASSWORD).
// No signing secrets ever live in the repository.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(prop: String, env: String): String? =
    System.getenv(env) ?: keystoreProps.getProperty(prop)

val releaseStoreFile = signingValue("storeFile", "WOW_RELEASE_STORE_FILE")
val releaseStorePassword = signingValue("storePassword", "WOW_RELEASE_STORE_PASSWORD")
val releaseKeyAlias = signingValue("keyAlias", "WOW_RELEASE_KEY_ALIAS")
val releaseKeyPassword = signingValue("keyPassword", "WOW_RELEASE_KEY_PASSWORD")
val hasReleaseSigning = listOf(
    releaseStoreFile, releaseStorePassword, releaseKeyAlias, releaseKeyPassword
).all { !it.isNullOrBlank() }

android {
    namespace = "com.whispermmepub.wowcolornote"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.whispermmepub.wowcolornote"
        minSdk = 26
        targetSdk = 35
        versionCode = 8
        versionName = "1.1.3"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    packaging {
        jniLibs {
            // libwowasr.so is stored uncompressed and page-aligned in the APK.
            useLegacyPackaging = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.activity:activity-ktx:1.10.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("com.github.chanmratekoko:myanmar-calendar:1.1.1.RELEASE")

    testImplementation("junit:junit:4.13.2")
    // Real org.json for JVM unit tests (Android stub throws otherwise).
    testImplementation("org.json:json:20240303")
}

// libwowasr.so is stored base64-encoded in native-libs/ because the
// GitHub connector used to save this source accepts UTF-8 text only.
// Decode the exact original bytes (SHA-256 verified) before building,
// so any Gradle/CI build produces the same APK as the tested v1.1.3.
val nativeLibSha256 = mapOf(
    "arm64-v8a" to "422dc0b5796822c107c3a2b12c006465f1af97faadb44855a3c8a5811364b093",
    "armeabi-v7a" to "f9edce5c81f3532a925c914a0ba49d24d8f59afbba0a5dddf3bd1cda44d282a3",
    "x86_64" to "ca586a70c81f29dea7cec9932a73703e0aba382d84627ef5b9e4a503591e5d93"
)
val decodeNativeLibs by tasks.registering {
    doLast {
        nativeLibSha256.forEach { (abi, want) ->
            val parts = rootProject.file("native-libs/$abi")
                .listFiles { f -> f.name.startsWith("libwowasr.so.b64.part") }
                ?.sortedBy { it.name }
                ?: error("Missing native-libs/$abi base64 parts")
            val bytes = Base64.getMimeDecoder()
                .decode(parts.joinToString("") { it.readText() })
            val got = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }
            check(got == want) { "SHA-256 mismatch for $abi libwowasr.so: $got" }
            val dst = file("src/main/jniLibs/$abi/libwowasr.so")
            dst.parentFile.mkdirs()
            if (!dst.exists() || !dst.readBytes().contentEquals(bytes)) {
                dst.writeBytes(bytes)
            }
        }
    }
}
tasks.named("preBuild") { dependsOn(decodeNativeLibs) }

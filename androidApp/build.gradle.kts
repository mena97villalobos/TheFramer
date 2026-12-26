/**
 * The installable Android app. AGP 9 does not let com.android.application share a module with Kotlin Multiplatform, so
 * the screens live in the KMP library :shared and this module turns them into an APK: application id, version and the
 * launcher Activity.
 */
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.detekt)
}

// A release build comes out unsigned, and Android installs no unsigned APK: release.yml signs it afterwards, in a job
// of its own, so that the signing key is never where Gradle and its plugins run. To try a release build on a phone,
// -PdebugSignedRelease=true signs it with this machine's debug key.
val debugSignedRelease: Boolean = providers.gradleProperty("debugSignedRelease").orNull == "true"

// The Smithsonian Open Access API key (api.data.gov). Whatever is compiled into an app can be read out of it, so the
// published one carries the public DEMO_KEY, whose limit counts per internet connection. For a build of your own with
// your own key: -PsmithsonianApiKey=…
val smithsonianApiKey: String =
    providers.gradleProperty("smithsonianApiKey").orNull?.takeIf { it.isNotBlank() } ?: "DEMO_KEY"
check(smithsonianApiKey.all { it.isLetterOrDigit() || it == '_' }) {
    "The Smithsonian API key must be letters and digits only."
}

kotlin {
    jvmToolchain(libs.versions.jdk.get().toInt())
}

android {
    namespace = "com.mena97villalobos.theframer"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "com.mena97villalobos.theframer"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        // A release passes both: -PappVersionCode=… -PappVersionName=….
        versionCode = providers.gradleProperty("appVersionCode").orNull?.toIntOrNull() ?: 1
        versionName = providers.gradleProperty("appVersionName").orNull ?: "0.0.0-dev"
        buildConfigField("String", "SMITHSONIAN_API_KEY", "\"$smithsonianApiKey\"")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.toVersion(libs.versions.jdk.get())
        targetCompatibility = JavaVersion.toVersion(libs.versions.jdk.get())
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            if (debugSignedRelease) signingConfig = signingConfigs.getByName("debug")
        }
    }

    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlin.test.junit)
}

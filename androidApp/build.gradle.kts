import java.util.Properties

/**
 * The installable Android app. AGP 9 does not let com.android.application share a module with Kotlin Multiplatform, so
 * the screens live in the KMP library :shared and this module turns them into an APK: application id, version,
 * signing and the launcher Activity.
 */
plugins {
    id("com.mena97villalobos.android.app")
}

// Release signing: keystore.properties locally, or the ANDROID_KEYSTORE_* / ANDROID_KEY_* environment variables a
// release workflow sets. A release build without them FAILS (verifyReleaseSigning below) instead of being signed with
// the debug key: an APK signed with a debug key must never reach appdist, where the first upload pins the signer.
// `-PallowDebugSignedRelease=true` signs it with the debug key, for local checks only.
val keystoreProperties = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

fun signingValue(propKey: String, envKey: String): String? =
    (keystoreProperties.getProperty(propKey) ?: providers.environmentVariable(envKey).orNull)?.takeIf { it.isNotBlank() }

val signingValues: Map<String, String?> = mapOf(
    "storeFile / ANDROID_KEYSTORE_PATH" to signingValue("storeFile", "ANDROID_KEYSTORE_PATH"),
    "storePassword / ANDROID_KEYSTORE_PASSWORD" to signingValue("storePassword", "ANDROID_KEYSTORE_PASSWORD"),
    "keyAlias / ANDROID_KEY_ALIAS" to signingValue("keyAlias", "ANDROID_KEY_ALIAS"),
    "keyPassword / ANDROID_KEY_PASSWORD" to signingValue("keyPassword", "ANDROID_KEY_PASSWORD"),
)
// As appdist: a relative path is from this module's folder.
val releaseStoreFile: File? = signingValues.getValue("storeFile / ANDROID_KEYSTORE_PATH")?.let { file(it) }
val allowDebugSignedRelease: Boolean = providers.gradleProperty("allowDebugSignedRelease").orNull == "true"

// Null when release signing is complete; otherwise what is wrong, as the build failure says it.
val releaseSigningProblem: String? = run {
    val missing = signingValues.filterValues { it == null }.keys
    when {
        missing.isNotEmpty() -> "missing ${missing.joinToString(", ")}"
        releaseStoreFile?.isFile != true -> "the keystore file does not exist: ${releaseStoreFile?.path}"
        else -> null
    }
}

android {
    namespace = "com.mena97villalobos.theframer"
    // compileSdk, targetSdk, minSdk (platform.android.minSdk) and the Java level come from the platform.

    defaultConfig {
        applicationId = "com.mena97villalobos.theframer"
        // A release passes both: -PappVersionCode=… -PappVersionName=….
        versionCode = providers.gradleProperty("appVersionCode").orNull?.toIntOrNull() ?: 1
        versionName = providers.gradleProperty("appVersionName").orNull ?: "0.0.0-dev"
    }

    signingConfigs {
        if (releaseSigningProblem == null) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = signingValues.getValue("storePassword / ANDROID_KEYSTORE_PASSWORD")
                keyAlias = signingValues.getValue("keyAlias / ANDROID_KEY_ALIAS")
                keyPassword = signingValues.getValue("keyPassword / ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.findByName("release")
                ?: if (allowDebugSignedRelease) signingConfigs.getByName("debug") else null
        }
    }

    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

// Fails a release build at execution time, never at configuration, so debug builds and IDE syncs work without keys.
val verifyReleaseSigning = tasks.register("verifyReleaseSigning") {
    description = "Fails unless release signing is configured (or -PallowDebugSignedRelease=true)."
    val problem = releaseSigningProblem.takeUnless { allowDebugSignedRelease }
    doLast {
        if (problem != null) {
            throw GradleException(
                "Release signing is not configured ($problem). Set storeFile, storePassword, keyAlias and keyPassword " +
                    "in keystore.properties, or the environment variables ANDROID_KEYSTORE_PATH, ANDROID_KEYSTORE_PASSWORD, " +
                    "ANDROID_KEY_ALIAS and ANDROID_KEY_PASSWORD. For a local check only, -PallowDebugSignedRelease=true " +
                    "signs the release with the debug key; never upload that APK.",
            )
        }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(verifyReleaseSigning) }

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlin.test.junit)
}

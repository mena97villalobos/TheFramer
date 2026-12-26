// The app's screens and logic, in Kotlin Multiplatform so an iOS target can be added later.
// Android-only code (Photo Picker, Bitmap encoding, SSDP sockets, token storage) sits in androidMain behind expect/actual.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.detekt)
}

kotlin {
    jvmToolchain(libs.versions.jdk.get().toInt())
    android {
        namespace = "com.mena97villalobos.theframer.shared"
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
        // Runs commonTest and androidHostTest on this machine: testAndroidHostTest.
        withHostTest { }
        // The lists of artworks in src/androidMain/assets/gallery: without this the KMP library plugin leaves them out.
        androidResources {
            enable = true
        }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.designsystem)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.ktor.client.websockets)
            implementation(libs.ktor.network)
            implementation(libs.ktor.network.tls)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.exifinterface)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
        getByName("androidHostTest").dependencies {
            // The fake Frame TV the protocol tests talk to, in process.
            implementation(libs.ktor.server.cio)
            implementation(libs.ktor.server.websockets)
            implementation(libs.ktor.client.okhttp)
        }
    }
}

// The design system is compiled against older versions of these; without a word from here the app would get those.
dependencies {
    constraints {
        listOf(
            libs.held.androidx.core,
            libs.held.androidx.lifecycle,
            libs.held.compose.material3,
            libs.held.compose.resources,
            libs.held.lifecycle,
        ).forEach { add("commonMainImplementation", it) }
    }
}

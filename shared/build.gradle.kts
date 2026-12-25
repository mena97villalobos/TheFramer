// The app's screens and logic, in Kotlin Multiplatform so an iOS target can be added later (platform.kmp.targets).
// Android-only code (Photo Picker, Bitmap encoding, SSDP sockets, token storage) sits in androidMain behind expect/actual.
plugins {
    id("com.mena97villalobos.kmp.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    android {
        namespace = "com.mena97villalobos.theframer.shared"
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
            implementation(appLibs.ktor.client.websockets)
            implementation(appLibs.ktor.network)
            implementation(appLibs.ktor.network.tls)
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

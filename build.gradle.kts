import dev.detekt.gradle.Detekt
import dev.detekt.gradle.extensions.DetektExtension

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

// `detektAll` checks every source set. `-Pdetekt.autoCorrect` lets the formatting rules fix what they find.
subprojects {
    pluginManager.withPlugin("dev.detekt") {
        dependencies {
            "detektPlugins"(rootProject.libs.detekt.rules.ktlint.wrapper)
            "detektPlugins"(rootProject.libs.detekt.compose.rules)
        }
        extensions.configure<DetektExtension> {
            config.setFrom(rootProject.layout.projectDirectory.file("config/detekt.yml"))
            buildUponDefaultConfig = true
            parallel = true
            autoCorrect = providers.gradleProperty("detekt.autoCorrect").isPresent
        }
        tasks.withType<Detekt>().configureEach {
            exclude { "/build/" in it.file.invariantSeparatorsPath }
        }
        tasks.register("detektAll") {
            group = "verification"
            description = "Runs detekt over every source set in this module."
            // A multiplatform module has one task for each source set, and a plain `detekt` without sources.
            dependsOn(
                provider {
                    val plain = tasks.named<Detekt>("detekt").get()
                    val bySourceSet = tasks.withType<Detekt>().names.filter { it.endsWith("SourceSet") }
                    if (plain.source.isEmpty) bySourceSet else listOf("detekt")
                },
            )
        }
    }
}

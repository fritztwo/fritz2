import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask
import dev.fritz2.gradle.npm

plugins {
    id(libs.plugins.kotlin.multiplatform.get().pluginId)
    alias(libs.plugins.google.ksp)
    id("fritz2-jvm-conventions")
}

kotlin {
    jvm() // needed for kspCommonMainMetadata

    js {
        browser {
            commonWebpackConfig {
                cssSupport {
                    enabled = true
                }
            }
        }
        binaries.executable()
    }

    sourceSets {
        all {
            languageSettings.apply {
                optIn("kotlin.ExperimentalStdlibApi")
            }
        }
        commonMain {
            dependencies {
                implementation(project(":headless"))
            }
            kotlin.srcDir("build/generated/ksp/metadata/commonMain/kotlin")
        }
        jsMain {
            dependencies {
                implementation(npm(libs.tailwindcss.core))
                implementation(npm(libs.tailwindcss.postcss))
                implementation(npm(libs.postcss.core))
                implementation(npm(libs.postcss.loader))
            }
        }
    }
}

dependencies {
    kspCommonMainMetadata(project(":lenses-annotation-processor"))
}

// KSP tasks are no compilation tasks since KSP2, but read the generated sources of `commonMain` as well
project.tasks.matching { it is KotlinCompilationTask<*> || it.name.startsWith("ksp") }.configureEach {
    if (name != "kspCommonMainKotlinMetadata") {
        dependsOn("kspCommonMainKotlinMetadata")
    }
}

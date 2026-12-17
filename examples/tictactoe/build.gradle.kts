
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

plugins {
    id(libs.plugins.kotlin.multiplatform.get().pluginId)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.ksp)
    id("fritz2-jvm-conventions")
}

repositories {
    mavenCentral()
}

kotlin {
    jvm() // needed for kspCommonMainMetadata
    js {
        browser {
            webpackTask {
                cssSupport {
                    enabled.set(true)
                }
            }
        }
    }.binaries.executable()

    sourceSets {
        commonMain {
            dependencies {
                implementation(project(":core"))
            }
            kotlin.srcDir("build/generated/ksp/metadata/commonMain/kotlin")
        }
        jsMain {
            dependencies {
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

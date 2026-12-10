import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsPlugin
import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsPlugin.Companion.kotlinNodeJsEnvSpec

plugins {
    id(libs.plugins.kotlin.multiplatform.get().pluginId) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.google.ksp) apply false
    alias(libs.plugins.jetbrains.dokka)
    alias(libs.plugins.jetbrains.binary.validator)
    signing
}

allprojects {
    //manage common setting and dependencies
    repositories {
        mavenCentral()
    }

    // We use a fixed NodeJS LTS version since there are NPM dependencies that are not yet
    // compatible with newer node versions. In our case, this is cliui.
    // Have a look at https://nodejs.org/en/about/previous-releases for the available node
    // versions. 
    // NodeJS v20 is supported until April 2026.
    plugins.withType<NodeJsPlugin> {
        kotlinNodeJsEnvSpec.apply {
            version = "20.19.6"
            download = true
        }
    }
}

subprojects {
    group = "dev.fritz2"
    version = "1.0-SNAPSHOT"
}

dependencies {
    // Dokka v2 needs to explicitly know which modules to include in the
    // aggregated documentation (used as part of the website):
    dokka(project(":core"))
    dokka(project(":headless"))
    dokka(project(":serialization"))
    dokka(project(":lenses-annotation-processor"))
}

tasks.dokkaHtmlMultiModule.configure {
    outputDirectory.set(rootDir.resolve("api"))
}

tasks.register("metadataToWww") {
    val fritz2Version: String = subprojects.find { it.name == "core" }?.version?.toString() ?: ""
    val kotlinVersion: String = libs.versions.kotlin.get()
    val kspVersion: String = libs.versions.ksp.get()
    doLast {
        File(rootDir.resolve("www/src/_data"), "fritz2.json").writeText(
            """
                {
                    "version": "$fritz2Version",
                    "kotlinVersion": "$kotlinVersion",
                    "kspVersion": "$kspVersion"
                }
            """.trimIndent()
        )
    }
}

apiValidation {
    ignoredProjects.addAll(
        listOf(
            "lenses-annotation-processor",
            "test-server",
            "headless-demo",
            "snippets",
            "examples",
            "gettingstarted",
            "nestedmodel",
            "performance",
            "remote",
            "masterdetail",
            "routing",
            "tictactoe",
            "todomvc",
            "validation",
            "webcomponent",
            "serialization"
        )
    )
}

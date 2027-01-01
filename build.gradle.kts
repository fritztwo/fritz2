import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsPlugin
import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsPlugin.Companion.kotlinNodeJsEnvSpec
import org.jetbrains.kotlin.gradle.targets.js.yarn.YarnPlugin
import org.jetbrains.kotlin.gradle.targets.js.yarn.YarnRootExtension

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

    // We use a fixed NodeJS LTS version, the same major version as in the GitHub workflows.
    // Have a look at https://nodejs.org/en/about/previous-releases for the available node
    // versions.
    // NodeJS v24 is supported until April 2028.
    plugins.withType<NodeJsPlugin> {
        kotlinNodeJsEnvSpec.apply {
            version = "24.24.0"
            download = true
        }
    }
}

// The Kotlin Gradle plugin generates `kotlin-js-store/yarn.lock` and pins some of the JS
// tooling (webpack, webpack-dev-server, karma, mocha) itself. These resolutions lift
// transitive dependencies of this tooling to versions without known vulnerabilities
// (GitHub Dependabot alerts), as long as the Kotlin version in use does not bring them.
// After changing them, regenerate the lock file: delete `kotlin-js-store/yarn.lock` and
// run `./gradlew kotlinUpgradeYarnLock`.
// Check each entry on every Kotlin upgrade and drop it once KGP brings a fixed version.
plugins.withType<YarnPlugin> {
    the<YarnRootExtension>().apply {
        // pinned by KGP
        resolution("webpack", "^5.104.1")
        resolution("webpack-dev-server", "^5.2.6")
        // mocha
        resolution("diff", "^8.0.3")
        resolution("serialize-javascript", "^7.0.5")
        // mocha and karma-webpack use the API of glob 9+ (`sync`, `hasMagic`) and the named
        // export of minimatch 9+. karma (Kotlin fork) and rimraf 3 still need glob 7 and
        // minimatch 3, so the resolutions are restricted to the packages below. glob 7 has no
        // fixed release for GHSA-c6wh-w8c3-cv3g; karma-webpack shares the `glob@^7.1.3` entry
        // with rimraf, which a nested resolution cannot split.
        resolution("**/mocha/glob", "^14.0.6")
        resolution("**/mocha/minimatch", "^11.0.8")
        resolution("**/karma-webpack/minimatch", "^11.0.8")
        // webpack-dev-server -> sockjs; uuid 11 is the last major with a CommonJS build
        resolution("uuid", "^11.1.1")
        resolution("websocket-driver", "^0.8.2")
    }
}

subprojects {
    group = "dev.fritz2"
    version = "1.1-SNAPSHOT"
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

    // Also guard the Kotlin/JS API (jsMain), not only the JVM/common part, against unintended breaking changes.
    @OptIn(kotlinx.validation.ExperimentalBCVApi::class)
    klib {
        enabled = true
    }
}

---
title: Getting Started
description: "How to get started with fritz2"
layout: layouts/docs.njk
permalink: /docs/start/
eleventyNavigation:
    key: start
    parent: documentation
    title: Getting Started
    order: 10
---
## Create a Project

To use fritz2, set up a Kotlin multiplatform project using one of these options:
* [Clone our template from GitHub](https://github.com/fritztwo/fritz2-template)
* If you want to use fritz2 together with [tailwindcss](https://tailwindcss.com/) for the styling, clone
  our [tailwind specific template](https://github.com/fritztwo/fritz2-tailwind-template) from GitHub instead.
* Check out the [examples](/examples) and see how to use the fritz2 features
* Have a look at the [official multiplatform documentation](https://kotlinlang.org/docs/multiplatform-get-started.html)
  and use the following `build.gradle.kts` file:

## Setup Gradle Build

```kotlin
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

plugins {
    kotlin("multiplatform") version "{{ fritz2.kotlinVersion }}"
    // KSP support needed for Lens generation
    id("com.google.devtools.ksp") version "{{ fritz2.kspVersion }}"
}

repositories {
    mavenCentral()
}

val fritz2Version = "{{ fritz2.version }}"

//group = "my.fritz2.app"
//version = "0.0.1-SNAPSHOT"

kotlin {
    jvm()
    js {
        browser()
    }.binaries.executable()

    sourceSets {
        commonMain {
            dependencies {
                implementation("dev.fritz2:core:$fritz2Version")
                // implementation("dev.fritz2:headless:$fritz2Version") // optional headless comp
            }
            kotlin.srcDir("build/generated/ksp/metadata/commonMain/kotlin")
        }
        jvmMain {
            dependencies {
            }
        }
        jsMain {
            dependencies {
            }
        }
    }
}

// KSP support for Lens generation
dependencies {
    kspCommonMainMetadata("dev.fritz2:lenses-annotation-processor:$fritz2Version")
}

// all compilations and KSP tasks need the generated lenses of `commonMain`
project.tasks.matching { it is KotlinCompilationTask<*> || it.name.startsWith("ksp") }.configureEach {
    if (name != "kspCommonMainKotlinMetadata") {
        dependsOn("kspCommonMainKotlinMetadata")
    }
}
```

### KSP incremental builds

:::info
As of now, there may be issues with generated lenses being deleted after the first build.  
This is due to an issue with KSP's incremental build feature not seeing any code on rebuild and thus deleting previously
generated lenses.

This can be mitigated by disabling KSP incremental builds in order to force lenses-generation on each build.  
__Warning__: There may be a negative impact on performance in larger projects.
:::

```properties
# gradle.properties
ksp.incremental=false
```

## Organize Your Code

When using the Kotlin Multiplatform project structure, we recommend organizing your code like this:

```txt
.
├── src
│   ├── commonMain
│   │   └── kotlin
│   │       └── <packages>
│   │           └── model.kt (common model for client (JS) and server (JVM))
│   └── jsMain
│       ├── kotlin
│       │   └── <packages>
│       │       └── app.kt  (contains main function)
│       └── resources
│           └── index.html  (starting point for your app)
├── build.gradle.kts  (dependencies and tasks)
└── settings.gradle.kts  (project name)
```

The `index.html` is just a normal web page. Be sure to include the resulting script-file from your KotlinJS-build.
You can mark an element of your choice with an id (or use the body by default) to later render your fritz2 tags to it:

```html
<!doctype html>
<html>
  <head>
    <meta charset="UTF-8">
    <meta content="width=device-width, initial-scale=1" name="viewport">
  </head>
  <body id="target">
    Loading...
    <script src="project-name.js"></script>
  </body>
</html>
```

`app.kt` is the starting point of your fritz2 app, so make sure it has a `main`-function.
Inside `main`, create some content by opening a
[render](https://www.fritz2.dev/api/core/dev.fritz2.core/render.html) context and
mounting it to the DOM of your `index.html`:

```kotlin
fun main() {
    render("#target") { // using id selector here, leave blank to use document.body by default
        h1 { +"My App" }
        div("some-fix-css-class") {
            p(id = "someId") {
                +"Hello World!"
            }
        }
    }
}
```
![running example in browser](/img/gettingstarted_inital.png)

Run the project by calling `./gradlew jsRun` in your project's main directory. Add `-t` to enable automatic
building and reloading in the browser after changing your code.

## Pre-Release Builds

If you want to use the latest fritz2 snapshot-builds before we release them, add the 
following lines to your `build.gradle.kts`:

```kotlin
repositories {
    mavenCentral()
    maven("https://central.sonatype.com/repository/maven-snapshots/") // new repository here
}

val fritz2Version = "1.0-SNAPSHOT" // set the newer snapshot version here
```

If you encounter any problems with these snapshot-versions, please
[open an issue](https://github.com/fritztwo/fritz2/issues/new/choose).
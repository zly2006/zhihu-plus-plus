plugins {
    kotlin("multiplatform")
    kotlin("plugin.compose")
    kotlin("plugin.serialization")
    id("org.jetbrains.compose")
}

compose.resources {
    packageOfResClass = "zhihu.shared.generated.resources"
    customDirectory(
        sourceSetName = "commonMain",
        directoryProvider = provider { layout.projectDirectory.dir("../../shared/src/commonMain/composeResources") },
    )
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    listOf(
        ohosArm64(),
        ohosX64(),
    ).forEach { ohosTarget ->
        ohosTarget.binaries.sharedLib {
            baseName = "kn"
            export("org.jetbrains.compose.export:export:1.12.0-0.1.0")
            linkerOpts("-lz")
        }
        ohosTarget.compilations.getByName("main").compileTaskProvider.configure {
            compilerOptions.freeCompilerArgs.add("-Xskip-prerelease-check")
        }
    }

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain {
            kotlin.srcDir("../../shared/src/commonMain/kotlin")
            kotlin.exclude("**/MyModalBottomSheet.kt")
            dependencies {
                api(project(":shared-local-db-ohos"))
                api(project(":deps:ksoup-bundle"))
                api(project(":deps:coil3"))
                api(project(":deps:material-icons"))
                api(project(":deps:material-kolor"))
                api(project(":deps:miuix"))
                api(project(":deps:aboutlibraries"))
                api(project(":deps:markdown-stack"))
                implementation("org.jetbrains.compose.runtime:runtime:1.12.0-0.1.0")
                implementation("org.jetbrains.compose.foundation:foundation:1.12.0-0.1.0")
                implementation("org.jetbrains.compose.material3:material3:1.12.0-0.1.0")
                implementation("org.jetbrains.compose.ui:ui:1.12.0-0.1.0")
                implementation("org.jetbrains.compose.ui:ui-backhandler:1.12.0-0.1.0")
                implementation("org.jetbrains.compose.components:components-resources:1.12.0-0.1.0")
                implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.11.0-0.1.0")
                implementation("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0-0.1.0")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0-0.1.0")
                implementation("org.jetbrains.kotlinx:atomicfu:0.33.0-0.1.0")
                implementation("io.ktor:ktor-client-core:3.5.1-0.1.0")
                implementation("io.ktor:ktor-client-content-negotiation:3.5.1-0.1.0")
                implementation("io.ktor:ktor-serialization-kotlinx-json:3.5.1-0.1.0")
                implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.8.0-0.1.0")
                implementation("org.jetbrains.kotlinx:kotlinx-io-core:0.9.1-0.1.0")
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0-0.1.0")
            }
        }
        nativeMain {
            kotlin.srcDir("../../shared/src/nativeMain/kotlin")
        }
        named("ohosMain") {
            dependencies {
                api("org.jetbrains.compose.export:export:1.12.0-0.1.0")
                implementation("io.ktor:ktor-client-cio:3.5.1-0.1.0")
            }
        }
    }
}

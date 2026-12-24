plugins {
    kotlin("multiplatform")
    kotlin("plugin.compose")
    id("org.jetbrains.compose")
}
apply(from = "../extract-sources.gradle.kts")
@Suppress("UNCHECKED_CAST")
val registerExtract = extra["registerExtractSourcesTask"] as (Project, List<String>, List<String>, List<String>, File?, String?) -> TaskProvider<Task>
val extractTask = registerExtract(
    project,
    listOf(
        "org.jetbrains.kotlinx:kotlinx-io-okio-macosarm64:0.9.0",
        "io.coil-kt.coil3:coil-core-macosarm64:3.5.0",
        "io.coil-kt.coil3:coil-macosarm64:3.5.0",
        "io.coil-kt.coil3:coil-compose-core-macosarm64:3.5.0",
        "io.coil-kt.coil3:coil-compose-macosarm64:3.5.0",
        "io.coil-kt.coil3:coil-network-core-macosarm64:3.5.0",
        "io.coil-kt.coil3:coil-network-ktor3-macosarm64:3.5.0",
    ),
    emptyList(),
    listOf("NSURLMapper.kt", "RealImageLoader.apple.kt"),
    null, null,
)
kotlin {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-Xexpect-actual-classes",
            "-opt-in=coil3.annotation.InternalCoilApi",
            "-opt-in=coil3.annotation.ExperimentalCoilApi",
        )
    }
    listOf(ohosArm64(), ohosX64()).forEach { t ->
        t.compilations.getByName("main").compileTaskProvider.configure {
            dependsOn(extractTask)
            compilerOptions.freeCompilerArgs.add("-Xskip-prerelease-check")
        }
    }
    applyDefaultHierarchyTemplate()
    sourceSets {
        commonMain {
            kotlin.srcDir(layout.buildDirectory.dir("extracted-sources/commonMain"))
            dependencies {
                api("com.squareup.okio:okio:3.17.0-0.1.0")
                api("org.jetbrains.kotlinx:kotlinx-io-core:0.9.1-0.1.0")
                api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0-0.1.0")
                api("org.jetbrains.kotlinx:atomicfu:0.33.0-0.1.0")
                api("io.ktor:ktor-client-core:3.5.1-0.1.0")
                api("org.jetbrains.compose.runtime:runtime:1.12.0-0.1.0")
                api("org.jetbrains.compose.foundation:foundation:1.12.0-0.1.0")
                api("org.jetbrains.compose.ui:ui:1.12.0-0.1.0")
            }
        }
        nativeMain { kotlin.srcDir(layout.buildDirectory.dir("extracted-sources/nativeMain")) }
        named("ohosMain") { kotlin.srcDir(layout.buildDirectory.dir("extracted-sources/ohosMain")) }
    }
}
tasks.matching { it.name.startsWith("compile") && it.name.contains("Kotlin") }.configureEach { dependsOn(extractTask) }

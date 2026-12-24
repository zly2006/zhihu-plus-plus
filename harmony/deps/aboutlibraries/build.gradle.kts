plugins {
    kotlin("multiplatform")
    kotlin("plugin.compose")
    kotlin("plugin.serialization")
    id("org.jetbrains.compose")
}
apply(from = "../extract-sources.gradle.kts")
@Suppress("UNCHECKED_CAST")
val registerExtract = extra["registerExtractSourcesTask"] as (Project, List<String>, List<String>, List<String>, File?, String?) -> TaskProvider<Task>
val extractTask = registerExtract(
    project,
    listOf(
        "com.github.skydoves:compose-stability-runtime-macosarm64:0.10.0",
        "com.mikepenz:aboutlibraries-core-macosarm64:15.0.0",
        "com.mikepenz:aboutlibraries-compose-core-macosarm64:15.0.0",
        "com.mikepenz:aboutlibraries-compose-m3-macosarm64:15.0.0",
    ),
    emptyList(), emptyList(), null, null,
)
kotlin {
    compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }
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
                implementation("org.jetbrains.compose.runtime:runtime:1.12.0-0.1.0")
                implementation("org.jetbrains.compose.foundation:foundation:1.12.0-0.1.0")
                implementation("org.jetbrains.compose.ui:ui:1.12.0-0.1.0")
                implementation("org.jetbrains.compose.material3:material3:1.12.0-0.1.0")
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0-0.1.0")
            }
        }
        nativeMain { kotlin.srcDir(layout.buildDirectory.dir("extracted-sources/nativeMain")) }
        named("ohosMain") { kotlin.srcDir(layout.buildDirectory.dir("extracted-sources/ohosMain")) }
    }
}
tasks.matching { it.name.startsWith("compile") && it.name.contains("Kotlin") }.configureEach { dependsOn(extractTask) }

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
        "top.yukonga.miuix.kmp:miuix-shader-macosarm64:0.9.4",
        "top.yukonga.miuix.kmp:miuix-core-macosarm64:0.9.4",
        "top.yukonga.miuix.kmp:miuix-squircle-macosarm64:0.9.4",
        "top.yukonga.miuix.kmp:miuix-blur-macosarm64:0.9.4",
        "top.yukonga.miuix.kmp:miuix-ui-macosarm64:0.9.4",
    ),
    emptyList(),
    listOf("Utils.macos.kt"),
    null, null,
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
                api(project(":deps:color-core"))
                implementation("org.jetbrains.compose.runtime:runtime:1.12.0-0.1.0")
                implementation("org.jetbrains.compose.foundation:foundation:1.12.0-0.1.0")
                implementation("org.jetbrains.compose.ui:ui:1.12.0-0.1.0")
                implementation("org.jetbrains.compose.material3:material3:1.12.0-0.1.0")
                implementation("org.jetbrains.compose.material3:material3-window-size-class:1.12.0-0.1.0")
                implementation("org.jetbrains.androidx.navigationevent:navigationevent-compose:1.12.0-0.1.0")
            }
        }
        nativeMain { kotlin.srcDir(layout.buildDirectory.dir("extracted-sources/nativeMain")) }
        named("ohosMain") { kotlin.srcDir(layout.buildDirectory.dir("extracted-sources/ohosMain")) }
    }
}
tasks.matching { it.name.startsWith("compile") && it.name.contains("Kotlin") }.configureEach { dependsOn(extractTask) }

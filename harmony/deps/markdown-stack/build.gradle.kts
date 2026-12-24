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
        "me.zly2006.markdown:codehighlight-parser-macosarm64:0.1.0-alpha.2",
        "me.zly2006.markdown:codehighlight-render-macosarm64:0.1.0-alpha.2",
        "me.zly2006.markdown:latex-base-macosarm64:0.1.0-alpha.2",
        "me.zly2006.markdown:latex-parser-macosarm64:0.1.0-alpha.2",
        "me.zly2006.markdown:latex-renderer-macosarm64:0.1.0-alpha.2",
        "me.zly2006.markdown:markdown-parser-macosarm64:0.1.0-alpha.2",
        "me.zly2006.markdown:markdown-runtime-macosarm64:0.1.0-alpha.2",
        "me.zly2006.markdown:markdown-renderer-macosarm64:0.1.0-alpha.2",
    ),
    emptyList(),
    listOf(
        "PlatformLocale.kt",
        "PersistentSelectionEngine.macos.kt",
        "MarkdownSelectionManager.native.kt",
    ),
    null, null,
)
kotlin {
    compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }
    listOf(ohosArm64(), ohosX64()).forEach { t ->
        val comp = t.compilations.getByName("main")
        comp.compileTaskProvider.configure {
            dependsOn(extractTask)
            compilerOptions.freeCompilerArgs.add("-Xskip-prerelease-check")
            compilerOptions.freeCompilerArgs.addAll(
                provider {
                    val friendKlibs = comp.compileDependencyFiles.files
                        .filter { it.name.contains("foundation") || it.name.contains("ui-") || it.name.contains("compose") }
                        .map { it.absolutePath }
                    if (friendKlibs.isNotEmpty()) listOf("-friend-modules", friendKlibs.joinToString(":")) else emptyList()
                },
            )
        }
    }
    applyDefaultHierarchyTemplate()
    sourceSets {
        commonMain {
            kotlin.srcDir(layout.buildDirectory.dir("extracted-sources/commonMain"))
            dependencies {
                api(project(":deps:coil3"))
                implementation("org.jetbrains.compose.runtime:runtime:1.12.0-0.1.0")
                implementation("org.jetbrains.compose.foundation:foundation:1.12.0-0.1.0")
                implementation("org.jetbrains.compose.ui:ui:1.12.0-0.1.0")
                implementation("org.jetbrains.compose.material3:material3:1.12.0-0.1.0")
                implementation("org.jetbrains.compose.components:components-resources:1.12.0-0.1.0")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0-0.1.0")
                implementation("io.ktor:ktor-client-cio:3.5.1-0.1.0")
            }
        }
        nativeMain { kotlin.srcDir(layout.buildDirectory.dir("extracted-sources/nativeMain")) }
        named("ohosMain") { kotlin.srcDir(layout.buildDirectory.dir("extracted-sources/ohosMain")) }
    }
}
tasks.matching { it.name.startsWith("compile") && it.name.contains("Kotlin") }.configureEach { dependsOn(extractTask) }

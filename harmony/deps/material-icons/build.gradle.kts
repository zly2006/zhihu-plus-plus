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
    emptyList(),
    listOf("org.jetbrains.compose.material:material-icons-core:1.7.3"),
    emptyList(),
    rootProject.file("../shared/src/commonMain"),
    "org.jetbrains.compose.material:material-icons-extended:1.7.3",
)
kotlin {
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
                implementation("org.jetbrains.compose.ui:ui:1.12.0-0.1.0")
            }
        }
    }
}
tasks.matching { it.name.startsWith("compile") && it.name.contains("Kotlin") }.configureEach { dependsOn(extractTask) }

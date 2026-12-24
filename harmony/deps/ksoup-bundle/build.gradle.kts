plugins { kotlin("multiplatform") }
apply(from = "../extract-sources.gradle.kts")
@Suppress("UNCHECKED_CAST")
val registerExtract = extra["registerExtractSourcesTask"] as (Project, List<String>, List<String>, List<String>, File?, String?) -> TaskProvider<Task>
val extractTask = registerExtract(
    project,
    listOf(
        "com.fleeksoft.io:io-core-macosarm64:0.0.8",
        "com.fleeksoft.charset:charset-macosarm64:0.0.8",
        "com.fleeksoft.ksoup:ksoup-macosarm64:0.2.6",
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
                implementation("org.jetbrains.kotlinx:atomicfu:0.33.0-0.1.0")
            }
        }
        nativeMain { kotlin.srcDir(layout.buildDirectory.dir("extracted-sources/nativeMain")) }
        named("ohosMain") { kotlin.srcDir(layout.buildDirectory.dir("extracted-sources/ohosMain")) }
    }
}
tasks.matching { it.name.startsWith("compile") && it.name.contains("Kotlin") }.configureEach { dependsOn(extractTask) }

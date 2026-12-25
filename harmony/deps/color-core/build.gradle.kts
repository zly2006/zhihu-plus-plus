plugins { kotlin("multiplatform") }
apply(from = "../extract-sources.gradle.kts")
@Suppress("UNCHECKED_CAST")
val registerExtract = extra["registerExtractSourcesTask"] as (Project, List<String>, List<String>, List<String>, File?, String?) -> TaskProvider<Task>
val extractTask = registerExtract(
    project,
    listOf(
        "com.github.ajalt.colormath:colormath-macosarm64:3.6.1",
        "com.materialkolor:material-color-utilities-macosarm64:5.0.1",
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
        commonMain { kotlin.srcDir(layout.buildDirectory.dir("extracted-sources/commonMain")) }
        named("ohosMain") { kotlin.srcDir(layout.buildDirectory.dir("extracted-sources/ohosMain")) }
    }
}
tasks.matching { it.name.startsWith("compile") && it.name.contains("Kotlin") }.configureEach { dependsOn(extractTask) }

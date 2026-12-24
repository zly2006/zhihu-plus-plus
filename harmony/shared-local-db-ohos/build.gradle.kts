plugins {
    kotlin("multiplatform")
    kotlin("plugin.serialization")
    id("com.google.devtools.ksp")
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    listOf(
        ohosArm64(),
        ohosX64(),
    ).forEach { target ->
        target.compilations.getByName("main").compileTaskProvider.configure {
            compilerOptions.freeCompilerArgs.add("-Xskip-prerelease-check")
        }
    }

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain {
            kotlin.srcDir("../../shared-local-db/src/commonMain/kotlin")
            dependencies {
                api("androidx.room3:room3-runtime:3.0.2-0.1.0")
                api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0-0.1.0")
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0-0.1.0")
            }
        }
        nativeMain {
            kotlin.srcDir("../../shared-local-db/src/nativeMain/kotlin")
            dependencies {
                implementation("androidx.sqlite:sqlite-bundled:2.7.0-0.1.0")
            }
        }
        named("ohosMain")
    }
}

dependencies {
    add("kspOhosArm64", "androidx.room3:room3-compiler:3.0.2")
    add("kspOhosX64", "androidx.room3:room3-compiler:3.0.2")
}

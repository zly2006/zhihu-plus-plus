/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

import buildlogic.configureAndroidVariant
import buildlogic.configureAppleTargets
import buildlogic.configureIosVariant
import buildlogic.zhihuIosVariant
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.targets.js.dsl.KotlinWasmJsTargetDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    id("zhihu.kmp-conventions")
    alias(libs.plugins.kotlin.plugin.compose)
    alias(libs.plugins.kotlin.plugin.serialization)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose)
    id("zhihu.formatting")
}

kotlin {
    android {
        namespace = "com.github.zly2006.zhihu.domain"
        minSdk = 27

        androidResources {
            enable = false
        }
    }
    jvm {
    }

    targets.named<KotlinWasmJsTargetDsl>("wasmJs") {
        binaries.executable()
        browser()
    }
    configureAppleTargets("SharedDomain")

    applyDefaultHierarchyTemplate()

    sourceSets {
        val nonAndroidMain = create("nonAndroidMain") { dependsOn(commonMain.get()) }
        val systemKeywordMain = create("systemKeywordMain") { dependsOn(commonMain.get()) }
        jvmMain { dependsOn(nonAndroidMain) }
        wasmJsMain {
            dependsOn(nonAndroidMain)
            dependsOn(systemKeywordMain)
        }
        findByName("nativeMain")?.dependsOn(nonAndroidMain)
        findByName("appleMain")?.let { appleMain ->
            val appleFullMain =
                create("appleFullMain") {
                    dependsOn(appleMain)
                    dependsOn(systemKeywordMain)
                }
            getByName("macosMain").dependsOn(appleFullMain)
            getByName("iosMain").configureIosVariant()
            if (project.zhihuIosVariant == "full") getByName("iosMain").dependsOn(appleFullMain)
        }
        val jvmAndAndroidMain = create("jvmAndAndroidMain") { dependsOn(commonMain.get()) }
        androidMain.get().dependsOn(jvmAndAndroidMain)
        jvmMain.get().dependsOn(jvmAndAndroidMain)
        commonMain.dependencies {
            api(project(":shared-storage-api"))
            api(project(":shared-core"))
            api(libs.jb.compose.runtime)
            api(libs.jetbrains.lifecycle.viewmodel.core)
            implementation(libs.jb.compose.foundation)
            implementation(libs.jb.compose.ui)
            implementation(libs.jb.compose.components.resources)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.ksoup)
            api(libs.markdown.parser)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.io.core)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
        androidMain {
            configureAndroidVariant()
            dependencies {
                implementation(libs.androidx.activity.compose)
                implementation(libs.androidx.core.ktx)
                implementation(libs.androidx.lifecycle.livedata.ktx)
                implementation(libs.jetbrains.lifecycle.common)
                implementation(libs.androidx.media)
                implementation(libs.androidx.webkit)
                implementation(libs.zxing.core)
                implementation(libs.ktor.client.android)
            }
        }
        jvmMain.dependencies {
            implementation(libs.onnxruntime.jvm)
            implementation(libs.hanlp)
            implementation(libs.zxing.core)
            implementation(libs.ktor.client.cio)
            implementation(libs.kotlinx.coroutines.swing)
        }
        findByName("appleMain")?.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        wasmJsMain.dependencies {
            npm("onnxruntime-web", libs.versions.onnxRuntimeWeb.get())
            npm("@noble/hashes", libs.versions.nobleHashes.get())
        }
    }
}

if (providers.systemProperty("os.name").get().startsWith("Mac", ignoreCase = true)) {
    val appleRuntime = layout.buildDirectory.dir("generated/onnxruntime-apple")
    val prepareAppleOnnxRuntime =
        tasks.register<Exec>("prepareAppleOnnxRuntime") {
            val script = layout.projectDirectory.file("tools/prepare_apple_onnxruntime.py")
            val lock = layout.projectDirectory.file("onnxruntime-apple.lock.json")
            val cache = layout.buildDirectory.dir("onnxruntime-apple-downloads")
            val python = providers.environmentVariable("ZHIHU_PYTHON").orElse("python3")
            inputs.files(script, lock)
            inputs.property("pythonCommand", python)
            outputs.dir(appleRuntime)
            localState.register(cache)
            commandLine(
                python.get(),
                "-I",
                script.asFile.absolutePath,
                "--lock",
                lock.asFile.absolutePath,
                "--cache",
                cache.get().asFile.absolutePath,
                "--output",
                appleRuntime.get().asFile.absolutePath,
            )
        }
    val iosFull = zhihuIosVariant == "full"
    kotlin.targets.withType<KotlinNativeTarget>().configureEach {
        val targetName = name
        if (targetName.startsWith("ios") && !iosFull) return@configureEach
        require(targetName in setOf("macosArm64", "iosArm64", "iosSimulatorArm64")) { "Unsupported Apple ONNX Runtime target: $targetName" }
        val interop =
            compilations.getByName("main").cinterops.create("onnxruntime") {
                definitionFile.set(layout.projectDirectory.file("src/nativeInterop/cinterop/onnxruntime.def"))
                includeDirs(layout.projectDirectory.dir("src/nativeInterop/cinterop"), appleRuntime.map { it.dir("include") })
                // cinterop 只绑定头文件；ORT 由最终 macOS binary 或 Xcode Full 宿主链接。
            }
        tasks.named(interop.interopProcessingTaskName) {
            dependsOn(prepareAppleOnnxRuntime)
            inputs.dir(appleRuntime)
        }
        if (targetName == "macosArm64") {
            val onnxRuntimeLibrary = appleRuntime.map { it.file("macosArm64/libonnxruntime.1.dylib") }
            binaries.all {
                // 内联参数值，避免 konanc 将独立的 @executable_path token 当作 argfile。
                freeCompilerArgs += listOf("-linker-option=-rpath", "-linker-option=@executable_path/../Frameworks")
                linkerOpts(
                    onnxRuntimeLibrary.get().asFile.absolutePath,
                    "-rpath",
                    appleRuntime
                        .get()
                        .dir("macosArm64")
                        .asFile.absolutePath,
                )
                linkTaskProvider.configure {
                    dependsOn(prepareAppleOnnxRuntime)
                    inputs.file(onnxRuntimeLibrary)
                }
            }
        }
    }
}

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

@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi::class, org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

import buildlogic.configureAndroidVariant
import buildlogic.configureAppleTargets
import groovy.json.JsonOutput
import org.gradle.language.jvm.tasks.ProcessResources
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    id("zhihu.kmp-conventions")
    alias(libs.plugins.kotlin.plugin.compose)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose)
    id("zhihu.formatting")
}

val miscResources = rootProject.layout.projectDirectory.dir("misc")
val prepareWasmEmojiDrawables =
    tasks.register<Sync>("prepareWasmEmojiDrawables") {
        from(miscResources.dir("emojis")) {
            include("*.png")
            into("drawable")
        }
        into(layout.buildDirectory.dir("generated/wasmEmojiResources"))
    }
val generateWasmUiMetadata =
    tasks.register<Sync>("generateWasmUiMetadata") {
        val mapping = providers.fileContents(miscResources.file("emoji_mapping.json")).asText
        inputs.property("emojiMapping", mapping)
        filteringCharset = "UTF-8"
        from(layout.projectDirectory.file("src/wasmJsMain/templates/WasmUiMetadata.kt.template")) {
            eachFile {
                name = name.removeSuffix(".template")
                expand("emojiMapping" to JsonOutput.toJson(mapping.get()).replace("$", "\\$"))
            }
        }
        into(layout.buildDirectory.dir("generated/wasmUiMetadata"))
    }

kotlin {
    android {
        namespace = "com.github.zly2006.zhihu.uibase"
        minSdk = 27

        androidResources {
            enable = false
        }
    }
    jvm {
    }

    configureAppleTargets("SharedUiBase")

    applyDefaultHierarchyTemplate()

    sourceSets {
        val nativeAndWebMain = create("nativeAndWebMain") { dependsOn(commonMain.get()) }
        val jvmAndAndroidMain = create("jvmAndAndroidMain") { dependsOn(commonMain.get()) }
        wasmJsMain {
            dependsOn(nativeAndWebMain)
            generatedKotlin.srcDir(generateWasmUiMetadata)
        }
        if (targets.withType<KotlinNativeTarget>().isNotEmpty()) {
            nativeMain { dependsOn(nativeAndWebMain) }
        }
        commonMain.dependencies {
            api(project(":shared-ui-components"))
            implementation(project(":shared-reading"))
            implementation(project(":shared-runtime"))
            implementation(libs.jb.compose.runtime)
            implementation(libs.jb.compose.foundation)
            implementation(libs.material3)
            implementation(libs.jb.material.icons.extended)
            implementation(libs.jb.compose.ui)
            implementation(libs.jb.compose.components.resources)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.core)
            implementation(libs.jetbrains.lifecycle.runtime.compose)
            implementation(libs.jetbrains.lifecycle.viewmodel.compose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.ktor.client.core)
            implementation(libs.ksoup)
            implementation(libs.markdown.renderer)
            implementation(libs.kotlinx.io.core)
            implementation(libs.kotlinx.serialization.json)
        }
        androidMain {
            dependsOn(jvmAndAndroidMain)
            configureAndroidVariant()
            dependencies {
                implementation(libs.androidx.core.ktx)
                implementation(libs.coil.gif)
                implementation(libs.coil.network.ktor3.android)
            }
        }
        jvmMain {
            dependsOn(jvmAndAndroidMain)
        }
        jvmMain.dependencies {
            implementation(libs.coil.network.ktor3)
        }
    }
}

compose.resources {
    customDirectory(kotlin.run { sourceSets.wasmJsMain.name }, prepareWasmEmojiDrawables.flatMap { it.destinationDirectory })
}

// 打包应用不依赖源码目录，表情资源必须进入类路径。
tasks.named<ProcessResources>("jvmProcessResources") {
    from(rootProject.file("misc")) {
        include("emoji_mapping.json", "emojis/*.png")
        into("misc")
    }
}

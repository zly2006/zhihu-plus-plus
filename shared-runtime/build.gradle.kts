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

@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi::class)

import buildlogic.configureAppleTargets
import groovy.json.JsonOutput
import org.gradle.language.jvm.tasks.ProcessResources

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    id("zhihu.kmp-conventions")
    alias(libs.plugins.kotlin.plugin.compose)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose)
    id("zhihu.formatting")
}

val generateWasmBuildInfo =
    tasks.register<Sync>("generateWasmBuildInfo") {
        val version = providers.gradleProperty("app.versionName")
        inputs.property("appVersion", version)
        filteringCharset = "UTF-8"
        from(layout.projectDirectory.file("src/wasmJsMain/templates/WasmBuildInfo.kt.template")) {
            eachFile {
                name = name.removeSuffix(".template")
                expand("appVersion" to JsonOutput.toJson(version.get()).replace("$", "\\$"))
            }
        }
        into(layout.buildDirectory.dir("generated/wasmBuildInfo"))
    }

kotlin {
    android { namespace = "com.github.zly2006.zhihu.runtime" }
    jvm()
    configureAppleTargets()
    applyDefaultHierarchyTemplate()
    sourceSets {
        val nonAndroidMain = create("nonAndroidMain") { dependsOn(commonMain.get()) }
        jvmMain.get().dependsOn(nonAndroidMain)
        wasmJsMain {
            dependsOn(nonAndroidMain)
            generatedKotlin.srcDir(generateWasmBuildInfo)
        }
        findByName("nativeMain")?.dependsOn(nonAndroidMain)
        commonMain.dependencies {
            api(project(":shared-domain"))
            implementation(project(":shared-local-db"))
            api(libs.jb.compose.runtime)
            implementation(libs.atomicfu)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.io.core)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
        }
        androidMain.dependencies {
            implementation(libs.jb.compose.ui)
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
        }
        findByName("iosMain")?.dependencies {
            implementation(libs.jb.compose.ui)
        }
        wasmJsMain.dependencies {
            implementation(libs.kotlinx.browser)
        }
    }
}

// 打包应用不依赖源码目录，版本信息必须随运行时模块进入类路径。
tasks.named<ProcessResources>("jvmProcessResources") {
    val appVersionName = providers.gradleProperty("app.versionName")
    inputs.property("appVersionName", appVersionName)
    filesMatching("zhihu-version.txt") {
        expand("appVersionName" to appVersionName.get())
    }
}

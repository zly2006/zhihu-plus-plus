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

import buildlogic.configureAppleTargets
import org.gradle.api.tasks.testing.Test

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    id("zhihu.kmp-conventions")
    id("zhihu.javafx")
    alias(libs.plugins.kotlin.plugin.compose)
    alias(libs.plugins.kotlin.plugin.serialization)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose)
    id("zhihu.formatting")
}

kotlin {
    android {
        namespace = "com.github.zly2006.zhihu.feature.settings"
        androidResources { enable = true }
    }
    jvm()
    configureAppleTargets()
    applyDefaultHierarchyTemplate()
    sourceSets {
        val nonAndroidMain = create("nonAndroidMain") { dependsOn(commonMain.get()) }
        jvmMain { dependsOn(nonAndroidMain) }
        wasmJsMain { dependsOn(nonAndroidMain) }
        findByName("nativeMain")?.dependsOn(nonAndroidMain)
        commonMain.dependencies {
            implementation(project(":shared-ui-base"))
            implementation(project(":shared-ui-components"))
            implementation(project(":shared-domain"))
            implementation(project(":shared-editor"))
            implementation(project(":shared-reading"))
            implementation(project(":shared-runtime"))
            implementation(project(":shared-updater"))
            implementation(libs.jb.compose.runtime)
            implementation(libs.jb.compose.foundation)
            implementation(libs.material3)
            implementation(libs.jb.material.icons.extended)
            implementation(libs.jb.compose.ui)
            implementation(libs.jb.compose.components.resources)
            implementation(libs.coil.compose)
            implementation(libs.jetbrains.lifecycle.runtime.compose)
            implementation(libs.jetbrains.lifecycle.viewmodel.compose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.io.core)
            implementation(libs.ktor.client.core)
            implementation(libs.ksoup)
            implementation(libs.markdown.parser)
            implementation(libs.markdown.renderer)
            implementation(libs.aboutlibraries.compose.m3)
        }
        wasmJsMain.dependencies {
            npm("qrcode-generator", libs.versions.qrcodeGenerator.get())
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
            implementation(libs.androidx.webkit)
            implementation(libs.androidx.work.runtime)
            implementation(libs.zxing.core)
        }
        jvmMain.dependencies {
            implementation(libs.dbus.java.core)
            implementation(libs.zxing.core)
        }
        findByName("nativeMain")?.dependencies {
            implementation(libs.atomicfu)
        }
        jvmTest.dependencies {
            implementation(project(":shared-local-db"))
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
    }
}

// JVM 回归使用 Room 的捆绑 SQLite 驱动，与桌面运行时一样显式放行本地库加载。
tasks.withType<Test>().configureEach { jvmArgs("--enable-native-access=ALL-UNNAMED") }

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

@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

import buildlogic.configureAndroidVariant
import buildlogic.configureAppleTargets
import buildlogic.configureIosVariant

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    id("zhihu.kmp-conventions")
    alias(libs.plugins.kotlin.plugin.compose)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose)
    id("zhihu.formatting")
}

kotlin {
    android { namespace = "com.github.zly2006.zhihu.designsystem" }
    jvm()
    configureAppleTargets()
    applyDefaultHierarchyTemplate()
    sourceSets {
        val miuixThemeMain =
            create("miuixThemeMain") {
                dependsOn(commonMain.get())
                dependencies {
                    implementation(libs.miuix.core)
                    implementation(libs.miuix.ui)
                    implementation(libs.miuix.preference)
                    implementation(libs.miuix.icons.symbol)
                    implementation(libs.miuix.glass)
                    implementation(libs.androidx.navigationevent.compose)
                }
            }
        androidMain { configureAndroidVariant(miuixThemeMain) }
        wasmJsMain { dependsOn(miuixThemeMain) }
        jvmMain.get().dependsOn(miuixThemeMain)
        findByName("macosMain")?.dependsOn(miuixThemeMain)
        findByName("iosMain")?.configureIosVariant(miuixThemeMain)
        commonMain.dependencies {
            implementation(project(":shared-core"))
            implementation(libs.jb.compose.runtime)
            implementation(libs.jb.compose.foundation)
            implementation(libs.material3)
            implementation(libs.jb.material.icons.extended)
            implementation(libs.jb.compose.ui)
            implementation(libs.materialkolor.material3)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.miuix.blur)
            implementation(libs.miuix.material)
            api(libs.miuix.nav)
        }
    }
}

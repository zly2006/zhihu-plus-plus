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
    id("zhihu.javafx")
    alias(libs.plugins.kotlin.plugin.compose)
    alias(libs.plugins.kotlin.plugin.serialization)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose)
    id("zhihu.formatting")
}

kotlin {
    android {
        namespace = "com.github.zly2006.zhihu.uicomponents"
        androidResources { enable = true }
    }
    jvm()
    configureAppleTargets()
    applyDefaultHierarchyTemplate()
    sourceSets {
        val miuixThemeMain =
            create("miuixThemeMain") {
                dependsOn(commonMain.get())
                kotlin.srcDir("src/miuixThemeMain/kotlin")
                dependencies {
                    implementation(libs.miuix.core)
                    implementation(libs.miuix.ui)
                }
            }
        val nonAndroidMain = create("nonAndroidMain") { dependsOn(commonMain.get()) }
        androidMain { configureAndroidVariant(miuixThemeMain) }
        wasmJsMain {
            dependsOn(miuixThemeMain)
            dependsOn(nonAndroidMain)
        }
        jvmMain {
            dependsOn(miuixThemeMain)
            dependsOn(nonAndroidMain)
        }
        findByName("nativeMain")?.dependsOn(nonAndroidMain)
        findByName("macosMain")?.dependsOn(miuixThemeMain)
        findByName("iosMain")?.configureIosVariant(miuixThemeMain)
        commonMain.dependencies {
            api(project(":shared-design-system"))
            api(project(":shared-domain"))
            implementation(project(":shared-runtime"))
            api(libs.jb.compose.runtime)
            api(libs.jetbrains.lifecycle.common)
            api(libs.jetbrains.lifecycle.viewmodel.core)
            implementation(libs.jb.compose.foundation)
            implementation(libs.material3)
            implementation(libs.jb.material.icons.extended)
            api(libs.jb.compose.ui)
            implementation(libs.jb.compose.components.resources)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.core)
            implementation(libs.jetbrains.lifecycle.runtime.compose)
            implementation(libs.jetbrains.lifecycle.viewmodel.compose)
            implementation(libs.androidx.navigationevent.compose)
            api(libs.miuix.nav)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.ksoup)
            implementation(libs.markdown.renderer)
            implementation(libs.miuix.blur)
            implementation(libs.miuix.material)
        }
        jvmMain.dependencies { implementation(libs.dbus.java.core) }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
            implementation(libs.androidx.webkit)
            implementation(libs.telephoto.zoomable.image.coil3)
            implementation(libs.ksoup)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "zhihu.uicomponents.generated.resources"
}

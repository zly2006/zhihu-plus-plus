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

import buildlogic.GenerateAppStrings
import buildlogic.configureAppleTargets

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    id("zhihu.kmp-conventions")
    alias(libs.plugins.kotlin.plugin.serialization)
    alias(libs.plugins.android.kmp.library)
    id("zhihu.formatting")
}

val generateAppStrings =
    tasks.register<GenerateAppStrings>("generateAppStrings") {
        catalogs = layout.projectDirectory.dir("src/commonMain/localization")
        outputDirectory = layout.buildDirectory.dir("generated/appStrings")
    }

kotlin {
    android {
        namespace = "com.github.zly2006.zhihu.core"
        androidResources {
            enable = false
        }
    }
    jvm {
    }

    configureAppleTargets("SharedCore")

    applyDefaultHierarchyTemplate()

    sourceSets {
        val nonAndroidMain = create("nonAndroidMain") { dependsOn(commonMain.get()) }
        jvmMain.get().dependsOn(nonAndroidMain)
        wasmJsMain.get().dependsOn(nonAndroidMain)
        findByName("nativeMain")?.dependsOn(nonAndroidMain)
        commonMain { kotlin.srcDir(generateAppStrings.flatMap { it.outputDirectory }) }
        commonMain.dependencies {
            implementation(libs.jb.compose.runtime)
            api(libs.ktor.client.core)
            implementation(libs.atomicfu)
            api(libs.kotlinx.serialization.json)
            api(libs.kotlinx.datetime)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.ksoup)
            implementation(libs.kotlinx.io.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

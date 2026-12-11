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
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.targets.js.dsl.KotlinWasmJsTargetDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    id("zhihu.kmp-conventions")
    alias(libs.plugins.kotlin.plugin.serialization)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
    id("zhihu.formatting")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

kotlin {
    android {
        namespace = "com.github.zly2006.zhihu.shared.localdb"
        minSdk = 27
    }
    jvm {
    }

    targets.named<KotlinWasmJsTargetDsl>("wasmJs") {
        browser()
    }
    configureAppleTargets("SharedLocalDb")
    applyDefaultHierarchyTemplate()

    sourceSets {
        val nonWebMain =
            create("nonWebMain") {
                dependsOn(commonMain.get())
                dependencies {
                    implementation(libs.room.runtime)
                    implementation(libs.sqlite.async)
                }
            }
        androidMain.get().dependsOn(nonWebMain)
        jvmMain.get().dependsOn(nonWebMain)
        findByName("nativeMain")?.dependsOn(nonWebMain)
        commonMain.dependencies {
            api(project(":shared-storage-api"))
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        androidMain.dependencies {
            implementation(libs.sqlite.framework)
        }
        jvmMain.dependencies {
            implementation(libs.sqlite.bundled)
        }
        findByName("nativeMain")?.dependencies {
            implementation(libs.sqlite.bundled)
        }
    }
}

dependencies {
    add("kspAndroid", libs.room.compiler)
    add("kspJvm", libs.room.compiler)
    kotlin.targets.withType<KotlinNativeTarget>().forEach { target ->
        add("ksp${target.name.replaceFirstChar(Char::uppercaseChar)}", libs.room.compiler)
    }
}

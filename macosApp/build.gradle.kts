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

import buildlogic.ValidateAndSignMacosApp
import buildlogic.macosLicenseBundleFiles
import buildlogic.registerMacosLicenseManifest
import com.mikepenz.aboutlibraries.plugin.AboutLibrariesTask
import org.apache.tools.ant.filters.ReplaceTokens
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.Sync
import org.jetbrains.kotlin.gradle.plugin.mpp.TestExecutable

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.plugin.compose)
    alias(libs.plugins.compose)
    id("com.mikepenz.aboutlibraries.plugin")
    id("zhihu.formatting")
}

kotlin {
    macosArm64 {
        val onnxRuntimeLibrary =
            project(
                ":shared-domain",
            ).layout.buildDirectory.file("generated/onnxruntime-apple/macosArm64/libonnxruntime.1.dylib")
        binaries {
            all {
                linkerOpts(onnxRuntimeLibrary.get().asFile.absolutePath)
                linkTaskProvider.configure {
                    dependsOn(":shared-domain:prepareAppleOnnxRuntime")
                    inputs.file(onnxRuntimeLibrary)
                }
            }
            withType<TestExecutable>().configureEach {
                // test.kexe 不在应用包中，直接使用已校验的构建私有 ORT，不修改原库及签名。
                linkerOpts(
                    "-rpath",
                    onnxRuntimeLibrary
                        .get()
                        .asFile.parentFile.absolutePath,
                )
            }
            executable {
                // 内联参数值，避免 konanc 将独立的 @executable_path token 当作 argfile。
                freeCompilerArgs += listOf("-linker-option=-rpath", "-linker-option=@executable_path/../Frameworks")
                baseName = "ZhihuPlusPlus"
                entryPoint = "com.github.zly2006.zhihu.macos.main"
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":shared"))
            implementation(project(":shared-domain"))
            implementation(project(":shared-runtime"))
            implementation(project(":shared-design-system"))
            implementation(project(":shared-ui-components"))
            implementation(project(":shared-feature-settings"))
            implementation(libs.jb.compose.runtime)
            implementation(libs.material3)
            implementation(libs.jb.compose.ui)
        }
        commonTest.dependencies {
            implementation(project(":shared-core"))
            implementation(kotlin("test"))
        }
    }
}

val appVersionName = providers.gradleProperty("app.versionName").get()
val appVersionCode = providers.gradleProperty("app.versionCode").get()
val sharedMacosResources =
    project(":shared").layout.buildDirectory.dir("kotlin-multiplatform-resources/aggregated-resources/macosArm64")
val appleOnnxRuntime = project(":shared-domain").layout.buildDirectory.dir("generated/onnxruntime-apple")
aboutLibraries { collect { all.set(true) } }
val rawMacosLicenses = layout.buildDirectory.file("generated/aboutLibraries/dependencies.json")
val exportMacosLicenses =
    tasks.register<AboutLibrariesTask>("exportMacosLicenses") {
        variant.set(
            kotlin.targets
                .getByName("macosArm64")
                .compilations
                .getByName("main")
                .compileDependencyConfigurationName,
        )
        configureOutputFile(rawMacosLicenses)
        configure()
    }
val macosLicenses = registerMacosLicenseManifest(rawMacosLicenses, exportMacosLicenses, appleOnnxRuntime)

listOf("Debug", "Release").forEach { buildType ->
    val buildTypeDirectory = buildType.lowercase()
    val appDirectory = layout.buildDirectory.dir("bin/macosArm64/${buildTypeDirectory}App/Zhihu++.app")

    val syncApp =
        tasks.register<Sync>("sync${buildType}MacosApp") {
            dependsOn(
                "link${buildType}ExecutableMacosArm64",
                ":shared:macosArm64AggregateResources",
                ":shared-domain:prepareAppleOnnxRuntime",
            )
            into(appDirectory)
            from("src/macosMain/resources/Info.plist") {
                into("Contents")
                filter(
                    ReplaceTokens::class,
                    "tokens" to
                        mapOf(
                            "APP_VERSION_NAME" to appVersionName,
                            "APP_VERSION_CODE" to appVersionCode,
                        ),
                )
            }
            from(layout.buildDirectory.file("bin/macosArm64/${buildTypeDirectory}Executable/ZhihuPlusPlus.kexe")) {
                into("Contents/MacOS")
                rename("ZhihuPlusPlus\\.kexe", "ZhihuPlusPlus")
            }
            from(rootProject.file("misc/emoji_mapping.json")) {
                into("Contents/Resources/misc")
            }
            from(rootProject.file("misc/emojis")) {
                into("Contents/Resources/misc/emojis")
            }
            from(rootProject.file("iosApp")) {
                include("*.lproj/InfoPlist.strings")
                into("Contents/Resources")
            }
            from(rootProject.file("desktopApp/src/main/composeResources/drawable/desktop_icon.png")) {
                into("Contents/Resources")
                rename { "desktop-icon.png" }
            }
            from(macosLicenses) {
                into("Contents/Resources")
            }
            from(rootProject.file("shared-export/src/commonMain/resources")) {
                include("article_export_template.html", "footnotes.js")
                into("Contents/Resources/export")
            }
            from(sharedMacosResources) {
                into("Contents/Resources/compose-resources")
            }
            from(appleOnnxRuntime.map { it.file("macosArm64/libonnxruntime.1.dylib") }) {
                into("Contents/Frameworks")
                filePermissions { unix("rwxr-xr-x") }
            }
        }
    val validateAndSignApp =
        tasks.register<ValidateAndSignMacosApp>("validateAndSign${buildType}MacosApp") {
            dependsOn(syncApp)
            appBundle.set(appDirectory)
            composeResources.set(sharedMacosResources)
            requiredBundleFiles.set(
                macosLicenseBundleFiles +
                    listOf(
                        "Contents/Info.plist",
                        "Contents/MacOS/ZhihuPlusPlus",
                        "Contents/Resources/en.lproj/InfoPlist.strings",
                        "Contents/Resources/zh-Hans.lproj/InfoPlist.strings",
                        "Contents/Resources/misc/emoji_mapping.json",
                        "Contents/Resources/export/article_export_template.html",
                        "Contents/Resources/export/footnotes.js",
                        "Contents/Frameworks/libonnxruntime.1.dylib",
                    ),
            )
        }

    if (buildType == "Debug") {
        tasks.named<Exec>("runDebugExecutableMacosArm64") {
            dependsOn(validateAndSignApp)
            executable =
                appDirectory
                    .get()
                    .file("Contents/MacOS/ZhihuPlusPlus")
                    .asFile
                    .absolutePath
        }
    }

    tasks.register("package${buildType}MacosApp") {
        dependsOn(validateAndSignApp)
    }
}

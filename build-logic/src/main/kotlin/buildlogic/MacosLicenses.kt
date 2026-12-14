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

package buildlogic

import org.gradle.api.Project
import org.gradle.api.file.Directory
import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.TaskProvider

/** 原生运行库和移植源码的原许可必须与依赖清单一起分发。 */
val macosLicenseBundleFiles: List<String> = listOf(
    "Contents/Resources/aboutlibraries.json",
    "Contents/Resources/licenses/onnxruntime/LICENSE",
    "Contents/Resources/licenses/onnxruntime/ThirdPartyNotices.txt",
    "Contents/Resources/licenses/onnxruntime/sources.json",
    "Contents/Resources/licenses/hanlp-textrank/LICENSE",
    "Contents/Resources/licenses/hanlp-textrank/NOTICE",
    "Contents/Resources/licenses/hanlp-textrank/sources.json",
)

/** 各宿主保留自己的依赖清单；返回携带合并任务依赖的完整许可目录。 */
fun Project.registerMacosLicenseManifest(
    rawManifest: Provider<RegularFile>,
    exportDependencies: TaskProvider<*>,
    appleOnnxRuntime: Provider<Directory>,
): Provider<Directory> {
    // 原始清单是输入，不能放进合并任务拥有的输出目录。
    val outputDirectory = layout.buildDirectory.dir("generated/macos-licenses")
    val script = rootProject.layout.projectDirectory.file("shared/tools/merge_apple_licenses.py")
    val ortNotices = appleOnnxRuntime.map { it.dir("licenses") }
    val textRankNotices = rootProject.layout.projectDirectory.dir("shared-domain/src/systemKeywordMain/resources/licenses/hanlp-textrank")
    val python = providers.environmentVariable("ZHIHU_PYTHON").orElse("python3")
    val mergeLicenses = tasks.register("prepareMacosLicenseManifest", Exec::class.java) { task ->
        task.dependsOn(exportDependencies, ":shared-domain:prepareAppleOnnxRuntime")
        task.inputs.files(script, rawManifest)
        task.inputs.property("pythonCommand", python)
        task.inputs.dir(ortNotices)
        task.inputs.dir(textRankNotices)
        task.outputs.dir(outputDirectory)
        task.commandLine(
            python.get(),
            "-I",
            script.asFile.absolutePath,
            "--input",
            rawManifest.get().asFile.absolutePath,
            "--output",
            outputDirectory
                .get()
                .file("aboutlibraries.json")
                .asFile.absolutePath,
            "--ort-licenses",
            ortNotices.get().asFile.absolutePath,
            "--source-licenses",
            textRankNotices.asFile.absolutePath,
        )
    }
    return mergeLicenses.map { outputDirectory.get() }
}

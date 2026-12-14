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

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.file.ConfigurableFileTree
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension
import org.jlleitschuh.gradle.ktlint.KtlintExtension
import org.jlleitschuh.gradle.ktlint.tasks.BaseKtLintCheckTask

/** 格式任务只读取手写文件，不继承编译源目录的生成任务依赖。 */
class ZhihuFormattingConventionPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.pluginManager.apply("org.jlleitschuh.gradle.ktlint")
        val versions = project.extensions.getByType(VersionCatalogsExtension::class.java).named("libs")
        val ktlint = project.extensions.getByType(KtlintExtension::class.java)
        ktlint.version.set(versions.findVersion("ktlintCli").get().requiredVersion)
        ktlint.outputToConsole.set(true)
        // Web 沿用原先的默认规则；其余模块保留已有的 experimental 设置。
        ktlint.enableExperimentalRules.set(project.name != "webApp")
        ktlint.filter {
            it.exclude("**/generated/**", "**/build/**")
            it.exclude { element -> element.file.invariantSeparatorsPath.contains("/build/generated/") }
        }

        val remainingSources = project.fileTree("src")
        project.plugins.withId("org.jetbrains.kotlin.multiplatform") {
            project.extensions.getByType(KotlinMultiplatformExtension::class.java).sourceSets.all { sourceSet ->
                project.configureHandwrittenSourceSet(sourceSet.name, "commonMain", remainingSources)
            }
        }
        project.plugins.withId("org.jetbrains.kotlin.jvm") {
            project.extensions.getByType(KotlinProjectExtension::class.java).sourceSets.all { sourceSet ->
                project.configureHandwrittenSourceSet(sourceSet.name, "main", remainingSources)
            }
        }
        for (pluginId in listOf("com.android.application", "com.android.library")) {
            project.plugins.withId(pluginId) {
                ktlint.android.set(true)
                project.extensions.getByType(CommonExtension::class.java).sourceSets.all { sourceSet ->
                    project.configureHandwrittenSourceSet(sourceSet.name, "main", remainingSources)
                }
            }
        }
        project.plugins.withId("com.android.kotlin.multiplatform.library") {
            ktlint.android.set(true)
        }

        if (project == project.rootProject) {
            configureRootSources(project)
            for (taskName in listOf("ktlintCheck", "ktlintFormat")) {
                val moduleTasks = project.subprojects.map { "${it.path}:$taskName" }
                project.tasks.named(taskName).configure { it.dependsOn(moduleTasks) }
            }
        }
    }

    private fun Project.configureHandwrittenSourceSet(
        sourceSetName: String,
        fallbackSourceSet: String,
        remainingSources: ConfigurableFileTree,
    ) {
        val sources =
            if (sourceSetName == fallbackSourceSet) {
                // 未注册的 Apple、Full/Lite 等目录仍归主源集检查，已注册目录各检查一次。
                remainingSources
            } else {
                remainingSources.exclude("$sourceSetName/**")
                fileTree("src/$sourceSetName")
            }
        val taskSuffix = sourceSetName.replaceFirstChar(Char::uppercaseChar)
        for (operation in listOf("Check", "Format")) {
            tasks.named("runKtlint${operation}Over${taskSuffix}SourceSet", BaseKtLintCheckTask::class.java).configure {
                it.setSource(sources)
            }
        }
    }

    private fun configureRootSources(project: Project) {
        val sources = project.fileTree(project.projectDir)
        sources.include("*.kts", "src/**/*.kt", "src/**/*.kts", "gradle/**/*.kts")
        sources.include("build-logic/*.kts", "build-logic/src/**/*.kt", "build-logic/src/**/*.kts")
        // 非 Mac 不注册原生宿主项目，但手写源码和构建脚本仍必须检查。
        for (host in listOf("macosApp", "macosUiDebug")) {
            if (project.findProject(":$host") == null) {
                sources.include("$host/*.kts", "$host/src/**/*.kt", "$host/src/**/*.kts")
            }
        }
        project.tasks.withType(BaseKtLintCheckTask::class.java).configureEach {
            it.setSource(sources)
            it.description = "Checks or formats handwritten root/build-logic sources, scripts and unregistered native hosts."
        }
    }
}

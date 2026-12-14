/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, version 3 only.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package buildlogic

import org.gradle.api.file.CopySpec
import org.gradle.api.file.Directory
import org.gradle.api.provider.Provider

private const val RESOURCES = "Contents/Resources"
private const val FRAMEWORKS = "Contents/Frameworks"
private const val EMOJI_MAPPING = "emoji_mapping.json"
private const val ONNX_RUNTIME = "libonnxruntime.1.dylib"
private val exportResources = listOf("article_export_template.html", "footnotes.js")

val macosRuntimeBundleFiles: List<String> = macosLicenseBundleFiles +
    exportResources.map { "$RESOURCES/export/$it" } +
    listOf("$RESOURCES/misc/$EMOJI_MAPPING", "$FRAMEWORKS/$ONNX_RUNTIME")

/** 两个宿主使用同一运行时资源布局，各自传入本次构建的依赖清单。 */
fun CopySpec.includeMacosRuntimeResources(
    repository: Directory,
    composeResources: Provider<Directory>,
    licenses: Provider<Directory>,
    appleOnnxRuntime: Provider<Directory>,
) {
    from(repository.file("misc/$EMOJI_MAPPING")) { it.into("$RESOURCES/misc") }
    from(repository.dir("misc/emojis")) { it.into("$RESOURCES/misc/emojis") }
    from(repository.file("desktopApp/src/main/composeResources/drawable/desktop_icon.png")) { spec ->
        spec.into(RESOURCES)
        spec.rename { "desktop-icon.png" }
    }
    from(licenses) { it.into(RESOURCES) }
    from(repository.dir("shared-export/src/commonMain/resources")) { spec ->
        spec.include(exportResources)
        spec.into("$RESOURCES/export")
    }
    from(composeResources) { it.into("$RESOURCES/compose-resources") }
    from(appleOnnxRuntime.map { it.file("macosArm64/$ONNX_RUNTIME") }) { spec ->
        spec.into(FRAMEWORKS)
        spec.filePermissions { it.unix("rwxr-xr-x") }
    }
}

import java.util.zip.ZipFile
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.DocsType

fun registerExtractSourcesTask(
    project: Project,
    kmpCoords: List<String> = emptyList(),
    plainCoords: List<String> = emptyList(),
    excludePatterns: List<String> = emptyList(),
    iconScanDir: File? = null,
    iconExtendedCoord: String? = null,
): TaskProvider<Task> {
    val kmpCfg = project.configurations.create("upstreamKmpSources") {
        isTransitive = false
        isCanBeConsumed = false
        isCanBeResolved = true
        attributes {
            attribute(Category.CATEGORY_ATTRIBUTE, project.objects.named(Category.DOCUMENTATION))
            attribute(DocsType.DOCS_TYPE_ATTRIBUTE, project.objects.named(DocsType.SOURCES))
        }
    }
    kmpCoords.forEach { coord ->
        project.dependencies.add(kmpCfg.name, coord)
    }

    val plainCfg = project.configurations.create("upstreamPlainSources") {
        isTransitive = false
        isCanBeConsumed = false
        isCanBeResolved = true
    }
    plainCoords.forEach { coord ->
        project.dependencies.add(plainCfg.name, "$coord:sources@jar")
    }

    val extCfg = if (iconExtendedCoord != null) {
        project.configurations.create("upstreamExtendedIconSources") {
            isTransitive = false
            isCanBeConsumed = false
            isCanBeResolved = true
        }.also { c ->
            project.dependencies.add(c.name, "$iconExtendedCoord:sources@jar")
        }
    } else null

    val outDir = project.layout.buildDirectory.dir("extracted-sources")
    val commonOut = outDir.map { it.dir("commonMain") }
    val nativeOut = outDir.map { it.dir("nativeMain") }
    val ohosOut = outDir.map { it.dir("ohosMain") }

    return project.tasks.register("extractUpstreamSources") {
        inputs.files(kmpCfg, plainCfg)
        inputs.property("excludePatterns", excludePatterns)
        if (extCfg != null) inputs.files(extCfg)
        if (iconScanDir != null) inputs.dir(iconScanDir)
        outputs.dir(outDir)
        doLast {
            val cRoot = commonOut.get().asFile
            val nRoot = nativeOut.get().asFile
            val oRoot = ohosOut.get().asFile
            cRoot.deleteRecursively()
            nRoot.deleteRecursively()
            oRoot.deleteRecursively()
            cRoot.mkdirs()
            nRoot.mkdirs()
            oRoot.mkdirs()

            val intermediateRoots = setOf(
                "nonAndroidMain", "nonJvmMain", "nonJsCommonMain", "nonJvmCommonMain",
                "skikoMain", "skiaMain", "multiplatformMain", "persistentSelectionMain",
            )
            val leafRoots = setOf(
                "nativeMain", "appleMain", "macosMain", "macosArm64Main",
            )

            fun writeEntry(zip: ZipFile, entryName: String, destRoot: File, relPath: String) {
                if (excludePatterns.any { entryName.contains(it) }) return
                val target = File(destRoot, relPath)
                target.parentFile.mkdirs()
                zip.getInputStream(zip.getEntry(entryName)).use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            }

            (kmpCfg.files + plainCfg.files).forEach { jarFile ->
                ZipFile(jarFile).use { zip ->
                    zip.entries().asSequence().forEach { entry ->
                        if (entry.isDirectory || !entry.name.endsWith(".kt")) return@forEach
                        val slash = entry.name.indexOf('/')
                        if (slash <= 0) return@forEach
                        val top = entry.name.substring(0, slash)
                        val rel = entry.name.substring(slash + 1)
                        when {
                            top == "commonMain" -> writeEntry(zip, entry.name, cRoot, rel)
                            top in intermediateRoots -> writeEntry(zip, entry.name, nRoot, rel)
                            top in leafRoots -> writeEntry(zip, entry.name, oRoot, rel)
                        }
                    }
                }
            }

            if (extCfg != null && iconScanDir != null) {
                val iconImportRegex = Regex("""androidx\.compose\.material\.icons\.(?:automirrored\.)?([a-z]+)\.([A-Za-z0-9_]+)""")
                val iconCallRegex = Regex("""Icons\.(?:AutoMirrored\.)?(?:Filled|Outlined|Rounded|Sharp|TwoTone|Default)\.([A-Za-z0-9_]+)""")
                val neededNames = mutableSetOf<String>()
                iconScanDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
                    val text = f.readText()
                    iconImportRegex.findAll(text).forEach { neededNames.add(it.groupValues[2]) }
                    iconCallRegex.findAll(text).forEach { neededNames.add(it.groupValues[1]) }
                }
                extCfg.files.forEach { jarFile ->
                    ZipFile(jarFile).use { zip ->
                        zip.entries().asSequence().forEach { entry ->
                            if (entry.isDirectory || !entry.name.endsWith(".kt")) return@forEach
                            val baseName = entry.name.substringAfterLast('/').removeSuffix(".kt")
                            if (baseName !in neededNames) return@forEach
                            val slash = entry.name.indexOf('/')
                            val rel = if (slash > 0) entry.name.substring(slash + 1) else entry.name
                            val target = File(cRoot, rel)
                            if (!target.exists()) {
                                writeEntry(zip, entry.name, cRoot, rel)
                            }
                        }
                    }
                }
            }
        }
    }
}

extra["registerExtractSourcesTask"] = ::registerExtractSourcesTask

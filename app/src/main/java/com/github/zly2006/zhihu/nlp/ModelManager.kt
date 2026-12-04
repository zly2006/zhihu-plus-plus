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

package com.github.zly2006.zhihu.nlp

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.github.zly2006.zhihu.i18n.AndroidNlpStrings
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.request.head
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.etag
import io.ktor.utils.io.jvm.javaio.toInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

/** 自有模型错误保留诊断原文，展示时按当前语言解析；不翻译第三方异常。 */
internal class NlpDisplayFailure(
    diagnosticMessage: String,
    val displayMessage: () -> String,
) : IllegalStateException(diagnosticMessage)

internal fun Throwable.nlpDisplayMessage(fallback: () -> String): String =
    if (this is NlpDisplayFailure) displayMessage() else message ?: fallback()

object ModelManager {
    private const val TAG = "ModelManager"
    private val client = HttpClient(Android)

    data class RemoteFile(
        val url: String,
        val localFileName: String,
    )

    suspend fun downloadModel(
        context: Context,
        modelId: String,
        files: List<RemoteFile>,
        onProgress: (Float) -> Unit,
    ): Map<String, File> = withContext(Dispatchers.IO) {
        val modelDir = File(context.filesDir, "models/$modelId")
        if (!modelDir.exists()) modelDir.mkdirs()

        val result = mutableMapOf<String, File>()
        val fileSizes = mutableMapOf<String, Long>()
        var totalBytesToDownload = 0L

        val filesToDownload = mutableListOf<RemoteFile>()
        val metadataPrefs = context.getSharedPreferences("model_manager", Context.MODE_PRIVATE)

        for (file in files) {
            val destFile = File(modelDir, file.localFileName)

            try {
                val head = client.head(file.url)
                val remoteEtag = head.etag()
                val storedEtag = metadataPrefs.getString(storedMetadataKey(modelId, file.localFileName, "etag"), null)
                val remoteSize = head.contentLength() ?: 0L
                val storedSize = metadataPrefs.getLong(storedMetadataKey(modelId, file.localFileName, "size"), -1L)
                val storedSha256 = metadataPrefs.getString(storedMetadataKey(modelId, file.localFileName, "sha256"), null)

                val needsRedownload =
                    if (destFile.exists()) {
                        val localSize = destFile.length()
                        val sizeMatches = localSize == storedSize && localSize == remoteSize

                        if (!sizeMatches) {
                            Log.w(
                                TAG,
                                "File ${file.localFileName} size mismatch (local=$localSize, stored=$storedSize, remote=$remoteSize)",
                            )
                            true
                        } else if (storedSha256 != null) {
                            val localSha256 = calculateSha256(destFile)
                            if (localSha256 != storedSha256) {
                                Log.w(TAG, "File ${file.localFileName} SHA256 mismatch")
                                true
                            } else {
                                remoteEtag == null || storedEtag != remoteEtag
                            }
                        } else {
                            remoteEtag == null || storedEtag != remoteEtag
                        }
                    } else {
                        true
                    }

                if (!needsRedownload) {
                    Log.d(TAG, "File ${file.localFileName} is up to date and verified.")
                    result[file.localFileName] = destFile
                } else {
                    Log.d(TAG, "File ${file.localFileName} needs download (local ETag=$storedEtag, remote=$remoteEtag).")
                    filesToDownload.add(file)
                    fileSizes[file.url] = remoteSize
                    totalBytesToDownload += remoteSize
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to check update for ${file.url}", e)
                if (destFile.exists()) {
                    val storedSize = metadataPrefs.getLong(storedMetadataKey(modelId, file.localFileName, "size"), -1L)
                    if (storedSize > 0 && destFile.length() == storedSize) {
                        Log.w(TAG, "Using existing file ${file.localFileName} (network check failed)")
                        result[file.localFileName] = destFile
                    } else {
                        throw NlpDisplayFailure("Local file ${file.localFileName} is corrupted and cannot verify remote version") {
                            AndroidNlpStrings.localModelCorrupted(file.localFileName)
                        }
                    }
                } else {
                    throw e
                }
            }
        }

        if (filesToDownload.isEmpty()) {
            onProgress(1.0f)
            return@withContext result
        }

        var downloadedBytesGlobal = 0L

        for (file in filesToDownload) {
            val destFile = File(modelDir, file.localFileName)
            val tempFile = File(modelDir, file.localFileName + ".tmp")

            Log.d(TAG, "Downloading ${file.url}...")

            client
                .prepareGet(file.url)
                .execute { httpResponse ->
                    val channel = httpResponse.bodyAsChannel()
                    val output = FileOutputStream(tempFile)
                    try {
                        val input = channel.toInputStream()
                        val buffer = ByteArray(8192)
                        var bytesRead = input.read(buffer)
                        while (bytesRead >= 0) {
                            output.write(buffer, 0, bytesRead)
                            downloadedBytesGlobal += bytesRead
                            if (totalBytesToDownload > 0) {
                                onProgress(downloadedBytesGlobal.toFloat() / totalBytesToDownload)
                            }
                            bytesRead = input.read(buffer)
                        }
                    } finally {
                        output.close()
                    }

                    val expectedSize = fileSizes[file.url] ?: 0L
                    if (expectedSize > 0 && tempFile.length() != expectedSize) {
                        tempFile.delete()
                        val actualSize = tempFile.length()
                        throw NlpDisplayFailure(
                            "Downloaded file size mismatch for ${file.localFileName}: expected=$expectedSize, actual=$actualSize",
                        ) {
                            AndroidNlpStrings.downloadSizeMismatch(file.localFileName, expectedSize, actualSize)
                        }
                    }

                    val sha256 = calculateSha256(tempFile)
                    metadataPrefs.edit {
                        putString(storedMetadataKey(modelId, file.localFileName, "sha256"), sha256)
                        httpResponse.etag()?.let { etag ->
                            putString(storedMetadataKey(modelId, file.localFileName, "etag"), etag)
                        }
                        putLong(storedMetadataKey(modelId, file.localFileName, "size"), tempFile.length())
                    }
                }

            if (destFile.exists()) destFile.delete()
            tempFile.renameTo(destFile)
            result[file.localFileName] = destFile
        }

        for (file in files) {
            if (!result.containsKey(file.localFileName)) {
                result[file.localFileName] = File(modelDir, file.localFileName)
            }
        }

        return@withContext result
    }

    private fun storedMetadataKey(modelId: String, fileName: String, suffix: String): String = "${modelId}_${fileName}_$suffix"

    private fun calculateSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buffer = ByteArray(8192)
            var bytesRead = fis.read(buffer)
            while (bytesRead != -1) {
                digest.update(buffer, 0, bytesRead)
                bytesRead = fis.read(buffer)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

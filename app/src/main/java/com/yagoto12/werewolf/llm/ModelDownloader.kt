package com.yagoto12.werewolf.llm

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

object ModelDownloader {

    suspend fun downloadModel(
        context: Context,
        variant: GemmaModelVariant = GemmaModelVariant.E2B,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ) = withContext(Dispatchers.IO) {
        val targetFile = GemmaModelConfig.getModelFile(context, variant)
        val tempFile = GemmaModelConfig.getTempFile(context, variant)

        var currentUrl = variant.downloadUrl
        var connection: HttpURLConnection? = null
        var redirects = 0

        try {
            while (true) {
                coroutineContext.ensureActive()
                val url = URL(currentUrl)
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 30_000
                    readTimeout = 60_000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "WerewolfGameWithAI-Android/1.0")
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                        ?: throw IOException("Redirect without Location header (HTTP $code)")
                    conn.disconnect()
                    currentUrl = URL(url, location).toString()
                    redirects++
                    if (redirects > 10) {
                        throw IOException("Too many redirects while downloading model")
                    }
                } else {
                    connection = conn
                    break
                }
            }

            val responseCode = connection.responseCode
            if (responseCode != HttpURLConnection.HTTP_OK) {
                if (responseCode == HttpURLConnection.HTTP_UNAUTHORIZED ||
                    responseCode == HttpURLConnection.HTTP_FORBIDDEN
                ) {
                    throw IOException(
                        "${variant.displayName} はライセンス同意が必要なモデルのため直接ダウンロードできません (HTTP $responseCode)。" +
                            "端末の ${targetFile.name} に配置するか、認証不要のミラーをご利用ください。"
                    )
                }
                throw IOException("Failed to download model: HTTP $responseCode")
            }

            val totalBytes = connection.contentLengthLong
            if (tempFile.exists()) {
                tempFile.delete()
            }

            BufferedInputStream(connection.inputStream, 64 * 1024).use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    var lastReported = 0L

                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read

                        if (downloaded - lastReported >= 512 * 1024 || (totalBytes > 0 && downloaded == totalBytes)) {
                            lastReported = downloaded
                            onProgress(downloaded, totalBytes)
                        }
                    }
                    output.flush()
                }
            }

            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tempFile.renameTo(targetFile)) {
                throw IOException("Failed to finalize downloaded model file")
            }
        } catch (e: Exception) {
            if (tempFile.exists()) {
                tempFile.delete()
            }
            throw e
        } finally {
            connection?.disconnect()
        }
    }
}

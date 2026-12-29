package com.yagoto12.werewolf.llm

import android.app.ActivityManager
import android.content.Context
import java.io.File
import kotlin.math.roundToInt

enum class GemmaModelVariant(
    val id: String,
    val displayName: String,
    val shortName: String,
    val fileName: String,
    val tempFileName: String,
    val downloadUrl: String,
    val minValidSizeBytes: Long,
    val approxSizeLabel: String
) {
    E2B(
        id = "e2b",
        displayName = "Gemma 4 E2B",
        shortName = "E2B (軽量)",
        fileName = "gemma-4-E2B-it.litertlm",
        tempFileName = "gemma-4-E2B-it.litertlm.tmp",
        downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
        minValidSizeBytes = 1_500_000_000L,
        approxSizeLabel = "約 2.6 GB"
    ),
    E4B(
        id = "e4b",
        displayName = "Gemma 4 E4B",
        shortName = "E4B (高性能)",
        fileName = "gemma-4-E4B-it.litertlm",
        tempFileName = "gemma-4-E4B-it.litertlm.tmp",
        downloadUrl = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm",
        minValidSizeBytes = 2_500_000_000L,
        approxSizeLabel = "約 3.5 GB"
    );

    companion object {
        fun fromId(id: String?): GemmaModelVariant {
            return entries.firstOrNull { it.id == id } ?: E2B
        }
    }
}

object GemmaModelConfig {
    // Legacy constants kept for compatibility with ChatScreen/ChatViewModel
    const val MODEL_NAME = "Gemma 4 E2B"
    const val MODEL_FILENAME = "gemma-4-E2B-it.litertlm"
    const val TEMP_FILENAME = "gemma-4-E2B-it.litertlm.tmp"
    const val DOWNLOAD_URL =
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"
    const val MIN_VALID_SIZE_BYTES = 1_500_000_000L

    // 12GB Android devices typically report ~11.1–11.8 GB via ActivityManager.MemoryInfo.totalMem
    const val MIN_RAM_FOR_E4B_BYTES = 11_000_000_000L

    fun getModelFile(
        context: Context,
        variant: GemmaModelVariant = GemmaModelVariant.E2B
    ): File = File(context.filesDir, variant.fileName)

    fun getTempFile(
        context: Context,
        variant: GemmaModelVariant = GemmaModelVariant.E2B
    ): File = File(context.filesDir, variant.tempFileName)

    fun isModelAvailable(
        context: Context,
        variant: GemmaModelVariant = GemmaModelVariant.E2B
    ): Boolean {
        val file = getModelFile(context, variant)
        return file.exists() && file.length() >= variant.minValidSizeBytes
    }

    fun getTotalRamBytes(context: Context): Long {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0L
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.totalMem
    }

    fun supportsE4B(totalRamBytes: Long): Boolean {
        return totalRamBytes >= MIN_RAM_FOR_E4B_BYTES
    }

    fun formatRamGb(totalRamBytes: Long): String {
        if (totalRamBytes <= 0L) return "不明"
        val gb = totalRamBytes / (1024.0 * 1024.0 * 1024.0)
        return "${gb.roundToInt()} GB"
    }
}

package com.yagoto12.werewolf.llm

import android.app.ActivityManager
import android.content.Context
import java.io.File
import kotlin.math.roundToInt

enum class DeviceRamTier {
    /** Under 6GB class RAM: cannot run any Gemma 4 model, Guest-only mode */
    GUEST_ONLY,
    /** 6GB-11GB class RAM: can run Gemma 4 E2B (Solo / Host / Guest) */
    E2B_ONLY,
    /** 12GB+ class RAM: can choose Gemma 4 E2B or E4B (Solo / Host / Guest) */
    E4B_SUPPORTED
}

enum class GemmaModelVariant(
    val id: String,
    val displayName: String,
    val shortName: String,
    val fileName: String,
    val tempFileName: String,
    val downloadUrl: String,
    val minValidSizeBytes: Long,
    val approxSizeLabel: String,
    val guestOnly: Boolean = false
) {
    G3_1B(
        id = "g3_1b",
        displayName = "Gemma 3 1B",
        shortName = "3 1B (子機専用)",
        fileName = "gemma3-1b-it-int4.litertlm",
        tempFileName = "gemma3-1b-it-int4.litertlm.tmp",
        downloadUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.litertlm",
        minValidSizeBytes = 400_000_000L,
        approxSizeLabel = "約 584 MB",
        guestOnly = true
    ),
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

        val hostSelectableEntries: List<GemmaModelVariant>
            get() = entries.filterNot { it.guestOnly }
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

    const val ONE_GB_BYTES = 1_073_741_824L

    // 6GB Android devices typically report ~5.2–5.8 GB via ActivityManager.MemoryInfo.totalMem
    const val MIN_RAM_FOR_E2B_BYTES = 5_000_000_000L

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

    /**
     * Returns device RAM bytes with +1 GB added as requested, so both tier detection
     * and displayed RAM reflect (reported RAM + 1 GB).
     */
    fun getTotalRamBytes(context: Context): Long {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0L
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return adjustReportedRamBytes(info.totalMem)
    }

    fun adjustReportedRamBytes(rawRamBytes: Long): Long {
        return if (rawRamBytes <= 0L) 0L else rawRamBytes + ONE_GB_BYTES
    }

    fun getRamTier(totalRamBytes: Long): DeviceRamTier {
        return when {
            totalRamBytes >= MIN_RAM_FOR_E4B_BYTES -> DeviceRamTier.E4B_SUPPORTED
            totalRamBytes >= MIN_RAM_FOR_E2B_BYTES -> DeviceRamTier.E2B_ONLY
            else -> DeviceRamTier.GUEST_ONLY
        }
    }

    fun supportsAnyModel(totalRamBytes: Long): Boolean {
        return getRamTier(totalRamBytes) != DeviceRamTier.GUEST_ONLY
    }

    fun supportsGuestCoCompute(totalRamBytes: Long): Boolean {
        // Even 3GB RAM devices (+1GB adjusted = 4GB) are allowed to load lightweight E2B CPU mode to help compute.
        return totalRamBytes >= 3_000_000_000L
    }

    fun supportsE4B(totalRamBytes: Long): Boolean {
        return getRamTier(totalRamBytes) == DeviceRamTier.E4B_SUPPORTED
    }

    fun formatRamGb(totalRamBytes: Long): String {
        if (totalRamBytes <= 0L) return "不明"
        val gb = totalRamBytes / (1024.0 * 1024.0 * 1024.0)
        return "${gb.roundToInt()} GB"
    }
}

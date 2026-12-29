package com.yagoto12.werewolf.llm

import android.content.Context
import java.io.File

object GemmaModelConfig {
    const val MODEL_NAME = "Gemma 4 E2B"
    const val MODEL_FILENAME = "gemma-4-E2B-it.litertlm"
    const val TEMP_FILENAME = "gemma-4-E2B-it.litertlm.tmp"
    const val DOWNLOAD_URL =
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"

    // gemma-4-E2B-it.litertlm is ~2.58 GB
    const val MIN_VALID_SIZE_BYTES = 1_500_000_000L

    fun getModelFile(context: Context): File = File(context.filesDir, MODEL_FILENAME)

    fun getTempFile(context: Context): File = File(context.filesDir, TEMP_FILENAME)

    fun isModelAvailable(context: Context): Boolean {
        val file = getModelFile(context)
        return file.exists() && file.length() >= MIN_VALID_SIZE_BYTES
    }
}

package com.yagoto12.werewolf.ui.chat

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.yagoto12.werewolf.llm.GemmaModelConfig
import com.yagoto12.werewolf.llm.ModelDownloader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException

enum class MessageRole {
    USER,
    MODEL
}

data class ChatMessage(
    val id: Long,
    val role: MessageRole,
    val text: String,
    val isStreaming: Boolean = false
)

enum class LlmBackendType(val label: String) {
    GPU("GPU"),
    CPU("CPU")
}

sealed interface ModelStatus {
    data object Checking : ModelStatus
    data object NotDownloaded : ModelStatus
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : ModelStatus
    data class Loading(val backend: LlmBackendType) : ModelStatus
    data class Ready(val backend: LlmBackendType) : ModelStatus
    data class Error(val message: String) : ModelStatus
}

data class ChatUiState(
    val modelStatus: ModelStatus = ModelStatus.Checking,
    val selectedBackend: LlmBackendType = LlmBackendType.GPU,
    val messages: List<ChatMessage> = emptyList(),
    val isGenerating: Boolean = false,
    val errorMessage: String? = null
)

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val executor = Executors.newSingleThreadExecutor()
    private val engineScope = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher())
    private val engineMutex = Mutex()

    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var downloadJob: Job? = null
    private val messageIdGen = AtomicLong(1L)

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    init {
        checkAndLoadModel()
    }

    fun checkAndLoadModel() {
        val context = getApplication<Application>()
        if (GemmaModelConfig.isModelAvailable(context)) {
            loadEngine(
                modelPath = GemmaModelConfig.getModelFile(context).absolutePath,
                backendType = _uiState.value.selectedBackend,
                allowCpuFallback = true
            )
        } else {
            _uiState.update { it.copy(modelStatus = ModelStatus.NotDownloaded, errorMessage = null) }
        }
    }

    fun startDownload() {
        if (downloadJob?.isActive == true) return
        val context = getApplication<Application>()

        downloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    modelStatus = ModelStatus.Downloading(0L, -1L),
                    errorMessage = null
                )
            }
            try {
                ModelDownloader.downloadModel(context) { downloaded, total ->
                    _uiState.update {
                        it.copy(modelStatus = ModelStatus.Downloading(downloaded, total))
                    }
                }
                loadEngine(
                    modelPath = GemmaModelConfig.getModelFile(context).absolutePath,
                    backendType = _uiState.value.selectedBackend,
                    allowCpuFallback = true
                )
            } catch (e: CancellationException) {
                _uiState.update { it.copy(modelStatus = ModelStatus.NotDownloaded) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        modelStatus = ModelStatus.Error("ダウンロード失敗: ${e.message ?: "不明なエラー"}")
                    )
                }
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
    }

    fun switchBackend(backendType: LlmBackendType) {
        if (_uiState.value.selectedBackend == backendType &&
            _uiState.value.modelStatus is ModelStatus.Ready
        ) {
            return
        }
        _uiState.update { it.copy(selectedBackend = backendType) }
        val context = getApplication<Application>()
        if (GemmaModelConfig.isModelAvailable(context)) {
            loadEngine(
                modelPath = GemmaModelConfig.getModelFile(context).absolutePath,
                backendType = backendType,
                allowCpuFallback = false
            )
        }
    }

    private fun loadEngine(
        modelPath: String,
        backendType: LlmBackendType,
        allowCpuFallback: Boolean
    ) {
        engineScope.launch {
            engineMutex.withLock {
                releaseEngineLocked()
                _uiState.update {
                    it.copy(
                        modelStatus = ModelStatus.Loading(backendType),
                        selectedBackend = backendType,
                        errorMessage = null
                    )
                }

                val result = tryInitialize(modelPath, backendType)
                if (result.isSuccess) {
                    _uiState.update {
                        it.copy(
                            modelStatus = ModelStatus.Ready(backendType),
                            selectedBackend = backendType
                        )
                    }
                } else if (allowCpuFallback && backendType == LlmBackendType.GPU) {
                    _uiState.update {
                        it.copy(
                            modelStatus = ModelStatus.Loading(LlmBackendType.CPU),
                            selectedBackend = LlmBackendType.CPU
                        )
                    }
                    val cpuResult = tryInitialize(modelPath, LlmBackendType.CPU)
                    if (cpuResult.isSuccess) {
                        _uiState.update {
                            it.copy(
                                modelStatus = ModelStatus.Ready(LlmBackendType.CPU),
                                selectedBackend = LlmBackendType.CPU
                            )
                        }
                    } else {
                        val err = cpuResult.exceptionOrNull()
                        _uiState.update {
                            it.copy(
                                modelStatus = ModelStatus.Error(
                                    "モデル初期化失敗: ${err?.message ?: "不明なエラー"}"
                                )
                            )
                        }
                    }
                } else {
                    val err = result.exceptionOrNull()
                    _uiState.update {
                        it.copy(
                            modelStatus = ModelStatus.Error(
                                "モデル初期化失敗 (${backendType.label}): ${err?.message ?: "不明なエラー"}"
                            )
                        )
                    }
                }
            }
        }
    }

    private fun tryInitialize(modelPath: String, backendType: LlmBackendType): Result<Unit> {
        return try {
            val backend = when (backendType) {
                LlmBackendType.GPU -> Backend.GPU()
                LlmBackendType.CPU -> Backend.CPU()
            }
            val config = EngineConfig(
                modelPath = modelPath,
                backend = backend,
                cacheDir = getApplication<Application>().cacheDir.path
            )
            val newEngine = Engine(config).also { it.initialize() }
            val newConversation = createNewConversation(newEngine)
            engine = newEngine
            conversation = newConversation
            Result.success(Unit)
        } catch (e: Exception) {
            // Do not call close() on an Engine whose initialize() threw
            conversation = null
            engine = null
            Result.failure(e)
        }
    }

    private fun createNewConversation(targetEngine: Engine): Conversation {
        return targetEngine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(
                    "あなたは親切で自然な日本語で会話するAIアシスタントです。ユーザーの質問に分かりやすく答えてください。"
                ),
                samplerConfig = SamplerConfig(
                    topK = 40,
                    topP = 0.95,
                    temperature = 0.8
                )
            )
        )
    }

    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return

        engineScope.launch {
            if (_uiState.value.modelStatus !is ModelStatus.Ready || _uiState.value.isGenerating) {
                return@launch
            }
            val conv = conversation ?: return@launch

            val userMsg = ChatMessage(
                id = messageIdGen.getAndIncrement(),
                role = MessageRole.USER,
                text = text
            )
            val modelMsgId = messageIdGen.getAndIncrement()
            val modelMsg = ChatMessage(
                id = modelMsgId,
                role = MessageRole.MODEL,
                text = "",
                isStreaming = true
            )

            _uiState.update {
                it.copy(
                    messages = it.messages + userMsg + modelMsg,
                    isGenerating = true,
                    errorMessage = null
                )
            }

            try {
                conv.sendMessageStream(text).collect { chunk ->
                    val chunkText = chunk.toString()
                    _uiState.update { state ->
                        val updated = state.messages.map { msg ->
                            if (msg.id == modelMsgId) {
                                msg.copy(text = msg.text + chunkText)
                            } else {
                                msg
                            }
                        }
                        state.copy(messages = updated)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "生成エラー: ${e.message ?: "不明なエラー"}") }
            } finally {
                _uiState.update { state ->
                    val updated = state.messages.map { msg ->
                        if (msg.id == modelMsgId) {
                            msg.copy(isStreaming = false)
                        } else {
                            msg
                        }
                    }
                    state.copy(messages = updated, isGenerating = false)
                }
            }
        }
    }

    fun stopGeneration() {
        conversation?.cancelProcess()
    }

    fun resetConversation() {
        engineScope.launch {
            engineMutex.withLock {
                val currentEngine = engine ?: return@withLock
                while (_uiState.value.isGenerating) {
                    conversation?.cancelProcess()
                    delay(100)
                }
                conversation?.close()
                conversation = createNewConversation(currentEngine)
                _uiState.update {
                    it.copy(messages = emptyList(), errorMessage = null)
                }
            }
        }
    }

    private suspend fun releaseEngineLocked() {
        while (_uiState.value.isGenerating) {
            conversation?.cancelProcess()
            delay(100)
        }
        conversation?.close()
        conversation = null
        engine?.close()
        engine = null
    }

    override fun onCleared() {
        downloadJob?.cancel()
        engineScope.launch {
            engineMutex.withLock {
                releaseEngineLocked()
            }
            executor.shutdown()
        }.invokeOnCompletion {
            engineScope.cancel()
        }
    }
}

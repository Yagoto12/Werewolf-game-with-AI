package com.yagoto12.werewolf.game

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
import com.yagoto12.werewolf.ui.chat.LlmBackendType
import com.yagoto12.werewolf.ui.chat.ModelStatus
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
import kotlin.random.Random

data class WerewolfUiState(
    val modelStatus: ModelStatus = ModelStatus.Checking,
    val selectedBackend: LlmBackendType = LlmBackendType.GPU,
    val phase: GamePhase = GamePhase.START,
    val day: Int = 1,
    val players: List<Player> = emptyList(),
    val logs: List<GameLogEntry> = emptyList(),
    val isAiThinking: Boolean = false,
    val activeSpeakerName: String? = null,
    val winner: Winner? = null,
    val errorMessage: String? = null
) {
    val humanPlayer: Player?
        get() = players.firstOrNull { it.isHuman }

    val alivePlayers: List<Player>
        get() = players.filter { it.isAlive }
}

class WerewolfViewModel(application: Application) : AndroidViewModel(application) {

    private val executor = Executors.newSingleThreadExecutor()
    private val engineScope = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher())
    private val engineMutex = Mutex()

    private var engine: Engine? = null
    private var activeConversation: Conversation? = null
    private var downloadJob: Job? = null
    private val logIdGen = AtomicLong(1L)

    private val _uiState = MutableStateFlow(WerewolfUiState())
    val uiState: StateFlow<WerewolfUiState> = _uiState.asStateFlow()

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
            engine = newEngine
            Result.success(Unit)
        } catch (e: Exception) {
            engine = null
            Result.failure(e)
        }
    }

    fun startNewGame() {
        if (_uiState.value.modelStatus !is ModelStatus.Ready) return
        val players = WerewolfRoster.createPlayersWithRandomWerewolf()
        _uiState.update {
            it.copy(
                phase = GamePhase.ROLE_REVEAL,
                day = 1,
                players = players,
                logs = emptyList(),
                isAiThinking = false,
                activeSpeakerName = null,
                winner = null,
                errorMessage = null
            )
        }
    }

    fun returnToStart() {
        activeConversation?.cancelProcess()
        _uiState.update {
            it.copy(
                phase = GamePhase.START,
                day = 1,
                players = emptyList(),
                logs = emptyList(),
                isAiThinking = false,
                activeSpeakerName = null,
                winner = null,
                errorMessage = null
            )
        }
    }

    fun beginDayDiscussion() {
        val state = _uiState.value
        val day = state.day
        appendLog(
            type = LogEntryType.SYSTEM,
            text = "${day}日目の昼になりました。5人の中に人狼が1人潜んでいます。議論を始めてください。"
        )
        _uiState.update { it.copy(phase = GamePhase.DAY_DISCUSSION) }
        triggerAiDiscussionRound()
    }

    fun sendHumanMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        val state = _uiState.value
        if (state.phase != GamePhase.DAY_DISCUSSION || state.isAiThinking) return
        val human = state.humanPlayer ?: return
        if (!human.isAlive) return

        appendLog(
            type = LogEntryType.SPEECH,
            speakerName = human.name,
            speakerId = human.id,
            text = text
        )
        triggerAiDiscussionRound()
    }

    fun triggerAiDiscussionRound() {
        engineScope.launch {
            engineMutex.withLock {
                val currentEngine = engine ?: return@withLock
                val state = _uiState.value
                if (state.phase != GamePhase.DAY_DISCUSSION) return@withLock

                val aliveAis = state.players.filter { !it.isHuman && it.isAlive }
                _uiState.update { it.copy(isAiThinking = true, errorMessage = null) }

                try {
                    for (ai in aliveAis) {
                        if (_uiState.value.phase != GamePhase.DAY_DISCUSSION) break
                        _uiState.update { it.copy(activeSpeakerName = ai.name) }

                        val speechId = logIdGen.getAndIncrement()
                        _uiState.update { s ->
                            s.copy(
                                logs = s.logs + GameLogEntry(
                                    id = speechId,
                                    type = LogEntryType.SPEECH,
                                    speakerName = ai.name,
                                    speakerId = ai.id,
                                    text = "",
                                    isStreaming = true
                                )
                            )
                        }

                        val systemPrompt = buildAiSystemPrompt(ai, _uiState.value)
                        val userPrompt = buildDiscussionPrompt(ai, _uiState.value)
                        val generated = runSingleTurnStreaming(
                            targetEngine = currentEngine,
                            systemInstruction = systemPrompt,
                            userPrompt = userPrompt
                        ) { partial ->
                            _uiState.update { s ->
                                s.copy(
                                    logs = s.logs.map { entry ->
                                        if (entry.id == speechId) {
                                            entry.copy(text = partial)
                                        } else {
                                            entry
                                        }
                                    }
                                )
                            }
                        }

                        val finalSpeech = generated.trim().ifEmpty { "うーん、まだ判断が難しいですね。" }
                        _uiState.update { s ->
                            s.copy(
                                logs = s.logs.map { entry ->
                                    if (entry.id == speechId) {
                                        entry.copy(text = finalSpeech, isStreaming = false)
                                    } else {
                                        entry
                                    }
                                }
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.update { it.copy(errorMessage = "AI発言エラー: ${e.message ?: "不明なエラー"}") }
                } finally {
                    _uiState.update { it.copy(isAiThinking = false, activeSpeakerName = null) }
                }
            }
        }
    }

    fun moveToVoting() {
        val state = _uiState.value
        if (state.phase != GamePhase.DAY_DISCUSSION || state.isAiThinking) return
        appendLog(
            type = LogEntryType.SYSTEM,
            text = "議論終了！追放するプレイヤーに投票してください。"
        )
        _uiState.update { it.copy(phase = GamePhase.DAY_VOTE) }

        // If human is already eliminated, automatically run AI votes
        if (state.humanPlayer?.isAlive == false) {
            submitVote(humanTargetId = null)
        }
    }

    fun submitVote(humanTargetId: String?) {
        engineScope.launch {
            engineMutex.withLock {
                val currentEngine = engine ?: return@withLock
                val state = _uiState.value
                if (state.phase != GamePhase.DAY_VOTE) return@withLock

                _uiState.update { it.copy(isAiThinking = true, activeSpeakerName = "投票集計中", errorMessage = null) }

                try {
                    val votes = mutableMapOf<String, String>() // voterId -> targetId
                    val alivePlayers = state.alivePlayers

                    if (humanTargetId != null) {
                        val human = state.humanPlayer
                        if (human != null && human.isAlive) {
                            votes[human.id] = humanTargetId
                        }
                    }

                    val aliveAis = alivePlayers.filter { !it.isHuman }
                    for (ai in aliveAis) {
                        _uiState.update { it.copy(activeSpeakerName = "${ai.name} が投票中") }
                        val candidates = alivePlayers.filter { it.id != ai.id }
                        val chosen = chooseTargetWithAi(
                            targetEngine = currentEngine,
                            ai = ai,
                            candidates = candidates,
                            state = _uiState.value,
                            isNightAttack = false
                        )
                        votes[ai.id] = chosen.id
                    }

                    // Log all votes
                    val voteSummary = votes.entries.joinToString("\n") { (voterId, targetId) ->
                        val voterName = state.players.firstOrNull { it.id == voterId }?.name ?: voterId
                        val targetName = state.players.firstOrNull { it.id == targetId }?.name ?: targetId
                        "・$voterName → $targetName"
                    }
                    appendLog(type = LogEntryType.VOTE, text = "【投票結果】\n$voteSummary")

                    // Tally votes
                    val counts = votes.values.groupingBy { it }.eachCount()
                    val maxVotes = counts.values.maxOrNull() ?: 0
                    val topIds = counts.filterValues { it == maxVotes }.keys.toList()
                    val executedId = topIds.random(Random)
                    val executedPlayer = state.players.first { it.id == executedId }

                    val updatedPlayers = state.players.map {
                        if (it.id == executedId) it.copy(isAlive = false) else it
                    }

                    appendLog(
                        type = LogEntryType.ELIMINATION,
                        text = "${executedPlayer.name} が投票により追放されました。"
                    )

                    val winner = WerewolfRoster.checkWinner(updatedPlayers)
                    if (winner != null) {
                        _uiState.update {
                            it.copy(
                                players = updatedPlayers,
                                phase = GamePhase.GAME_OVER,
                                winner = winner
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                players = updatedPlayers,
                                phase = GamePhase.NIGHT_ACTION
                            )
                        }
                        appendLog(
                            type = LogEntryType.SYSTEM,
                            text = "${state.day}日目の夜になりました。人狼が襲撃先を選んでいます..."
                        )

                        // If human is NOT the werewolf (or is dead), AI werewolf acts automatically
                        val human = updatedPlayers.firstOrNull { it.isHuman }
                        if (human == null || !human.isAlive || human.role != Role.WEREWOLF) {
                            performNightAttackLocked(currentEngine, humanTargetId = null)
                        }
                    }
                } catch (e: Exception) {
                    _uiState.update { it.copy(errorMessage = "投票処理エラー: ${e.message ?: "不明なエラー"}") }
                } finally {
                    _uiState.update { it.copy(isAiThinking = false, activeSpeakerName = null) }
                }
            }
        }
    }

    fun submitNightAttack(targetId: String) {
        engineScope.launch {
            engineMutex.withLock {
                val currentEngine = engine ?: return@withLock
                if (_uiState.value.phase != GamePhase.NIGHT_ACTION) return@withLock
                _uiState.update { it.copy(isAiThinking = true, errorMessage = null) }
                try {
                    performNightAttackLocked(currentEngine, humanTargetId = targetId)
                } finally {
                    _uiState.update { it.copy(isAiThinking = false, activeSpeakerName = null) }
                }
            }
        }
    }

    private suspend fun performNightAttackLocked(
        currentEngine: Engine,
        humanTargetId: String?
    ) {
        val state = _uiState.value
        val werewolf = state.players.firstOrNull { it.isAlive && it.role == Role.WEREWOLF } ?: return
        val victims = state.players.filter { it.isAlive && it.role == Role.VILLAGER }
        if (victims.isEmpty()) return

        val targetPlayer = if (humanTargetId != null) {
            victims.firstOrNull { it.id == humanTargetId } ?: victims.random(Random)
        } else {
            _uiState.update { it.copy(activeSpeakerName = "夜が更けています...") }
            chooseTargetWithAi(
                targetEngine = currentEngine,
                ai = werewolf,
                candidates = victims,
                state = state,
                isNightAttack = true
            )
        }

        val updatedPlayers = state.players.map {
            if (it.id == targetPlayer.id) it.copy(isAlive = false) else it
        }
        val nextDay = state.day + 1

        appendLog(
            type = LogEntryType.ELIMINATION,
            text = "朝になりました。昨夜、${targetPlayer.name} が人狼に襲撃されました。"
        )

        val winner = WerewolfRoster.checkWinner(updatedPlayers)
        if (winner != null) {
            _uiState.update {
                it.copy(
                    players = updatedPlayers,
                    phase = GamePhase.GAME_OVER,
                    winner = winner
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    players = updatedPlayers,
                    day = nextDay,
                    phase = GamePhase.DAY_DISCUSSION
                )
            }
            appendLog(
                type = LogEntryType.SYSTEM,
                text = "${nextDay}日目の昼になりました。議論を続けてください。"
            )
        }
    }

    private suspend fun chooseTargetWithAi(
        targetEngine: Engine,
        ai: Player,
        candidates: List<Player>,
        state: WerewolfUiState,
        isNightAttack: Boolean
    ): Player {
        if (candidates.size == 1) return candidates.first()

        val candidateNames = candidates.joinToString("、") { it.name }
        val systemPrompt = buildAiSystemPrompt(ai, state)
        val prompt = if (isNightAttack) {
            """
            今は夜です。あなたは人狼として、今夜襲撃する村人を1人選んでください。
            候補: $candidateNames
            選んだ相手の名前だけを1行で答えてください。
            """.trimIndent()
        } else {
            """
            議論が終わりました。追放したいプレイヤーを1人選んで投票してください。
            候補: $candidateNames
            ${formatRecentLogs(state.logs)}
            選んだ相手の名前だけを1行で答えてください。
            """.trimIndent()
        }

        return try {
            val reply = runSingleTurnStreaming(
                targetEngine = targetEngine,
                systemInstruction = systemPrompt,
                userPrompt = prompt,
                onPartial = {}
            )
            candidates.firstOrNull { reply.contains(it.name) } ?: candidates.random(Random)
        } catch (_: Exception) {
            candidates.random(Random)
        }
    }

    private suspend fun runSingleTurnStreaming(
        targetEngine: Engine,
        systemInstruction: String,
        userPrompt: String,
        onPartial: (String) -> Unit
    ): String {
        val conv = targetEngine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(systemInstruction),
                samplerConfig = SamplerConfig(
                    topK = 40,
                    topP = 0.95,
                    temperature = 0.8
                )
            )
        )
        activeConversation = conv
        val sb = StringBuilder()
        try {
            conv.sendMessageStream(userPrompt).collect { chunk ->
                sb.append(chunk.toString())
                onPartial(sb.toString())
            }
        } finally {
            activeConversation = null
            conv.close()
        }
        return sb.toString()
    }

    private fun buildAiSystemPrompt(ai: Player, state: WerewolfUiState): String {
        val aliveNames = state.alivePlayers.joinToString("、") { it.name }
        val roleHint = if (ai.role == Role.WEREWOLF) {
            "あなたの秘密の役職は【人狼】です。絶対に自分が人狼だとバレないように村人のふりをして、他の誰かを自然に疑ってください。"
        } else {
            "あなたの秘密の役職は【村人】です。他のプレイヤーの発言から人狼を見つけ出してください。"
        }
        return """
            あなたは5人村の人狼ゲームに参加しているプレイヤー「${ai.name}」です。
            性格: ${ai.personality}
            配役: 人狼1人、村人4人（特殊役職なし）。
            生存者: $aliveNames
            $roleHint
            ルール: 必ず日本語で、1〜2文の自然な会話口調で短く発言してください。自分の名前や「」などの装飾は付けず、セリフだけを出力してください。
        """.trimIndent()
    }

    private fun buildDiscussionPrompt(ai: Player, state: WerewolfUiState): String {
        val recent = formatRecentLogs(state.logs)
        return """
            現在は${state.day}日目の昼の議論です。
            $recent
            ${ai.name}として、次の発言を1〜2文で短く話してください。
        """.trimIndent()
    }

    private fun formatRecentLogs(logs: List<GameLogEntry>): String {
        val recent = logs.takeLast(12)
        if (recent.isEmpty()) return "これまでの発言: まだありません。"
        val lines = recent.joinToString("\n") { entry ->
            if (entry.speakerName != null) {
                "${entry.speakerName}: ${entry.text}"
            } else {
                "[進行] ${entry.text}"
            }
        }
        return "これまでの流れ:\n$lines"
    }

    private fun appendLog(
        type: LogEntryType,
        text: String,
        speakerName: String? = null,
        speakerId: String? = null
    ) {
        _uiState.update { state ->
            state.copy(
                logs = state.logs + GameLogEntry(
                    id = logIdGen.getAndIncrement(),
                    type = type,
                    speakerName = speakerName,
                    speakerId = speakerId,
                    text = text
                )
            )
        }
    }

    private suspend fun releaseEngineLocked() {
        while (_uiState.value.isAiThinking) {
            activeConversation?.cancelProcess()
            delay(100)
        }
        activeConversation?.close()
        activeConversation = null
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

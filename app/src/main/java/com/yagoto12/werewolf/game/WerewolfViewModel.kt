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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random

data class WerewolfUiState(
    val modelStatus: ModelStatus = ModelStatus.Checking,
    val selectedBackend: LlmBackendType = LlmBackendType.GPU,
    val config: GameConfig = GameConfig(),
    val phase: GamePhase = GamePhase.START,
    val nightSubPhase: NightSubPhase = NightSubPhase.NONE,
    val day: Int = 1,
    val players: List<Player> = emptyList(),
    val logs: List<GameLogEntry> = emptyList(),
    val seerResultsByPlayer: Map<String, List<SeerResult>> = emptyMap(),
    val isAutoChatEnabled: Boolean = true,
    val isAiThinking: Boolean = false,
    val activeSpeakerName: String? = null,
    val winner: Winner? = null,
    val learning: AiLearningSnapshot = AiLearningSnapshot(),
    val isLearning: Boolean = false,
    val latestGameLesson: String? = null,
    val errorMessage: String? = null
) {
    val humanPlayer: Player?
        get() = players.firstOrNull { it.isHuman }

    val alivePlayers: List<Player>
        get() = players.filter { it.isAlive }

    val humanSeerResults: List<SeerResult>
        get() = humanPlayer?.let { seerResultsByPlayer[it.id] }.orEmpty()

    val fellowWerewolves: List<Player>
        get() {
            val human = humanPlayer ?: return emptyList()
            if (human.role != Role.WEREWOLF) return emptyList()
            return players.filter { it.role == Role.WEREWOLF && !it.isHuman }
        }
}

class WerewolfViewModel(application: Application) : AndroidViewModel(application) {

    private val executor = Executors.newSingleThreadExecutor()
    private val engineScope = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher())
    private val engineMutex = Mutex()
    private val learningStore = AiLearningStore(application)

    private var engine: Engine? = null

    @Volatile
    private var activeConversation: Conversation? = null

    private var downloadJob: Job? = null
    private var autoDiscussionJob: Job? = null
    private val logIdGen = AtomicLong(1L)

    @Volatile
    private var lastSpeakerId: String? = null

    @Volatile
    private var lastSpeechText: String? = null

    private val pendingHumanReply = AtomicBoolean(false)
    private val interruptForHuman = AtomicBoolean(false)
    private val interruptForPhaseChange = AtomicBoolean(false)

    private val _uiState = MutableStateFlow(
        WerewolfUiState(learning = learningStore.load())
    )
    val uiState: StateFlow<WerewolfUiState> = _uiState.asStateFlow()

    init {
        checkAndLoadModel()
    }

    // --- Game Config Controls ---

    fun updateTotalPlayers(count: Int) {
        val safe = count.coerceIn(5, 8)
        _uiState.update { it.copy(config = it.config.copy(totalPlayers = safe)) }
    }

    fun updateWerewolfCount(count: Int) {
        val safe = count.coerceIn(1, 2)
        _uiState.update { it.copy(config = it.config.copy(werewolfCount = safe)) }
    }

    fun updateSeerCount(count: Int) {
        val safe = count.coerceIn(0, 1)
        _uiState.update { it.copy(config = it.config.copy(seerCount = safe)) }
    }

    fun resetLearning() {
        val cleared = learningStore.clear()
        _uiState.update { it.copy(learning = cleared, latestGameLesson = null) }
    }

    // --- Model Management ---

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

    // --- Game Flow ---

    fun startNewGame() {
        if (_uiState.value.modelStatus !is ModelStatus.Ready) return
        stopAutoDiscussionLoop()
        val config = _uiState.value.config
        val players = WerewolfRoster.createPlayers(config)
        lastSpeakerId = null
        lastSpeechText = null
        pendingHumanReply.set(false)
        interruptForHuman.set(false)
        interruptForPhaseChange.set(false)

        _uiState.update {
            it.copy(
                phase = GamePhase.ROLE_REVEAL,
                nightSubPhase = NightSubPhase.NONE,
                day = 1,
                players = players,
                logs = emptyList(),
                seerResultsByPlayer = emptyMap(),
                isAutoChatEnabled = true,
                isAiThinking = false,
                activeSpeakerName = null,
                winner = null,
                isLearning = false,
                latestGameLesson = null,
                errorMessage = null
            )
        }
    }

    fun returnToStart() {
        interruptForPhaseChange.set(true)
        stopAutoDiscussionLoop()
        runCatching { activeConversation?.cancelProcess() }
        _uiState.update {
            it.copy(
                phase = GamePhase.START,
                nightSubPhase = NightSubPhase.NONE,
                day = 1,
                players = emptyList(),
                logs = emptyList(),
                seerResultsByPlayer = emptyMap(),
                isAiThinking = false,
                activeSpeakerName = null,
                winner = null,
                isLearning = false,
                errorMessage = null
            )
        }
    }

    fun beginDayDiscussion() {
        val state = _uiState.value
        val config = state.config
        appendLog(
            type = LogEntryType.SYSTEM,
            text = "${state.day}日目の昼になりました。（${config.safeTotalPlayers}人村 / ${config.roleSummary()}）\n自由に割り込んで発言できます。AIも順番を待たずにどんどん発言します。"
        )
        interruptForPhaseChange.set(false)
        _uiState.update { it.copy(phase = GamePhase.DAY_DISCUSSION, nightSubPhase = NightSubPhase.NONE) }
        ensureAutoDiscussionLoop()
    }

    fun toggleAutoChat() {
        val next = !_uiState.value.isAutoChatEnabled
        _uiState.update { it.copy(isAutoChatEnabled = next) }
        if (next && _uiState.value.phase == GamePhase.DAY_DISCUSSION) {
            ensureAutoDiscussionLoop()
        } else if (!next) {
            runCatching { activeConversation?.cancelProcess() }
        }
    }

    /**
     * Human can speak AT ANY TIME during DAY_DISCUSSION without waiting for AI turns.
     * Interrupts current AI generation so AI responds right away to the human's statement.
     */
    fun sendHumanMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        val state = _uiState.value
        if (state.phase != GamePhase.DAY_DISCUSSION) return
        val human = state.humanPlayer ?: return
        if (!human.isAlive) return

        appendLog(
            type = LogEntryType.SPEECH,
            speakerName = human.name,
            speakerId = human.id,
            text = text
        )
        lastSpeakerId = human.id
        lastSpeechText = text
        pendingHumanReply.set(true)
        interruptForHuman.set(true)

        // Cancel currently generating AI turn so the next AI immediately reacts to the user
        runCatching { activeConversation?.cancelProcess() }

        ensureAutoDiscussionLoop()
    }

    private fun stopAutoDiscussionLoop() {
        autoDiscussionJob?.cancel()
        autoDiscussionJob = null
    }

    private fun ensureAutoDiscussionLoop() {
        if (autoDiscussionJob?.isActive == true) return
        autoDiscussionJob = viewModelScope.launch {
            while (isActive) {
                val state = _uiState.value
                if (state.phase != GamePhase.DAY_DISCUSSION) break

                val shouldSpeak = state.isAutoChatEnabled || pendingHumanReply.get()
                if (!shouldSpeak) {
                    delay(200)
                    continue
                }

                val aliveAis = state.players.filter { !it.isHuman && it.isAlive }
                if (aliveAis.isEmpty()) {
                    delay(300)
                    continue
                }

                // Clear flags before picking next speaker
                pendingHumanReply.set(false)
                interruptForHuman.set(false)

                val speaker = WerewolfRoster.pickNextSpeaker(
                    aliveAis = aliveAis,
                    lastSpeakerId = lastSpeakerId,
                    recentText = lastSpeechText
                ) ?: break

                executeSingleAiSpeech(speaker)

                // Short pause so conversation flows fast & naturally, unless human interrupted
                if (!pendingHumanReply.get() && _uiState.value.phase == GamePhase.DAY_DISCUSSION) {
                    delay(350)
                }
            }
        }
    }

    private suspend fun executeSingleAiSpeech(ai: Player) {
        engineScope.launch {
            engineMutex.withLock {
                val currentEngine = engine ?: return@withLock
                val state = _uiState.value
                if (state.phase != GamePhase.DAY_DISCUSSION) return@withLock
                if (!state.players.any { it.id == ai.id && it.isAlive }) return@withLock

                _uiState.update {
                    it.copy(
                        isAiThinking = true,
                        activeSpeakerName = ai.name,
                        errorMessage = null
                    )
                }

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

                var generated = ""
                var wasInterrupted = false
                try {
                    val systemPrompt = buildAiSystemPrompt(ai, _uiState.value)
                    val userPrompt = buildDiscussionPrompt(ai, _uiState.value)
                    generated = runSingleTurnStreaming(
                        targetEngine = currentEngine,
                        systemInstruction = systemPrompt,
                        userPrompt = userPrompt
                    ) { partial ->
                        _uiState.update { s ->
                            s.copy(
                                logs = s.logs.map { entry ->
                                    if (entry.id == speechId) entry.copy(text = partial) else entry
                                }
                            )
                        }
                    }
                } catch (_: CancellationException) {
                    wasInterrupted = true
                } catch (e: Exception) {
                    wasInterrupted = interruptForHuman.get() || interruptForPhaseChange.get()
                    if (!wasInterrupted) {
                        _uiState.update { it.copy(errorMessage = "AI発言エラー: ${e.message ?: "不明なエラー"}") }
                    }
                } finally {
                    val interruptedNow = wasInterrupted || interruptForHuman.get() || interruptForPhaseChange.get()
                    val cleaned = generated.trim()
                    _uiState.update { s ->
                        val updatedLogs = if (cleaned.isEmpty() && interruptedNow) {
                            s.logs.filterNot { it.id == speechId }
                        } else {
                            val finalText = when {
                                cleaned.isEmpty() -> "うーん、今はまだ様子を見ようかな。"
                                interruptedNow -> "$cleaned…"
                                else -> cleaned
                            }
                            s.logs.map { entry ->
                                if (entry.id == speechId) {
                                    entry.copy(text = finalText, isStreaming = false)
                                } else {
                                    entry
                                }
                            }
                        }
                        s.copy(
                            logs = updatedLogs,
                            isAiThinking = false,
                            activeSpeakerName = null
                        )
                    }
                    if (!interruptedNow && cleaned.isNotEmpty()) {
                        lastSpeakerId = ai.id
                        lastSpeechText = cleaned
                    }
                }
            }
        }.join()
    }

    fun moveToVoting() {
        val state = _uiState.value
        if (state.phase != GamePhase.DAY_DISCUSSION) return

        interruptForPhaseChange.set(true)
        stopAutoDiscussionLoop()
        runCatching { activeConversation?.cancelProcess() }

        appendLog(
            type = LogEntryType.SYSTEM,
            text = "議論終了！追放するプレイヤーに投票してください。"
        )
        _uiState.update {
            it.copy(
                phase = GamePhase.DAY_VOTE,
                nightSubPhase = NightSubPhase.NONE
            )
        }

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
                            actionType = AiActionType.VOTE
                        )
                        votes[ai.id] = chosen.id
                    }

                    val voteSummary = votes.entries.joinToString("\n") { (voterId, targetId) ->
                        val voterName = state.players.firstOrNull { it.id == voterId }?.name ?: voterId
                        val targetName = state.players.firstOrNull { it.id == targetId }?.name ?: targetId
                        "・$voterName → $targetName"
                    }
                    appendLog(type = LogEntryType.VOTE, text = "【投票結果】\n$voteSummary")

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
                        finishGameLocked(currentEngine, updatedPlayers, winner, state.day)
                    } else {
                        enterNightPhaseLocked(currentEngine, updatedPlayers, state.day)
                    }
                } catch (e: Exception) {
                    _uiState.update { it.copy(errorMessage = "投票処理エラー: ${e.message ?: "不明なエラー"}") }
                } finally {
                    _uiState.update { it.copy(isAiThinking = false, activeSpeakerName = null) }
                }
            }
        }
    }

    private suspend fun enterNightPhaseLocked(
        currentEngine: Engine,
        updatedPlayers: List<Player>,
        day: Int
    ) {
        val human = updatedPlayers.firstOrNull { it.isHuman }
        val humanAlive = human?.isAlive == true

        _uiState.update {
            it.copy(
                players = updatedPlayers,
                phase = GamePhase.NIGHT_ACTION,
                nightSubPhase = NightSubPhase.AI_PROCESSING
            )
        }
        appendLog(type = LogEntryType.SYSTEM, text = "${day}日目の夜になりました。")

        when {
            humanAlive && human.role == Role.SEER -> {
                _uiState.update { it.copy(nightSubPhase = NightSubPhase.HUMAN_SEER) }
            }
            humanAlive && human.role == Role.WEREWOLF -> {
                // If an AI Seer is alive, run their inspection secretly before waiting for human werewolf
                performAiSeerIfAliveLocked(currentEngine)
                _uiState.update { it.copy(nightSubPhase = NightSubPhase.HUMAN_WEREWOLF) }
            }
            else -> {
                performAiSeerIfAliveLocked(currentEngine)
                performNightAttackLocked(currentEngine, humanTargetId = null)
            }
        }
    }

    fun submitSeerInspection(targetId: String) {
        engineScope.launch {
            engineMutex.withLock {
                val currentEngine = engine ?: return@withLock
                val state = _uiState.value
                if (state.phase != GamePhase.NIGHT_ACTION || state.nightSubPhase != NightSubPhase.HUMAN_SEER) {
                    return@withLock
                }
                val seer = state.humanPlayer ?: return@withLock
                val target = state.alivePlayers.firstOrNull { it.id == targetId && it.id != seer.id } ?: return@withLock

                val result = SeerResult(
                    day = state.day,
                    targetId = target.id,
                    targetName = target.name,
                    isWerewolf = target.role == Role.WEREWOLF
                )
                recordSeerResult(seer.id, result)
                appendLog(
                    type = LogEntryType.SEER_RESULT,
                    text = "【占い結果（あなただけに見えています）】\n${target.name} は【${if (result.isWerewolf) "人狼" else "人間"}】でした。"
                )

                _uiState.update {
                    it.copy(
                        nightSubPhase = NightSubPhase.AI_PROCESSING,
                        isAiThinking = true,
                        activeSpeakerName = "夜が更けています..."
                    )
                }
                try {
                    performNightAttackLocked(currentEngine, humanTargetId = null)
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
                if (_uiState.value.phase != GamePhase.NIGHT_ACTION ||
                    _uiState.value.nightSubPhase != NightSubPhase.HUMAN_WEREWOLF
                ) {
                    return@withLock
                }
                _uiState.update {
                    it.copy(
                        nightSubPhase = NightSubPhase.AI_PROCESSING,
                        isAiThinking = true,
                        errorMessage = null
                    )
                }
                try {
                    performNightAttackLocked(currentEngine, humanTargetId = targetId)
                } finally {
                    _uiState.update { it.copy(isAiThinking = false, activeSpeakerName = null) }
                }
            }
        }
    }

    private suspend fun performAiSeerIfAliveLocked(currentEngine: Engine) {
        val state = _uiState.value
        val aiSeer = state.players.firstOrNull { !it.isHuman && it.isAlive && it.role == Role.SEER } ?: return
        val alreadyCheckedIds = state.seerResultsByPlayer[aiSeer.id]?.map { it.targetId }?.toSet().orEmpty()
        val candidates = state.alivePlayers
            .filter { it.id != aiSeer.id && it.id !in alreadyCheckedIds }
            .ifEmpty { state.alivePlayers.filter { it.id != aiSeer.id } }
        if (candidates.isEmpty()) return

        _uiState.update { it.copy(activeSpeakerName = "夜の行動中...") }
        val target = chooseTargetWithAi(
            targetEngine = currentEngine,
            ai = aiSeer,
            candidates = candidates,
            state = state,
            actionType = AiActionType.SEER
        )
        recordSeerResult(
            playerId = aiSeer.id,
            result = SeerResult(
                day = state.day,
                targetId = target.id,
                targetName = target.name,
                isWerewolf = target.role == Role.WEREWOLF
            )
        )
    }

    private suspend fun performNightAttackLocked(
        currentEngine: Engine,
        humanTargetId: String?
    ) {
        val state = _uiState.value
        val actingWerewolf = state.players.firstOrNull { it.isAlive && it.role == Role.WEREWOLF } ?: return
        val victims = state.players.filter { it.isAlive && !it.role.isWerewolfTeam }
        if (victims.isEmpty()) return

        val targetPlayer = if (humanTargetId != null) {
            victims.firstOrNull { it.id == humanTargetId } ?: victims.random(Random)
        } else {
            _uiState.update { it.copy(activeSpeakerName = "夜が更けています...") }
            val aiWolf = state.players.firstOrNull { !it.isHuman && it.isAlive && it.role == Role.WEREWOLF }
                ?: actingWerewolf
            chooseTargetWithAi(
                targetEngine = currentEngine,
                ai = aiWolf,
                candidates = victims,
                state = state,
                actionType = AiActionType.ATTACK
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
            finishGameLocked(currentEngine, updatedPlayers, winner, state.day)
        } else {
            lastSpeakerId = null
            lastSpeechText = null
            interruptForPhaseChange.set(false)
            _uiState.update {
                it.copy(
                    players = updatedPlayers,
                    day = nextDay,
                    phase = GamePhase.DAY_DISCUSSION,
                    nightSubPhase = NightSubPhase.NONE
                )
            }
            appendLog(
                type = LogEntryType.SYSTEM,
                text = "${nextDay}日目の昼になりました。自由に発言できます。"
            )
            ensureAutoDiscussionLoop()
        }
    }

    private suspend fun finishGameLocked(
        currentEngine: Engine,
        finalPlayers: List<Player>,
        winner: Winner,
        totalDays: Int
    ) {
        interruptForPhaseChange.set(true)
        stopAutoDiscussionLoop()

        _uiState.update {
            it.copy(
                players = finalPlayers,
                phase = GamePhase.GAME_OVER,
                nightSubPhase = NightSubPhase.NONE,
                winner = winner,
                isLearning = true,
                latestGameLesson = null
            )
        }

        val werewolfNames = finalPlayers.filter { it.role == Role.WEREWOLF }.map { it.name }
        val config = _uiState.value.config
        val roleListText = finalPlayers.joinToString("\n") {
            "・${it.name}: ${it.role.displayName}（${if (it.isAlive) "生存" else "脱落"}）"
        }
        val logExcerpt = formatRecentLogs(_uiState.value.logs, limit = 16)

        val reflectionPrompt = """
            先ほどの人狼ゲームが終了しました。次回以降のプレイに活かすための「戦術的な教訓」を1文（60〜90文字程度）だけで簡潔にまとめてください。
            配役: ${config.safeTotalPlayers}人村（${config.roleSummary()}）
            結果: ${winner.title}（${totalDays}日間）
            本当の役職:
            $roleListText
            $logExcerpt
            教訓の本文だけを出力してください。
        """.trimIndent()

        val learnedText = try {
            val raw = runSingleTurnStreaming(
                targetEngine = currentEngine,
                systemInstruction = "あなたは人狼ゲームの分析コーチです。勝敗の要因を踏まえ、次回の村人と人狼に役立つ具体的な教訓を日本語1文で短く出力してください。",
                userPrompt = reflectionPrompt,
                onPartial = {}
            )
            raw.trim().ifBlank {
                AiLearningLogic.buildFallbackLesson(winner, config, totalDays, werewolfNames)
            }
        } catch (_: Exception) {
            AiLearningLogic.buildFallbackLesson(winner, config, totalDays, werewolfNames)
        }

        val updatedLearning = AiLearningLogic.recordMatch(
            current = _uiState.value.learning,
            winner = winner,
            rawLesson = learnedText
        )
        learningStore.save(updatedLearning)

        _uiState.update {
            it.copy(
                learning = updatedLearning,
                isLearning = false,
                latestGameLesson = updatedLearning.lastReflection
            )
        }
    }

    private fun recordSeerResult(playerId: String, result: SeerResult) {
        _uiState.update { state ->
            val currentList = state.seerResultsByPlayer[playerId].orEmpty()
            state.copy(
                seerResultsByPlayer = state.seerResultsByPlayer + (playerId to (currentList + result))
            )
        }
    }

    private enum class AiActionType { VOTE, ATTACK, SEER }

    private suspend fun chooseTargetWithAi(
        targetEngine: Engine,
        ai: Player,
        candidates: List<Player>,
        state: WerewolfUiState,
        actionType: AiActionType
    ): Player {
        if (candidates.size == 1) return candidates.first()

        // If AI is Seer and knows a living werewolf, prioritize voting them out
        if (actionType == AiActionType.VOTE && ai.role == Role.SEER) {
            val knownWolfIds = state.seerResultsByPlayer[ai.id]
                .orEmpty()
                .filter { it.isWerewolf }
                .map { it.targetId }
                .toSet()
            val wolfCandidate = candidates.firstOrNull { it.id in knownWolfIds }
            if (wolfCandidate != null) return wolfCandidate
        }

        val candidateNames = candidates.joinToString("、") { it.name }
        val systemPrompt = buildAiSystemPrompt(ai, state)
        val prompt = when (actionType) {
            AiActionType.ATTACK -> """
                今は夜です。人狼として今夜襲撃する村人陣営を1人選んでください。
                候補: $candidateNames
                選んだ相手の名前だけを1行で答えてください。
            """.trimIndent()

            AiActionType.SEER -> """
                今は夜です。占い師として今夜占いたい相手を1人選んでください。
                候補: $candidateNames
                ${formatRecentLogs(state.logs)}
                選んだ相手の名前だけを1行で答えてください。
            """.trimIndent()

            AiActionType.VOTE -> """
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
                    temperature = 0.85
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
            runCatching { conv.close() }
        }
        return sb.toString()
    }

    private fun buildAiSystemPrompt(ai: Player, state: WerewolfUiState): String {
        val aliveNames = state.alivePlayers.joinToString("、") { it.name }
        val config = state.config
        val roleHint = when (ai.role) {
            Role.WEREWOLF -> {
                val fellows = state.players.filter { it.role == Role.WEREWOLF && it.id != ai.id }
                val fellowInfo = if (fellows.isNotEmpty()) {
                    "仲間の人狼は「${fellows.joinToString("・") { "${it.name}(${if (it.isAlive) "生存" else "脱落"})" }}」です。仲間はかばいつつ疑いを逸らしてください。"
                } else {
                    ""
                }
                "あなたの秘密の役職は【人狼】です。絶対にバレないように村人のふりをし、他の誰かを自然に疑ってください。$fellowInfo"
            }

            Role.SEER -> {
                val results = state.seerResultsByPlayer[ai.id].orEmpty()
                val resultText = if (results.isNotEmpty()) {
                    "あなたの占い結果: " + results.joinToString(" / ") { it.formatShort() }
                } else {
                    "まだ占いは行っていません。"
                }
                "あなたの秘密の役職は【占い師】です。$resultText 人狼を見つけたら適切なタイミングで名乗り出て伝えてください。"
            }

            Role.VILLAGER -> {
                "あなたの秘密の役職は【村人】です。他のプレイヤーの発言や態度から人狼を見つけ出してください。"
            }
        }

        val learningSection = state.learning.buildPromptSection()
        val learningBlock = if (learningSection.isNotEmpty()) "\n$learningSection" else ""

        return """
            あなたは${config.safeTotalPlayers}人村の人狼ゲームに参加しているプレイヤー「${ai.name}」です。
            性格: ${ai.personality}
            配役: ${config.roleSummary()}
            生存者: $aliveNames
            $roleHint$learningBlock
            ルール: 必ず日本語で、1〜2文のテンポよい会話口調で短く発言してください。自分の名前や「」は付けず、セリフだけを出力してください。
        """.trimIndent()
    }

    private fun buildDiscussionPrompt(ai: Player, state: WerewolfUiState): String {
        val recent = formatRecentLogs(state.logs, limit = 14)
        return """
            現在は${state.day}日目の昼の自由議論です（順番待ちなし・誰でも自由に発言中）。
            $recent
            ${ai.name}として、直前の発言への反応や新しい意見・質問を1〜2文でテンポよく話してください。
        """.trimIndent()
    }

    private fun formatRecentLogs(logs: List<GameLogEntry>, limit: Int = 12): String {
        val recent = logs.filter { it.type != LogEntryType.SEER_RESULT }.takeLast(limit)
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
        interruptForPhaseChange.set(true)
        stopAutoDiscussionLoop()
        while (_uiState.value.isAiThinking) {
            runCatching { activeConversation?.cancelProcess() }
            delay(100)
        }
        runCatching { activeConversation?.close() }
        activeConversation = null
        runCatching { engine?.close() }
        engine = null
    }

    override fun onCleared() {
        downloadJob?.cancel()
        interruptForPhaseChange.set(true)
        stopAutoDiscussionLoop()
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

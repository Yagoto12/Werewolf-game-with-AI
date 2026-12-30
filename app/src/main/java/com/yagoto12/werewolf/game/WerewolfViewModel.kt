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
import com.yagoto12.werewolf.llm.DeviceRamTier
import com.yagoto12.werewolf.llm.GemmaModelConfig
import com.yagoto12.werewolf.llm.GemmaModelVariant
import com.yagoto12.werewolf.llm.ModelDownloader
import com.yagoto12.werewolf.net.GuestClient
import com.yagoto12.werewolf.net.GuestSyncState
import com.yagoto12.werewolf.net.HostServer
import com.yagoto12.werewolf.net.MultiplayerCodec
import com.yagoto12.werewolf.net.NetworkUtils
import com.yagoto12.werewolf.net.NfcHandshakePayload
import com.yagoto12.werewolf.net.WerewolfHceService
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
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random

data class WerewolfUiState(
    val modelStatus: ModelStatus = ModelStatus.Checking,
    val selectedModel: GemmaModelVariant = GemmaModelVariant.E2B,
    val totalRamBytes: Long = 0L,
    val ramTier: DeviceRamTier = DeviceRamTier.E2B_ONLY,
    val selectedBackend: LlmBackendType = LlmBackendType.GPU,
    val multiplayerMode: MultiplayerMode = MultiplayerMode.SOLO,
    val isHostWaiting: Boolean = false,
    val isGuestConnected: Boolean = false,
    val hostAddressText: String? = null,
    val connectedPartnerName: String? = null,
    val connectionStatusMessage: String? = null,
    val myPlayerName: String = "あなた",
    val config: GameConfig = GameConfig(),
    val customCpuNames: List<String> = WerewolfRoster.DEFAULT_AI_NAMES,
    val phase: GamePhase = GamePhase.START,
    val nightSubPhase: NightSubPhase = NightSubPhase.NONE,
    val day: Int = 1,
    val players: List<Player> = emptyList(),
    val logs: List<GameLogEntry> = emptyList(),
    val seerResultsByPlayer: Map<String, List<SeerResult>> = emptyMap(),
    val isAutoChatEnabled: Boolean = true,
    val isAiThinking: Boolean = false,
    val activeSpeakerName: String? = null,
    val myHasVoted: Boolean = false,
    val winner: Winner? = null,
    val learning: AiLearningSnapshot = AiLearningSnapshot(),
    val mergedMatchLearning: AiLearningSnapshot? = null,
    val isLearning: Boolean = false,
    val latestGameLesson: String? = null,
    val isAnalyzingOnline: Boolean = false,
    val onlineLearnResult: String? = null,
    val errorMessage: String? = null
) {
    val canHostOrSolo: Boolean
        get() = ramTier != DeviceRamTier.GUEST_ONLY

    val isE4BSupported: Boolean
        get() = ramTier == DeviceRamTier.E4B_SUPPORTED

    val isGuest: Boolean
        get() = multiplayerMode == MultiplayerMode.GUEST

    val isHostMultiplayer: Boolean
        get() = multiplayerMode == MultiplayerMode.HOST

    val myPlayerId: String
        get() = if (isGuest) WerewolfRoster.GUEST_PLAYER_ID else WerewolfRoster.HOST_PLAYER_ID

    val myPlayer: Player?
        get() = players.firstOrNull { it.id == myPlayerId }

    // Compatibility alias
    val humanPlayer: Player?
        get() = myPlayer

    val alivePlayers: List<Player>
        get() = players.filter { it.isAlive }

    val mySeerResults: List<SeerResult>
        get() = seerResultsByPlayer[myPlayerId].orEmpty()

    val fellowWerewolves: List<Player>
        get() {
            val me = myPlayer ?: return emptyList()
            if (me.role != Role.WEREWOLF) return emptyList()
            return players.filter { it.role == Role.WEREWOLF && it.id != me.id }
        }

    val effectiveLearning: AiLearningSnapshot
        get() = mergedMatchLearning ?: learning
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

    // Multiplayer networking
    private var hostServer: HostServer? = null
    private var guestClient: GuestClient? = null
    private var guestNameOnHost: String = "ゲスト"
    private var guestLearningOnHost: AiLearningSnapshot = AiLearningSnapshot()
    private val pendingHumanVotes = mutableMapOf<String, String>()
    private var hostHasVoted: Boolean = false
    private var guestHasVoted: Boolean = false
    private var guestVisibleLogs = mutableListOf<GameLogEntry>()
    private var guestNightSubPhase: NightSubPhase = NightSubPhase.NONE
    private var lastGuestStreamPushMs: Long = 0L

    @Volatile
    private var lastSpeakerId: String? = null

    @Volatile
    private var lastSpeechText: String? = null

    @Volatile
    private var fakeSeerWolfId: String? = null

    @Volatile
    private var seerCoPendingToday: Boolean = false

    @Volatile
    private var aiSeerHasClaimed: Boolean = false

    @Volatile
    private var fakeSeerHasClaimed: Boolean = false

    private val aiPrivateStances = mutableMapOf<String, String>()

    private val pendingHumanReply = AtomicBoolean(false)
    private val interruptForHuman = AtomicBoolean(false)
    private val interruptForPhaseChange = AtomicBoolean(false)

    private val _uiState: MutableStateFlow<WerewolfUiState>
    val uiState: StateFlow<WerewolfUiState>

    init {
        val totalRam = GemmaModelConfig.getTotalRamBytes(application)
        val ramTier = GemmaModelConfig.getRamTier(totalRam)
        val savedModel = learningStore.loadSelectedModel()
        val initialModel = when {
            ramTier == DeviceRamTier.GUEST_ONLY -> GemmaModelVariant.E2B
            savedModel == GemmaModelVariant.E4B && ramTier != DeviceRamTier.E4B_SUPPORTED -> GemmaModelVariant.E2B
            else -> savedModel
        }

        _uiState = MutableStateFlow(
            WerewolfUiState(
                modelStatus = if (ramTier == DeviceRamTier.GUEST_ONLY) {
                    ModelStatus.NotDownloaded
                } else {
                    ModelStatus.Checking
                },
                selectedModel = initialModel,
                totalRamBytes = totalRam,
                ramTier = ramTier,
                multiplayerMode = if (ramTier == DeviceRamTier.GUEST_ONLY) {
                    MultiplayerMode.GUEST
                } else {
                    MultiplayerMode.SOLO
                },
                myPlayerName = learningStore.loadMyPlayerName(),
                customCpuNames = learningStore.loadCpuNames(),
                learning = learningStore.load()
            )
        )
        uiState = _uiState.asStateFlow()

        if (ramTier != DeviceRamTier.GUEST_ONLY) {
            checkAndLoadModel()
        }
    }

    // --- Game Config & Names ---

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

    fun updateMyPlayerName(newName: String) {
        val cleaned = newName.trim().take(12).ifEmpty { "あなた" }
        learningStore.saveMyPlayerName(cleaned)
        _uiState.update { it.copy(myPlayerName = cleaned) }
        if (_uiState.value.isHostMultiplayer && _uiState.value.isHostWaiting) {
            refreshHostNfcPayload()
        }
    }

    fun updateCpuName(index: Int, newName: String) {
        val current = _uiState.value.customCpuNames.toMutableList()
        if (index !in current.indices) return
        val cleaned = newName.trim().take(12).ifEmpty { WerewolfRoster.DEFAULT_AI_NAMES[index] }
        current[index] = cleaned
        val resolved = WerewolfRoster.resolveAiNames(current)
        learningStore.saveCpuNames(resolved)
        _uiState.update { it.copy(customCpuNames = resolved) }
    }

    fun resetCpuNames() {
        learningStore.saveCpuNames(WerewolfRoster.DEFAULT_AI_NAMES)
        _uiState.update { it.copy(customCpuNames = WerewolfRoster.DEFAULT_AI_NAMES) }
    }

    fun resetLearning() {
        val cleared = learningStore.clear()
        _uiState.update {
            it.copy(
                learning = cleared,
                mergedMatchLearning = null,
                latestGameLesson = null,
                onlineLearnResult = null
            )
        }
    }

    // --- Mode Selection & NFC/LAN Multiplayer ---

    fun selectSoloMode() {
        if (!_uiState.value.canHostOrSolo) return
        disconnectMultiplayer()
        _uiState.update {
            it.copy(
                multiplayerMode = MultiplayerMode.SOLO,
                connectionStatusMessage = null,
                mergedMatchLearning = null,
                errorMessage = null
            )
        }
    }

    fun startHostMode() {
        if (!_uiState.value.canHostOrSolo) return
        disconnectMultiplayer()
        val server = HostServer(
            onClientConnected = {
                _uiState.update {
                    it.copy(
                        isHostWaiting = false,
                        isGuestConnected = true,
                        connectionStatusMessage = "子機が接続されました！データ交換中..."
                    )
                }
            },
            onMessage = { type, payload -> handleHostIncoming(type, payload) },
            onDisconnected = { reason ->
                _uiState.update {
                    it.copy(
                        isGuestConnected = false,
                        isHostWaiting = false,
                        connectedPartnerName = null,
                        mergedMatchLearning = null,
                        connectionStatusMessage = reason,
                        errorMessage = if (it.phase != GamePhase.START) reason else null
                    )
                }
                WerewolfHceService.currentPayloadJson = null
            }
        )
        hostServer = server
        val port = try {
            server.start()
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    multiplayerMode = MultiplayerMode.SOLO,
                    errorMessage = "親機サーバー起動エラー: ${e.message}"
                )
            }
            return
        }
        val ip = NetworkUtils.getLocalIpv4Address() ?: "127.0.0.1"
        val payload = NfcHandshakePayload(
            ip = ip,
            port = port,
            hostName = _uiState.value.myPlayerName
        )
        WerewolfHceService.currentPayloadJson = payload.toCompactJson()

        _uiState.update {
            it.copy(
                multiplayerMode = MultiplayerMode.HOST,
                isHostWaiting = true,
                isGuestConnected = false,
                hostAddressText = payload.toAddressString(),
                connectedPartnerName = null,
                connectionStatusMessage = "子機のスマホをNFCで背面にタッチしてね！（同じWi-Fiかテザリング接続）",
                errorMessage = null
            )
        }
    }

    private fun refreshHostNfcPayload() {
        val addr = _uiState.value.hostAddressText ?: return
        val parsed = NfcHandshakePayload.parseManualAddress(addr) ?: return
        WerewolfHceService.currentPayloadJson = parsed.copy(hostName = _uiState.value.myPlayerName).toCompactJson()
    }

    fun startGuestMode() {
        disconnectMultiplayer()
        _uiState.update {
            it.copy(
                multiplayerMode = MultiplayerMode.GUEST,
                isHostWaiting = false,
                isGuestConnected = false,
                connectedPartnerName = null,
                mergedMatchLearning = null,
                connectionStatusMessage = "親機のスマホをNFCで背面にタッチしてね！",
                errorMessage = null
            )
        }
    }

    fun onNfcPayloadScanned(payload: NfcHandshakePayload) {
        if (!_uiState.value.isGuest || _uiState.value.isGuestConnected) return
        connectToHost(payload)
    }

    fun connectToHostManual(addressInput: String) {
        val parsed = NfcHandshakePayload.parseManualAddress(addressInput)
        if (parsed == null) {
            _uiState.update { it.copy(errorMessage = "IP:ポート形式（例: 192.168.1.10:45678）で入力してね") }
            return
        }
        connectToHost(parsed)
    }

    private fun connectToHost(payload: NfcHandshakePayload) {
        guestClient?.close()
        _uiState.update {
            it.copy(
                connectionStatusMessage = "${payload.hostName}（${payload.toAddressString()}）に接続中...",
                errorMessage = null
            )
        }
        val client = GuestClient(
            onConnected = {
                val hello = JSONObject().apply {
                    put("guestName", _uiState.value.myPlayerName)
                    put("learning", AiLearningLogic.toJsonString(_uiState.value.learning))
                }
                guestClient?.send("HELLO", hello)
            },
            onMessage = { type, data -> handleGuestIncoming(type, data) },
            onDisconnected = { reason ->
                _uiState.update {
                    it.copy(
                        isGuestConnected = false,
                        connectedPartnerName = null,
                        connectionStatusMessage = reason,
                        phase = if (it.phase != GamePhase.START) GamePhase.START else it.phase,
                        errorMessage = reason
                    )
                }
            }
        )
        guestClient = client
        client.connect(payload.ip, payload.port)
    }

    fun disconnectMultiplayer() {
        WerewolfHceService.currentPayloadJson = null
        runCatching { hostServer?.send("HOST_LEFT") }
        hostServer?.close()
        hostServer = null
        runCatching { guestClient?.send("LEAVE") }
        guestClient?.close()
        guestClient = null
        guestVisibleLogs.clear()
        pendingHumanVotes.clear()
        hostHasVoted = false
        guestHasVoted = false
        _uiState.update {
            it.copy(
                isHostWaiting = false,
                isGuestConnected = false,
                hostAddressText = null,
                connectedPartnerName = null,
                connectionStatusMessage = null
            )
        }
    }

    private fun handleHostIncoming(type: String, payload: JSONObject) {
        when (type) {
            "HELLO" -> {
                guestNameOnHost = payload.optString("guestName").trim().take(12).ifEmpty { "ゲスト" }
                guestLearningOnHost = AiLearningLogic.fromJsonString(payload.optString("learning"))
                val merged = AiLearningLogic.merge(_uiState.value.learning, guestLearningOnHost)

                _uiState.update {
                    it.copy(
                        isGuestConnected = true,
                        connectedPartnerName = guestNameOnHost,
                        mergedMatchLearning = merged,
                        connectionStatusMessage = "「$guestNameOnHost」と接続完了！2人の学習データ（計${merged.totalGames}戦・教訓${merged.lessons.size}件）を統合しました。"
                    )
                }
                hostServer?.send("WELCOME", JSONObject().apply {
                    put("hostName", _uiState.value.myPlayerName)
                    put("mergedLearning", AiLearningLogic.toJsonString(merged))
                })
            }

            "SPEECH" -> {
                val text = payload.optString("text").trim()
                if (text.isNotEmpty()) {
                    receiveHumanSpeechOnHost(WerewolfRoster.GUEST_PLAYER_ID, guestNameOnHost, text)
                }
            }

            "VOTE" -> {
                val targetId = payload.optString("targetId").takeIf { it.isNotBlank() } ?: return
                receiveGuestVoteOnHost(targetId)
            }

            "SEER" -> {
                val targetId = payload.optString("targetId").takeIf { it.isNotBlank() } ?: return
                handleSeerInspectionRequest(WerewolfRoster.GUEST_PLAYER_ID, targetId)
            }

            "ATTACK" -> {
                val targetId = payload.optString("targetId").takeIf { it.isNotBlank() } ?: return
                handleNightAttackRequest(WerewolfRoster.GUEST_PLAYER_ID, targetId)
            }

            "LEAVE" -> {
                _uiState.update {
                    it.copy(
                        isGuestConnected = false,
                        connectedPartnerName = null,
                        mergedMatchLearning = null,
                        connectionStatusMessage = "子機が退出しました。"
                    )
                }
            }
        }
    }

    private fun handleGuestIncoming(type: String, payload: JSONObject) {
        when (type) {
            "WELCOME" -> {
                val hostName = payload.optString("hostName").ifEmpty { "親機" }
                val merged = AiLearningLogic.fromJsonString(payload.optString("mergedLearning"))
                _uiState.update {
                    it.copy(
                        isGuestConnected = true,
                        connectedPartnerName = hostName,
                        mergedMatchLearning = merged,
                        connectionStatusMessage = "「$hostName」に接続完了！2人の学習データ（計${merged.totalGames}戦）で親機が考えます。開始を待ってね！"
                    )
                }
            }

            "STATE" -> {
                val sync = MultiplayerCodec.decodeGuestState(payload)
                _uiState.update { state ->
                    val seerMap = if (sync.guestSeerResults.isNotEmpty()) {
                        mapOf(WerewolfRoster.GUEST_PLAYER_ID to sync.guestSeerResults)
                    } else {
                        emptyMap()
                    }
                    state.copy(
                        config = sync.config,
                        phase = sync.phase,
                        nightSubPhase = sync.nightSubPhase,
                        day = sync.day,
                        players = sync.players,
                        logs = sync.logs,
                        seerResultsByPlayer = seerMap,
                        isAiThinking = sync.isAiThinking,
                        activeSpeakerName = sync.activeSpeakerName,
                        myHasVoted = sync.guestHasVoted,
                        isAutoChatEnabled = sync.isAutoChatEnabled,
                        winner = sync.winner,
                        isLearning = sync.isLearning,
                        latestGameLesson = sync.latestGameLesson,
                        mergedMatchLearning = sync.mergedLearning
                    )
                }
            }

            "LEARNING_SYNC" -> {
                val latest = payload.optString("lesson").takeIf { it.isNotBlank() }
                val winnerName = payload.optString("winner")
                val winner = runCatching { Winner.valueOf(winnerName) }.getOrNull()
                if (winner != null) {
                    val updated = AiLearningLogic.recordMatch(_uiState.value.learning, winner, latest)
                    learningStore.save(updated)
                    _uiState.update { it.copy(learning = updated, latestGameLesson = updated.lastReflection) }
                }
            }

            "HOST_LEFT" -> {
                guestClient?.close()
                guestClient = null
                _uiState.update {
                    it.copy(
                        isGuestConnected = false,
                        connectedPartnerName = null,
                        phase = GamePhase.START,
                        connectionStatusMessage = "親機が接続を終了しました。"
                    )
                }
            }
        }
    }

    private fun pushStateToGuest(force: Boolean = false) {
        if (!_uiState.value.isHostMultiplayer || !_uiState.value.isGuestConnected) return
        val now = System.currentTimeMillis()
        if (!force && now - lastGuestStreamPushMs < 90L) return
        lastGuestStreamPushMs = now

        val s = _uiState.value
        val guestSync = GuestSyncState(
            config = s.config,
            phase = s.phase,
            nightSubPhase = guestNightSubPhase,
            day = s.day,
            players = s.players,
            logs = guestVisibleLogs.toList(),
            guestSeerResults = s.seerResultsByPlayer[WerewolfRoster.GUEST_PLAYER_ID].orEmpty(),
            isAiThinking = s.isAiThinking,
            activeSpeakerName = s.activeSpeakerName,
            guestHasVoted = guestHasVoted,
            isAutoChatEnabled = s.isAutoChatEnabled,
            winner = s.winner,
            isLearning = s.isLearning,
            latestGameLesson = s.latestGameLesson,
            mergedLearning = s.effectiveLearning
        )
        hostServer?.send("STATE", MultiplayerCodec.encodeGuestState(guestSync))
    }

    // --- Online Werewolf Observer Learning ---

    fun openOnlineObserver() {
        if (!_uiState.value.canHostOrSolo) return
        _uiState.update {
            it.copy(
                phase = GamePhase.ONLINE_OBSERVER,
                onlineLearnResult = null,
                errorMessage = null
            )
        }
    }

    fun closeOnlineObserver() {
        _uiState.update { it.copy(phase = GamePhase.START, errorMessage = null) }
    }

    fun analyzeOnlineLog(rawText: String) {
        if (!_uiState.value.canHostOrSolo) return
        val cleanedInput = rawText.trim().take(2400)
        if (cleanedInput.length < 20) {
            _uiState.update { it.copy(errorMessage = "観察するログ・会話テキストをもう少し長めに用意してね。") }
            return
        }
        if (_uiState.value.modelStatus !is ModelStatus.Ready) {
            _uiState.update { it.copy(errorMessage = "先に AI モデル（Gemma）を準備してから観察させてね。") }
            return
        }

        engineScope.launch {
            engineMutex.withLock {
                val currentEngine = engine ?: return@withLock
                _uiState.update {
                    it.copy(isAnalyzingOnline = true, onlineLearnResult = null, errorMessage = null)
                }
                val prompt = """
                    以下は「人狼オンライン」などの人狼ゲームのプレイ様子・ログです。
                    このプレイから見られる特徴・立ち回り・推理のコツ・占い師/人狼の動きを観察し、次回AIが人狼を遊ぶ時に活かせる短い教訓（日本語1〜2文、90文字以内）にまとめてください。
                    ---
                    $cleanedInput
                    ---
                    教訓の本文だけを出力してください。
                """.trimIndent()
                val lesson = try {
                    val raw = runSingleTurnStreaming(
                        targetEngine = currentEngine,
                        systemInstruction = "あなたは人狼の熟練コーチです。観戦したプレイの特徴を抽出し、次回の人狼AIにそのまま教訓として使える1文を出力してください。",
                        userPrompt = prompt,
                        onPartial = {}
                    )
                    raw.trim().ifBlank { AiLearningLogic.buildFallbackOnlineObservation(cleanedInput) }
                } catch (_: Exception) {
                    AiLearningLogic.buildFallbackOnlineObservation(cleanedInput)
                }

                val updated = AiLearningLogic.addOnlineLesson(_uiState.value.learning, lesson)
                learningStore.save(updated)
                _uiState.update {
                    it.copy(
                        learning = updated,
                        isAnalyzingOnline = false,
                        onlineLearnResult = updated.lastReflection
                    )
                }
            }
        }
    }

    // --- Model Management ---

    fun selectModel(variant: GemmaModelVariant) {
        if (!_uiState.value.canHostOrSolo) return
        if (variant == GemmaModelVariant.E4B && !_uiState.value.isE4BSupported) return
        if (_uiState.value.selectedModel == variant &&
            (_uiState.value.modelStatus is ModelStatus.Ready || _uiState.value.modelStatus is ModelStatus.Loading)
        ) {
            return
        }
        cancelDownload()
        learningStore.saveSelectedModel(variant)
        _uiState.update { it.copy(selectedModel = variant, errorMessage = null) }
        checkAndLoadModel()
    }

    fun checkAndLoadModel() {
        if (!_uiState.value.canHostOrSolo) return
        val context = getApplication<Application>()
        val variant = _uiState.value.selectedModel
        if (GemmaModelConfig.isModelAvailable(context, variant)) {
            loadEngine(
                modelPath = GemmaModelConfig.getModelFile(context, variant).absolutePath,
                backendType = _uiState.value.selectedBackend,
                allowCpuFallback = true
            )
        } else {
            engineScope.launch {
                engineMutex.withLock { releaseEngineLocked() }
                _uiState.update { it.copy(modelStatus = ModelStatus.NotDownloaded, errorMessage = null) }
            }
        }
    }

    fun startDownload() {
        if (!_uiState.value.canHostOrSolo) return
        if (downloadJob?.isActive == true) return
        val context = getApplication<Application>()
        val variant = _uiState.value.selectedModel

        downloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    modelStatus = ModelStatus.Downloading(0L, -1L),
                    errorMessage = null
                )
            }
            try {
                ModelDownloader.downloadModel(context, variant) { downloaded, total ->
                    _uiState.update {
                        it.copy(modelStatus = ModelStatus.Downloading(downloaded, total))
                    }
                }
                loadEngine(
                    modelPath = GemmaModelConfig.getModelFile(context, variant).absolutePath,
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
        if (!_uiState.value.canHostOrSolo) return
        if (_uiState.value.selectedBackend == backendType &&
            _uiState.value.modelStatus is ModelStatus.Ready
        ) {
            return
        }
        _uiState.update { it.copy(selectedBackend = backendType) }
        val context = getApplication<Application>()
        val variant = _uiState.value.selectedModel
        if (GemmaModelConfig.isModelAvailable(context, variant)) {
            loadEngine(
                modelPath = GemmaModelConfig.getModelFile(context, variant).absolutePath,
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
        val state = _uiState.value
        if (!state.canHostOrSolo || state.isGuest) return
        if (state.modelStatus !is ModelStatus.Ready) return
        val isTwoPlayer = state.isHostMultiplayer && state.isGuestConnected
        if (state.isHostMultiplayer && !state.isGuestConnected) return

        stopAutoDiscussionLoop()
        guestVisibleLogs.clear()
        pendingHumanVotes.clear()
        hostHasVoted = false
        guestHasVoted = false
        guestNightSubPhase = NightSubPhase.NONE

        val players = WerewolfRoster.createPlayers(
            config = state.config,
            customAiNames = state.customCpuNames,
            includeGuest = isTwoPlayer,
            hostName = state.myPlayerName,
            guestName = guestNameOnHost
        )

        val aiWolves = players.filter { !it.isHuman && it.role == Role.WEREWOLF }
        fakeSeerWolfId = if (state.config.safeSeerCount > 0 && aiWolves.isNotEmpty() && Random.nextFloat() < 0.25f) {
            aiWolves.random(Random).id
        } else {
            null
        }
        seerCoPendingToday = false
        aiSeerHasClaimed = false
        fakeSeerHasClaimed = false
        aiPrivateStances.clear()
        lastSpeakerId = null
        lastSpeechText = null
        pendingHumanReply.set(false)
        interruptForHuman.set(false)
        interruptForPhaseChange.set(false)

        val matchLearning = if (isTwoPlayer) {
            AiLearningLogic.merge(state.learning, guestLearningOnHost)
        } else {
            state.learning
        }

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
                myHasVoted = false,
                winner = null,
                mergedMatchLearning = if (isTwoPlayer) matchLearning else null,
                isLearning = false,
                latestGameLesson = null,
                errorMessage = null
            )
        }
        pushStateToGuest(force = true)
    }

    fun returnToStart() {
        if (_uiState.value.isGuest) {
            disconnectMultiplayer()
            _uiState.update {
                it.copy(
                    phase = GamePhase.START,
                    nightSubPhase = NightSubPhase.NONE,
                    players = emptyList(),
                    logs = emptyList(),
                    seerResultsByPlayer = emptyMap(),
                    myHasVoted = false,
                    winner = null,
                    isLearning = false,
                    errorMessage = null
                )
            }
            return
        }
        interruptForPhaseChange.set(true)
        stopAutoDiscussionLoop()
        runCatching { activeConversation?.cancelProcess() }
        guestVisibleLogs.clear()
        guestNightSubPhase = NightSubPhase.NONE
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
                myHasVoted = false,
                winner = null,
                isLearning = false,
                errorMessage = null
            )
        }
        pushStateToGuest(force = true)
    }

    fun beginDayDiscussion() {
        if (_uiState.value.isGuest) return
        val state = _uiState.value
        val config = state.config
        val modeLabel = if (state.isHostMultiplayer) "（2人＋AI ${config.safeTotalPlayers - 2}人）" else ""
        appendPublicLog(
            type = LogEntryType.SYSTEM,
            text = "${state.day}日目の昼になったよ！$modeLabel（${config.safeTotalPlayers}人村 / ${config.roleSummary()}）\nいつでも割り込んで発言OK！"
        )
        interruptForPhaseChange.set(false)
        guestNightSubPhase = NightSubPhase.NONE
        _uiState.update { it.copy(phase = GamePhase.DAY_DISCUSSION, nightSubPhase = NightSubPhase.NONE) }
        pushStateToGuest(force = true)
        ensureAutoDiscussionLoop()
    }

    fun toggleAutoChat() {
        if (_uiState.value.isGuest) return
        val next = !_uiState.value.isAutoChatEnabled
        _uiState.update { it.copy(isAutoChatEnabled = next) }
        if (next && _uiState.value.phase == GamePhase.DAY_DISCUSSION) {
            ensureAutoDiscussionLoop()
        } else if (!next) {
            runCatching { activeConversation?.cancelProcess() }
        }
        pushStateToGuest(force = true)
    }

    fun sendHumanMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        val state = _uiState.value
        if (state.phase != GamePhase.DAY_DISCUSSION) return
        val me = state.myPlayer ?: return
        if (!me.isAlive) return

        if (state.isGuest) {
            guestClient?.send("SPEECH", JSONObject().apply { put("text", text) })
            return
        }
        receiveHumanSpeechOnHost(me.id, me.name, text)
    }

    private fun receiveHumanSpeechOnHost(speakerId: String, speakerName: String, text: String) {
        val state = _uiState.value
        if (state.phase != GamePhase.DAY_DISCUSSION) return
        val speaker = state.players.firstOrNull { it.id == speakerId } ?: return
        if (!speaker.isAlive) return

        appendPublicLog(
            type = LogEntryType.SPEECH,
            speakerName = speakerName,
            speakerId = speakerId,
            text = text
        )
        lastSpeakerId = speakerId
        lastSpeechText = text
        pendingHumanReply.set(true)
        interruptForHuman.set(true)

        runCatching { activeConversation?.cancelProcess() }
        pushStateToGuest(force = true)
        ensureAutoDiscussionLoop()
    }

    private fun stopAutoDiscussionLoop() {
        autoDiscussionJob?.cancel()
        autoDiscussionJob = null
    }

    private suspend fun interruptibleDelay(totalMs: Long) {
        var remaining = totalMs
        while (remaining > 0L) {
            if (_uiState.value.phase != GamePhase.DAY_DISCUSSION) return
            if (pendingHumanReply.get() || interruptForPhaseChange.get()) return
            val step = minOf(100L, remaining)
            delay(step)
            remaining -= step
        }
    }

    private fun ensureAutoDiscussionLoop() {
        if (autoDiscussionJob?.isActive == true) return
        autoDiscussionJob = viewModelScope.launch {
            var isFirstTurnOfDay = true
            while (isActive) {
                val state = _uiState.value
                if (state.phase != GamePhase.DAY_DISCUSSION) break

                val humanJustSpoke = pendingHumanReply.get()
                val shouldSpeak = state.isAutoChatEnabled || humanJustSpoke
                if (!shouldSpeak) {
                    delay(200)
                    continue
                }

                val aliveAis = state.players.filter { !it.isHuman && it.isAlive }
                if (aliveAis.isEmpty()) {
                    delay(300)
                    continue
                }

                val aiSeer = aliveAis.firstOrNull { it.role == Role.SEER }
                val needsMandatorySeerCo = state.day >= 2 && aiSeer != null && !aiSeerHasClaimed
                val isMandatorySeerCoTurn = needsMandatorySeerCo

                val speaker = when {
                    needsMandatorySeerCo -> aiSeer
                    seerCoPendingToday && state.day >= 2 -> {
                        seerCoPendingToday = false
                        aliveAis.firstOrNull { it.id == fakeSeerWolfId && !fakeSeerHasClaimed }
                            ?: WerewolfRoster.pickNextSpeaker(aliveAis, lastSpeakerId, lastSpeechText)
                    }
                    else -> {
                        WerewolfRoster.pickNextSpeaker(
                            aliveAis = aliveAis,
                            lastSpeakerId = lastSpeakerId,
                            recentText = lastSpeechText
                        )
                    }
                } ?: break

                val pacing = WerewolfRoster.computeNextSpeechPacing(
                    recentText = lastSpeechText,
                    nextSpeaker = speaker
                )

                if (!isFirstTurnOfDay && !humanJustSpoke) {
                    interruptibleDelay(pacing.delayMs)
                    if (_uiState.value.phase != GamePhase.DAY_DISCUSSION) break
                    if (pendingHumanReply.get()) continue
                } else if (humanJustSpoke) {
                    val reactDelay = if (pacing.isQuickInterjection) 350L else Random.nextLong(700L, 1300L)
                    delay(reactDelay)
                    if (_uiState.value.phase != GamePhase.DAY_DISCUSSION) break
                }

                isFirstTurnOfDay = false
                pendingHumanReply.set(false)
                interruptForHuman.set(false)

                executeSingleAiSpeech(
                    ai = speaker,
                    isQuickInterjection = pacing.isQuickInterjection || isMandatorySeerCoTurn,
                    isMandatorySeerCoTurn = isMandatorySeerCoTurn
                )
            }
        }
    }

    private suspend fun executeSingleAiSpeech(
        ai: Player,
        isQuickInterjection: Boolean,
        isMandatorySeerCoTurn: Boolean = false
    ) {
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
                val placeholder = GameLogEntry(
                    id = speechId,
                    type = LogEntryType.SPEECH,
                    speakerName = ai.name,
                    speakerId = ai.id,
                    text = "",
                    isStreaming = true
                )
                guestVisibleLogs.add(placeholder)
                _uiState.update { s -> s.copy(logs = s.logs + placeholder) }
                pushStateToGuest(force = true)

                var generated = ""
                var wasInterrupted = false
                try {
                    val systemPrompt = buildAiSystemPrompt(ai, _uiState.value)
                    val userPrompt = buildDiscussionPrompt(
                        ai = ai,
                        state = _uiState.value,
                        isQuickInterjection = isQuickInterjection,
                        isMandatorySeerCoTurn = isMandatorySeerCoTurn
                    )
                    generated = runSingleTurnStreaming(
                        targetEngine = currentEngine,
                        systemInstruction = systemPrompt,
                        userPrompt = userPrompt,
                        temperature = ai.thinkingProfile.temperature
                    ) { partial ->
                        updatePublicLogEntry(speechId, partial, isStreaming = true)
                        pushStateToGuest(force = false)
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
                    if (cleaned.isEmpty() && interruptedNow && !isMandatorySeerCoTurn) {
                        guestVisibleLogs.removeAll { it.id == speechId }
                        _uiState.update { s ->
                            s.copy(
                                logs = s.logs.filterNot { it.id == speechId },
                                isAiThinking = false,
                                activeSpeakerName = null
                            )
                        }
                    } else {
                        val baseText = when {
                            cleaned.isEmpty() -> "うーん、まだわかんないな〜。"
                            interruptedNow -> "$cleaned…"
                            else -> cleaned
                        }
                        val finalText = if (isMandatorySeerCoTurn && ai.role == Role.SEER) {
                            val latestResult = _uiState.value.seerResultsByPlayer[ai.id]?.lastOrNull()
                            aiSeerHasClaimed = true
                            WerewolfRoster.ensureSeerCoSpeech(baseText, latestResult)
                        } else {
                            if (ai.id == fakeSeerWolfId &&
                                (baseText.contains("占い師") || baseText.contains("占いCO") || baseText.contains("占った"))
                            ) {
                                fakeSeerHasClaimed = true
                            }
                            baseText
                        }
                        updatePublicLogEntry(speechId, finalText, isStreaming = false)
                        _uiState.update { s ->
                            s.copy(isAiThinking = false, activeSpeakerName = null)
                        }
                        updateAiPrivateStance(ai, finalText, _uiState.value)
                        if (!interruptedNow && finalText.isNotEmpty()) {
                            lastSpeakerId = ai.id
                            lastSpeechText = finalText
                        }
                    }
                    pushStateToGuest(force = true)
                }
            }
        }.join()
    }

    private fun updateAiPrivateStance(ai: Player, speech: String, state: WerewolfUiState) {
        val mentionedOthers = state.alivePlayers
            .filter { it.id != ai.id && speech.contains(it.name) }
            .joinToString("・") { it.name }
        val summary = if (mentionedOthers.isNotEmpty()) {
            "前回は「$mentionedOthers」に言及して『${speech.take(45)}』と発言した"
        } else {
            "前回は『${speech.take(45)}』と発言した"
        }
        aiPrivateStances[ai.id] = summary
    }

    private fun updatePublicLogEntry(id: Long, text: String, isStreaming: Boolean) {
        val gIdx = guestVisibleLogs.indexOfFirst { it.id == id }
        if (gIdx >= 0) {
            guestVisibleLogs[gIdx] = guestVisibleLogs[gIdx].copy(text = text, isStreaming = isStreaming)
        }
        _uiState.update { s ->
            s.copy(
                logs = s.logs.map { entry ->
                    if (entry.id == id) entry.copy(text = text, isStreaming = isStreaming) else entry
                }
            )
        }
    }

    fun moveToVoting() {
        val state = _uiState.value
        if (state.isGuest || state.phase != GamePhase.DAY_DISCUSSION) return

        interruptForPhaseChange.set(true)
        stopAutoDiscussionLoop()
        runCatching { activeConversation?.cancelProcess() }

        pendingHumanVotes.clear()
        hostHasVoted = false
        guestHasVoted = false
        guestNightSubPhase = NightSubPhase.NONE

        appendPublicLog(
            type = LogEntryType.SYSTEM,
            text = "議論終了！追放するプレイヤーに投票してね。"
        )
        _uiState.update {
            it.copy(
                phase = GamePhase.DAY_VOTE,
                nightSubPhase = NightSubPhase.NONE,
                myHasVoted = false
            )
        }
        pushStateToGuest(force = true)

        // If no living humans remain, resolve immediately with AI votes
        val aliveHumans = state.players.filter { it.isHuman && it.isAlive }
        if (aliveHumans.isEmpty()) {
            engineScope.launch {
                engineMutex.withLock { resolveVotesAndAdvanceLocked() }
            }
        }
    }

    fun submitVote(targetId: String) {
        val state = _uiState.value
        if (state.phase != GamePhase.DAY_VOTE) return
        val me = state.myPlayer ?: return
        if (!me.isAlive || state.myHasVoted) return

        if (state.isGuest) {
            _uiState.update { it.copy(myHasVoted = true) }
            guestClient?.send("VOTE", JSONObject().apply { put("targetId", targetId) })
            return
        }

        pendingHumanVotes[WerewolfRoster.HOST_PLAYER_ID] = targetId
        hostHasVoted = true
        _uiState.update { it.copy(myHasVoted = true) }
        checkAndResolveVotes()
    }

    private fun receiveGuestVoteOnHost(targetId: String) {
        val state = _uiState.value
        if (state.phase != GamePhase.DAY_VOTE) return
        val guest = state.players.firstOrNull { it.id == WerewolfRoster.GUEST_PLAYER_ID } ?: return
        if (!guest.isAlive || guestHasVoted) return

        pendingHumanVotes[WerewolfRoster.GUEST_PLAYER_ID] = targetId
        guestHasVoted = true
        pushStateToGuest(force = true)
        checkAndResolveVotes()
    }

    private fun checkAndResolveVotes() {
        val state = _uiState.value
        val aliveHumans = state.players.filter { it.isHuman && it.isAlive }
        val allVoted = aliveHumans.all { pendingHumanVotes.containsKey(it.id) }
        if (allVoted) {
            engineScope.launch {
                engineMutex.withLock { resolveVotesAndAdvanceLocked() }
            }
        } else {
            _uiState.update { it.copy(activeSpeakerName = "相方の投票待ち...") }
            pushStateToGuest(force = true)
        }
    }

    private suspend fun resolveVotesAndAdvanceLocked() {
        val currentEngine = engine ?: return
        val state = _uiState.value
        if (state.phase != GamePhase.DAY_VOTE) return

        _uiState.update { it.copy(isAiThinking = true, activeSpeakerName = "投票集計中", errorMessage = null) }
        pushStateToGuest(force = true)

        try {
            val votes = mutableMapOf<String, String>()
            votes.putAll(pendingHumanVotes)

            val alivePlayers = state.alivePlayers
            val aliveAis = alivePlayers.filter { !it.isHuman }
            for (ai in aliveAis) {
                _uiState.update { it.copy(activeSpeakerName = "${ai.name} が投票中") }
                pushStateToGuest(force = false)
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
            appendPublicLog(type = LogEntryType.VOTE, text = "【投票結果】\n$voteSummary")

            val counts = votes.values.groupingBy { it }.eachCount()
            val maxVotes = counts.values.maxOrNull() ?: 0
            val topIds = counts.filterValues { it == maxVotes }.keys.toList()
            val executedId = topIds.random(Random)
            val executedPlayer = state.players.first { it.id == executedId }

            val updatedPlayers = state.players.map {
                if (it.id == executedId) it.copy(isAlive = false) else it
            }

            appendPublicLog(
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
            pushStateToGuest(force = true)
        }
    }

    private suspend fun enterNightPhaseLocked(
        currentEngine: Engine,
        updatedPlayers: List<Player>,
        day: Int
    ) {
        _uiState.update {
            it.copy(
                players = updatedPlayers,
                phase = GamePhase.NIGHT_ACTION,
                nightSubPhase = NightSubPhase.AI_PROCESSING
            )
        }
        guestNightSubPhase = NightSubPhase.AI_PROCESSING
        appendPublicLog(type = LogEntryType.SYSTEM, text = "${day}日目の夜になりました。")
        pushStateToGuest(force = true)

        // Step 1: Resolve living Seer (human first, otherwise AI)
        val livingHumanSeer = updatedPlayers.firstOrNull { it.isHuman && it.isAlive && it.role == Role.SEER }
        if (livingHumanSeer != null) {
            if (livingHumanSeer.id == WerewolfRoster.HOST_PLAYER_ID) {
                _uiState.update { it.copy(nightSubPhase = NightSubPhase.HUMAN_SEER) }
                guestNightSubPhase = NightSubPhase.WAITING_PARTNER
            } else {
                _uiState.update { it.copy(nightSubPhase = NightSubPhase.WAITING_PARTNER) }
                guestNightSubPhase = NightSubPhase.HUMAN_SEER
            }
            pushStateToGuest(force = true)
            return
        }

        performAiSeerIfAliveLocked(currentEngine)
        proceedToNightWerewolfStepLocked(currentEngine)
    }

    private suspend fun proceedToNightWerewolfStepLocked(currentEngine: Engine) {
        val state = _uiState.value
        val livingHumanWolves = state.players.filter { it.isHuman && it.isAlive && it.role == Role.WEREWOLF }
        if (livingHumanWolves.isNotEmpty()) {
            // Host takes priority if both humans are wolves
            val actor = livingHumanWolves.firstOrNull { it.id == WerewolfRoster.HOST_PLAYER_ID }
                ?: livingHumanWolves.first()
            if (actor.id == WerewolfRoster.HOST_PLAYER_ID) {
                _uiState.update { it.copy(nightSubPhase = NightSubPhase.HUMAN_WEREWOLF) }
                guestNightSubPhase = NightSubPhase.WAITING_PARTNER
            } else {
                _uiState.update { it.copy(nightSubPhase = NightSubPhase.WAITING_PARTNER) }
                guestNightSubPhase = NightSubPhase.HUMAN_WEREWOLF
            }
            pushStateToGuest(force = true)
        } else {
            performNightAttackLocked(currentEngine, humanTargetId = null)
        }
    }

    fun submitSeerInspection(targetId: String) {
        val state = _uiState.value
        if (state.phase != GamePhase.NIGHT_ACTION || state.nightSubPhase != NightSubPhase.HUMAN_SEER) return
        if (state.isGuest) {
            _uiState.update { it.copy(nightSubPhase = NightSubPhase.AI_PROCESSING) }
            guestClient?.send("SEER", JSONObject().apply { put("targetId", targetId) })
            return
        }
        handleSeerInspectionRequest(WerewolfRoster.HOST_PLAYER_ID, targetId)
    }

    private fun handleSeerInspectionRequest(actorId: String, targetId: String) {
        engineScope.launch {
            engineMutex.withLock {
                val currentEngine = engine ?: return@withLock
                val state = _uiState.value
                if (state.phase != GamePhase.NIGHT_ACTION) return@withLock
                val seer = state.players.firstOrNull { it.id == actorId && it.isAlive && it.role == Role.SEER }
                    ?: return@withLock
                val target = state.alivePlayers.firstOrNull { it.id == targetId && it.id != seer.id }
                    ?: return@withLock

                val result = SeerResult(
                    day = state.day,
                    targetId = target.id,
                    targetName = target.name,
                    isWerewolf = target.role == Role.WEREWOLF
                )
                recordSeerResult(seer.id, result)

                val seerLog = GameLogEntry(
                    id = logIdGen.getAndIncrement(),
                    type = LogEntryType.SEER_RESULT,
                    text = "【占い結果（あなただけに見えています）】\n${target.name} は【${if (result.isWerewolf) "人狼" else "人間"}】でした。"
                )
                if (actorId == WerewolfRoster.HOST_PLAYER_ID) {
                    _uiState.update { it.copy(logs = it.logs + seerLog) }
                } else {
                    guestVisibleLogs.add(seerLog)
                }

                _uiState.update {
                    it.copy(
                        nightSubPhase = NightSubPhase.AI_PROCESSING,
                        isAiThinking = true,
                        activeSpeakerName = "夜が更けています..."
                    )
                }
                guestNightSubPhase = NightSubPhase.AI_PROCESSING
                pushStateToGuest(force = true)

                try {
                    proceedToNightWerewolfStepLocked(currentEngine)
                } finally {
                    _uiState.update { it.copy(isAiThinking = false, activeSpeakerName = null) }
                    pushStateToGuest(force = true)
                }
            }
        }
    }

    fun submitNightAttack(targetId: String) {
        val state = _uiState.value
        if (state.phase != GamePhase.NIGHT_ACTION || state.nightSubPhase != NightSubPhase.HUMAN_WEREWOLF) return
        if (state.isGuest) {
            _uiState.update { it.copy(nightSubPhase = NightSubPhase.AI_PROCESSING) }
            guestClient?.send("ATTACK", JSONObject().apply { put("targetId", targetId) })
            return
        }
        handleNightAttackRequest(WerewolfRoster.HOST_PLAYER_ID, targetId)
    }

    private fun handleNightAttackRequest(actorId: String, targetId: String) {
        engineScope.launch {
            engineMutex.withLock {
                val currentEngine = engine ?: return@withLock
                val state = _uiState.value
                if (state.phase != GamePhase.NIGHT_ACTION) return@withLock
                val wolf = state.players.firstOrNull { it.id == actorId && it.isAlive && it.role == Role.WEREWOLF }
                    ?: return@withLock
                if (wolf.id == WerewolfRoster.HOST_PLAYER_ID && state.nightSubPhase != NightSubPhase.HUMAN_WEREWOLF) {
                    return@withLock
                }
                if (wolf.id == WerewolfRoster.GUEST_PLAYER_ID && guestNightSubPhase != NightSubPhase.HUMAN_WEREWOLF) {
                    return@withLock
                }

                _uiState.update {
                    it.copy(
                        nightSubPhase = NightSubPhase.AI_PROCESSING,
                        isAiThinking = true,
                        errorMessage = null
                    )
                }
                guestNightSubPhase = NightSubPhase.AI_PROCESSING
                pushStateToGuest(force = true)
                try {
                    performNightAttackLocked(currentEngine, humanTargetId = targetId)
                } finally {
                    _uiState.update { it.copy(isAiThinking = false, activeSpeakerName = null) }
                    pushStateToGuest(force = true)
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

        appendPublicLog(
            type = LogEntryType.ELIMINATION,
            text = "朝になりました。昨夜、${targetPlayer.name} が人狼に襲撃されました。"
        )

        val winner = WerewolfRoster.checkWinner(updatedPlayers)
        if (winner != null) {
            finishGameLocked(currentEngine, updatedPlayers, winner, state.day)
        } else {
            lastSpeakerId = null
            lastSpeechText = null
            seerCoPendingToday = nextDay >= 2 && state.config.safeSeerCount > 0
            interruptForPhaseChange.set(false)
            guestNightSubPhase = NightSubPhase.NONE
            _uiState.update {
                it.copy(
                    players = updatedPlayers,
                    day = nextDay,
                    phase = GamePhase.DAY_DISCUSSION,
                    nightSubPhase = NightSubPhase.NONE
                )
            }
            appendPublicLog(
                type = LogEntryType.SYSTEM,
                text = "${nextDay}日目の昼になったよ！議論を続けよう。"
            )
            pushStateToGuest(force = true)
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
        guestNightSubPhase = NightSubPhase.NONE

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
        pushStateToGuest(force = true)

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

        val updatedMyLearning = AiLearningLogic.recordMatch(
            current = _uiState.value.learning,
            winner = winner,
            rawLesson = learnedText
        )
        learningStore.save(updatedMyLearning)

        val updatedMerged = if (_uiState.value.isHostMultiplayer && _uiState.value.isGuestConnected) {
            val updatedGuest = AiLearningLogic.recordMatch(guestLearningOnHost, winner, learnedText)
            guestLearningOnHost = updatedGuest
            hostServer?.send("LEARNING_SYNC", JSONObject().apply {
                put("winner", winner.name)
                put("lesson", learnedText)
            })
            AiLearningLogic.merge(updatedMyLearning, updatedGuest)
        } else {
            null
        }

        _uiState.update {
            it.copy(
                learning = updatedMyLearning,
                mergedMatchLearning = updatedMerged,
                isLearning = false,
                latestGameLesson = updatedMyLearning.lastReflection
            )
        }
        pushStateToGuest(force = true)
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
                今は夜だよ。人狼として今夜襲撃する村人陣営を1人選んで。
                候補: $candidateNames
                選んだ相手の名前だけを1行で答えて。
            """.trimIndent()

            AiActionType.SEER -> """
                今は夜だよ。占い師として今夜占いたい相手を1人選んで。
                候補: $candidateNames
                ${formatRecentLogs(state.logs)}
                選んだ相手の名前だけを1行で答えて。
            """.trimIndent()

            AiActionType.VOTE -> """
                議論が終わったよ。追放したいプレイヤーを1人選んで投票して。
                あなたの投票基準: ${ai.thinkingProfile.votingTendency}
                候補: $candidateNames
                ${formatRecentLogs(state.logs)}
                選んだ相手の名前だけを1行で答えて。
            """.trimIndent()
        }

        return try {
            val reply = runSingleTurnStreaming(
                targetEngine = targetEngine,
                systemInstruction = systemPrompt,
                userPrompt = prompt,
                temperature = ai.thinkingProfile.temperature,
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
        temperature: Double = 0.85,
        onPartial: (String) -> Unit
    ): String {
        val conv = targetEngine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(systemInstruction),
                samplerConfig = SamplerConfig(
                    topK = 40,
                    topP = 0.95,
                    temperature = temperature.coerceIn(0.4, 1.1)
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
        val profile = ai.thinkingProfile
        val roleHint = when (ai.role) {
            Role.WEREWOLF -> {
                val fellows = state.players.filter { it.role == Role.WEREWOLF && it.id != ai.id }
                val fellowInfo = if (fellows.isNotEmpty()) {
                    "仲間の人狼は「${fellows.joinToString("・") { "${it.name}(${if (it.isAlive) "生存" else "脱落"})" }}」だよ。仲間はかばいつつ疑いを逸らしてね。"
                } else {
                    ""
                }
                val bluffHint = if (ai.id == fakeSeerWolfId && state.day >= 2 && !fakeSeerHasClaimed) {
                    "【今回の秘密作戦】あなたは2日目以降の朝に「実は自分が占い師だよ！」と嘘をついて（騙り）、他の誰かを人間か人狼だと偽の占い結果を自然に言ってみてね。"
                } else {
                    ""
                }
                "あなたの秘密の役職は【人狼】だよ。絶対にバレないように村人のふりをして、他の誰かを自然に疑ってね。$fellowInfo $bluffHint".trim()
            }

            Role.SEER -> {
                val results = state.seerResultsByPlayer[ai.id].orEmpty()
                val resultText = if (results.isNotEmpty()) {
                    "あなたの占い結果: " + results.joinToString(" / ") { it.formatShort() }
                } else {
                    "まだ占いはしていないよ。"
                }
                val day2Hint = if (state.day >= 2 && results.isNotEmpty()) {
                    if (!aiSeerHasClaimed) {
                        "【必須行動】今は${state.day}日目の朝だよ！必ず自分が「占い師」だと名乗り出て（COして）、最新の占い結果をみんなにハッキリ伝えてね。"
                    } else {
                        "あなたは既に占い師として名乗り出ているよ。占った結果を踏まえて村をリードしてね。"
                    }
                } else {
                    ""
                }
                "あなたの秘密の役職は【占い師】だよ。$resultText $day2Hint".trim()
            }

            Role.VILLAGER -> {
                "あなたの秘密の役職は【村人】だよ。みんなの発言や矛盾から人狼を見つけ出そう。"
            }
        }

        val myStance = aiPrivateStances[ai.id]?.let { "\nあなたのこれまでの立場・記憶: $it" }.orEmpty()
        val learningSection = state.effectiveLearning.buildPromptSection()
        val learningBlock = if (learningSection.isNotEmpty()) "\n$learningSection" else ""

        return """
            あなたは${config.safeTotalPlayers}人村の人狼ゲームを友達同士で遊んでいる「${ai.name}」だよ。
            あなたは他のAIとは全く別の個人であり、独自の思考回路を持っているよ。
            性格: ${ai.personality}
            思考回路（考え方のクセ）: ${profile.thinkingStyle}
            口癖・話し方: ${profile.speechHabits}
            配役: ${config.roleSummary()}
            生存者: $aliveNames
            $roleHint$myStance$learningBlock
            絶対ルール:
            ・他の人の言い回しや結論をそのままオウム返しせず、必ず「${ai.name}」ならではの思考回路と口癖で自分の意見を出して。
            ・敬語（〜です、〜ます）は使わず、カジュアルなタメ口で話して。
            ・1〜2文で短くテンポよく発言して。自分の名前や「」は付けず、セリフだけを出力して。
        """.trimIndent()
    }

    private fun buildDiscussionPrompt(
        ai: Player,
        state: WerewolfUiState,
        isQuickInterjection: Boolean,
        isMandatorySeerCoTurn: Boolean = false
    ): String {
        val recent = formatRecentLogs(state.logs, limit = 14)
        val actionHint = when {
            isMandatorySeerCoTurn && ai.role == Role.SEER -> {
                val latest = state.seerResultsByPlayer[ai.id]?.lastOrNull()
                val resultDesc = latest?.formatShort() ?: "占い結果"
                "今は${state.day}日目の朝！真っ先に「占い師」であることを名乗り出て（CO）、$resultDesc をみんなに伝えて！"
            }
            isQuickInterjection -> {
                "直前の発言にすぐツッコミや反応を入れたくなったタイミング！${ai.name}らしい口癖で勢いよく返して。"
            }
            else -> {
                "直前の流れを踏まえて、${ai.name}ならではの思考回路で意見や疑問をカジュアルに1〜2文話して。"
            }
        }
        return """
            今は${state.day}日目の昼の自由議論中だよ。
            $recent
            ${ai.name}として発言して。$actionHint
        """.trimIndent()
    }

    private fun formatRecentLogs(logs: List<GameLogEntry>, limit: Int = 12): String {
        val recent = logs.filter { it.type != LogEntryType.SEER_RESULT }.takeLast(limit)
        if (recent.isEmpty()) return "これまでの発言: まだないよ。"
        val lines = recent.joinToString("\n") { entry ->
            if (entry.speakerName != null) {
                "${entry.speakerName}: ${entry.text}"
            } else {
                "[進行] ${entry.text}"
            }
        }
        return "これまでの流れ:\n$lines"
    }

    private fun appendPublicLog(
        type: LogEntryType,
        text: String,
        speakerName: String? = null,
        speakerId: String? = null
    ) {
        val entry = GameLogEntry(
            id = logIdGen.getAndIncrement(),
            type = type,
            speakerName = speakerName,
            speakerId = speakerId,
            text = text
        )
        guestVisibleLogs.add(entry)
        _uiState.update { state -> state.copy(logs = state.logs + entry) }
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
        disconnectMultiplayer()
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

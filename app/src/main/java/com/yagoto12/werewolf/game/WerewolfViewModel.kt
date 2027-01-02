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
import com.google.ai.edge.litertlm.NoRepeatNgramConfig
import com.google.ai.edge.litertlm.RepetitionPenaltyConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.yagoto12.werewolf.llm.DeviceRamTier
import com.yagoto12.werewolf.llm.GemmaModelConfig
import com.yagoto12.werewolf.llm.GemmaModelVariant
import com.yagoto12.werewolf.llm.ModelDownloader
import com.yagoto12.werewolf.net.GuestClient
import com.yagoto12.werewolf.net.GuestSyncState
import com.yagoto12.werewolf.net.GuestTransport
import com.yagoto12.werewolf.net.HostServer
import com.yagoto12.werewolf.net.HostTransport
import com.yagoto12.werewolf.net.MultiplayerCodec
import com.yagoto12.werewolf.net.NearbyGuestTransport
import com.yagoto12.werewolf.net.NearbyHostTransport
import com.yagoto12.werewolf.net.NearbyPeer
import com.yagoto12.werewolf.net.NetworkUtils
import com.yagoto12.werewolf.net.NfcHandshakePayload
import com.yagoto12.werewolf.net.OnlineLobbyEvaluation
import com.yagoto12.werewolf.net.OnlineMqttMatchmaker
import com.yagoto12.werewolf.net.WerewolfHceService
import com.yagoto12.werewolf.ui.chat.LlmBackendType
import com.yagoto12.werewolf.ui.chat.ModelStatus
import kotlinx.coroutines.CompletableDeferred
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
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random

data class WerewolfUiState(
    val modelStatus: ModelStatus = ModelStatus.Checking,
    val selectedModel: GemmaModelVariant = GemmaModelVariant.E2B,
    val totalRamBytes: Long = 0L,
    val ramTier: DeviceRamTier = DeviceRamTier.E2B_ONLY,
    val supportsGuestCoCompute: Boolean = false,
    val isGuestGemma31bEnabled: Boolean = true,
    val activeCoComputeWorkers: Int = 0,
    val sendingAiNames: Set<String> = emptySet(),
    val selectedBackend: LlmBackendType = LlmBackendType.GPU,
    val multiplayerMode: MultiplayerMode = MultiplayerMode.SOLO,
    val connectionTransportMode: ConnectionTransportMode = ConnectionTransportMode.WIFI_LAN,
    val isSpectatorMode: Boolean = false,
    val isHostWaiting: Boolean = false,
    val isGuestConnected: Boolean = false,
    val isOnlineMatchmaking: Boolean = false,
    val isOnlineMatchSession: Boolean = false,
    val onlineLobbyCount: Int = 0,
    val onlineLobbyHasHost: Boolean = false,
    val onlineLobbyRemainingSeconds: Int = 0,
    val onlineLobbyMemberNames: List<String> = emptyList(),
    val hostAddressText: String? = null,
    val connectedPartnerName: String? = null,
    val connectedGuestNames: List<String> = emptyList(),
    val nearbyPeers: List<NearbyPeer> = emptyList(),
    val nearbyNeedsPermission: Boolean = false,
    val myPlayerIdOnDevice: String = WerewolfRoster.HOST_PLAYER_ID,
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
    val psychicResultsByPlayer: Map<String, List<PsychicResult>> = emptyMap(),
    val guardResultsByPlayer: Map<String, List<GuardResult>> = emptyMap(),
    val nightChatChannel: NightChatChannel? = null,
    val nightChatMessages: List<NightChatMessage> = emptyList(),
    val nightTimerSeconds: Int = 0,
    val nightExtensionUsed: Boolean = false,
    val nightSelectedTargetId: String? = null,
    val nightCanSelectTarget: Boolean = false,
    val nightVibrateTrigger: Int = 0,
    val isAutoChatEnabled: Boolean = true,
    val isAiThinking: Boolean = false,
    val activeSpeakerName: String? = null,
    val myHasVoted: Boolean = false,
    val winner: Winner? = null,
    val learning: AiLearningSnapshot = AiLearningSnapshot(),
    val mergedMatchLearning: AiLearningSnapshot? = null,
    val isLearning: Boolean = false,
    val latestGameLesson: String? = null,
    val latestGameTone: String? = null,
    val isAnalyzingOnline: Boolean = false,
    val onlineLearnResult: String? = null,
    val errorMessage: String? = null
) {
    val canHostOrSolo: Boolean
        get() = ramTier != DeviceRamTier.GUEST_ONLY

    val canLoadGemma: Boolean
        get() = canHostOrSolo || supportsGuestCoCompute

    val isE4BSupported: Boolean
        get() = ramTier == DeviceRamTier.E4B_SUPPORTED

    val isGuest: Boolean
        get() = multiplayerMode == MultiplayerMode.GUEST

    val isHostMultiplayer: Boolean
        get() = multiplayerMode == MultiplayerMode.HOST

    val connectedHumanCount: Int
        get() = when (multiplayerMode) {
            MultiplayerMode.SOLO -> 1
            MultiplayerMode.HOST -> 1 + connectedGuestNames.size
            MultiplayerMode.GUEST -> players.count { it.isHuman }.coerceAtLeast(if (isGuestConnected) 2 else 1)
            MultiplayerMode.ONLINE_MATCH -> onlineLobbyCount.coerceAtLeast(1)
        }

    val myPlayerId: String
        get() = if (isGuest) myPlayerIdOnDevice else WerewolfRoster.HOST_PLAYER_ID

    val myPlayer: Player?
        get() = players.firstOrNull { it.id == myPlayerId }

    // Compatibility alias
    val humanPlayer: Player?
        get() = myPlayer

    val alivePlayers: List<Player>
        get() = players.filter { it.isAlive }

    val mySeerResults: List<SeerResult>
        get() = seerResultsByPlayer[myPlayerId].orEmpty()

    val myPsychicResults: List<PsychicResult>
        get() = psychicResultsByPlayer[myPlayerId].orEmpty()

    val myGuardResults: List<GuardResult>
        get() = guardResultsByPlayer[myPlayerId].orEmpty()

    val gameHostPlayerId: String
        get() = if (config.hostMode == GameHostMode.FIRST_AI) {
            WerewolfRoster.FIRST_AI_ID
        } else {
            WerewolfRoster.HOST_PLAYER_ID
        }

    val gameHostName: String
        get() = players.firstOrNull { it.id == gameHostPlayerId }?.name
            ?: if (config.hostMode == GameHostMode.FIRST_AI) {
                customCpuNames.firstOrNull() ?: "アリス"
            } else {
                myPlayerName
            }

    val fellowWerewolves: List<Player>
        get() {
            val me = myPlayer ?: return emptyList()
            if (me.role != Role.WEREWOLF) return emptyList()
            return players.filter { it.role == Role.WEREWOLF && it.id != me.id }
        }

    val fellowLovers: List<Player>
        get() {
            val me = myPlayer ?: return emptyList()
            if (me.role != Role.LOVER) return emptyList()
            return players.filter { it.role == Role.LOVER && it.id != me.id }
        }

    val fellowFreemasons: List<Player>
        get() {
            val me = myPlayer ?: return emptyList()
            if (me.role != Role.FREEMASON) return emptyList()
            return players.filter { it.role == Role.FREEMASON && it.id != me.id }
        }

    val isSpectator: Boolean
        get() = isSpectatorMode ||
            myPlayerId.startsWith(WerewolfRoster.SPECTATOR_ID_PREFIX) ||
            (phase != GamePhase.START && phase != GamePhase.ONLINE_OBSERVER && myPlayer == null)

    val isNightChatReadOnly: Boolean
        get() = isSpectator || (myPlayer?.role == Role.LISTENING_MADMAN && nightChatChannel == NightChatChannel.WEREWOLF)

    val startsFromFirstNight: Boolean
        get() = WerewolfRoster.shouldStartFromFirstNight(multiplayerMode, isOnlineMatchSession)

    val isFirstNightNoKill: Boolean
        get() = WerewolfRoster.isFirstNightNoKill(day, multiplayerMode, isOnlineMatchSession)

    val allSeerResults: List<SeerResult>
        get() = seerResultsByPlayer.values.flatten().sortedBy { it.day }

    val allPsychicResults: List<PsychicResult>
        get() = psychicResultsByPlayer.values.flatten().sortedBy { it.day }

    val allGuardResults: List<GuardResult>
        get() = guardResultsByPlayer.values.flatten().sortedBy { it.day }

    val effectiveLearning: AiLearningSnapshot
        get() = mergedMatchLearning ?: learning
}

class WerewolfViewModel(application: Application) : AndroidViewModel(application) {

    private data class ConnectedGuest(
        val connectionId: String,
        val playerId: String,
        var name: String,
        var learning: AiLearningSnapshot,
        var hasVoted: Boolean = false,
        var nightSubPhase: NightSubPhase = NightSubPhase.NONE,
        var workerReady: Boolean = false,
        var workerBusy: Boolean = false,
        var workerModelId: String = "",
        val isSpectator: Boolean = false,
        val visibleLogs: MutableList<GameLogEntry> = java.util.Collections.synchronizedList(mutableListOf())
    )
    private val spectatorSeq = AtomicInteger(1)

    private val executor = Executors.newSingleThreadExecutor()
    private val engineScope = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher())
    private val engineMutex = Mutex()
    private val learningStore = AiLearningStore(application)

    private var engine: Engine? = null

    @Volatile
    private var activeConversation: Conversation? = null

    private var downloadJob: Job? = null
    private var autoDiscussionJob: Job? = null
    private val guestWorkerDiscussionJobs = java.util.concurrent.ConcurrentHashMap<String, Job>()
    private val aiComputeOwnerByPlayerId = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val lastGuestWorkerSpeakerByConnId = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val sendingAiNamesLock = Any()
    private val activeSendingAiNames = mutableSetOf<String>()
    private var dayMilestoneJob: Job? = null
    private var aiVotePrecomputeJob: Job? = null
    private var hostAutoStartJob: Job? = null
    private var guestHandshakeRetryJob: Job? = null
    private val guestWelcomeReceived = AtomicBoolean(false)
    private val guestStateReceived = AtomicBoolean(false)
    private var nightChatJob: Job? = null
    private val nightAiChatJobs = java.util.Collections.synchronizedList(mutableListOf<Job>())
    private val logIdGen = AtomicLong(1L)
    private val nightMsgIdGen = AtomicLong(1L)
    private val computeReqSeq = AtomicLong(1L)
    private val pendingComputeRequests =
        java.util.concurrent.ConcurrentHashMap<String, CompletableDeferred<String?>>()

    // Night secret chat state (Host authoritative)
    private val nightWolfMessages = java.util.Collections.synchronizedList(mutableListOf<NightChatMessage>())
    private val nightLoverMessages = java.util.Collections.synchronizedList(mutableListOf<NightChatMessage>())
    private val nightTimerSec = AtomicInteger(0)
    private val nightWolfExtensionUsed = AtomicBoolean(false)
    private val nightLoverExtensionUsed = AtomicBoolean(false)
    private val nightCanSelect = AtomicBoolean(false)
    private val nightVibrateSeq = AtomicInteger(0)
    private val nightVibratedThisNight = AtomicBoolean(false)
    private val nightWolfAutoSelected = AtomicBoolean(false)

    @Volatile
    private var nightWolfSelectedTargetId: String? = null

    @Volatile
    private var nightLoverSelectedTargetId: String? = null

    @Volatile
    private var aiPreferredWolfTargetId: String? = null

    // Multiplayer networking (local up to 4 humans, online 12C up to 8 humans)
    private var hostServer: HostTransport? = null
    private var guestClient: GuestTransport? = null
    private var onlineMatchmaker: OnlineMqttMatchmaker? = null
    private var onlineAutoStartJob: Job? = null
    private val connectedGuests = java.util.concurrent.ConcurrentHashMap<String, ConnectedGuest>()
    private var hostServerPort: Int = HostServer.DEFAULT_PORT
    private val pendingHumanVotes = mutableMapOf<String, String>()
    private val precomputedAiVotes = java.util.concurrent.ConcurrentHashMap<String, String>()
    private var hostHasVoted: Boolean = false
    private var lastGuestStreamPushMs: Long = 0L

    @Volatile
    private var nightCursedFoxId: String? = null

    @Volatile
    private var lastSpeakerId: String? = null

    @Volatile
    private var lastSpeechText: String? = null

    @Volatile
    private var fakeSeerWolfId: String? = null

    @Volatile
    private var nightGuardTargetId: String? = null

    @Volatile
    private var madmanBluffRole: Role? = null

    @Volatile
    private var madmanHasClaimed: Boolean = false

    @Volatile
    private var firstNightCompleted: Boolean = false

    @Volatile
    private var seerCoPendingToday: Boolean = false

    @Volatile
    private var aiSeerHasClaimed: Boolean = false

    @Volatile
    private var aiSeerLastReportedDay: Int = 0

    @Volatile
    private var aiPsychicHasClaimed: Boolean = false

    @Volatile
    private var aiPsychicLastReportedDay: Int = 0

    @Volatile
    private var fakeSeerHasClaimed: Boolean = false

    @Volatile
    private var hasSeerBlackClaimOnAnyone: Boolean = false

    @Volatile
    private var daySpeechCount: Int = 0

    @Volatile
    private var dayDiscussionStartMs: Long = 0L

    private val pendingSuspicionQueue = java.util.concurrent.ConcurrentLinkedQueue<Pair<String?, String>>()
    private val pendingLynchOpinionAiIds = java.util.concurrent.ConcurrentLinkedQueue<String>()
    private val lynchOpinionStartedThisDay = AtomicBoolean(false)
    private var nightWolfReplyJob: Job? = null
    private var nightLoverReplyJob: Job? = null

    private val publicPsychicCoSpeakers = mutableSetOf<String>()
    private val seerBlackAccusedIds = mutableSetOf<String>()
    private val aiPrivateStances = mutableMapOf<String, String>()
    private val recentAiSpeechesById = mutableMapOf<String, MutableList<String>>()

    private val pendingHumanReply = AtomicBoolean(false)
    private val interruptForHuman = AtomicBoolean(false)
    private val interruptForPhaseChange = AtomicBoolean(false)

    private val _uiState: MutableStateFlow<WerewolfUiState>
    val uiState: StateFlow<WerewolfUiState>

    init {
        val totalRam = GemmaModelConfig.getTotalRamBytes(application)
        val ramTier = GemmaModelConfig.getRamTier(totalRam)
        val coComputeSupported = GemmaModelConfig.supportsGuestCoCompute(totalRam)
        val guestG31bEnabled = learningStore.loadGuestGemma31bEnabled()
        val savedModel = learningStore.loadSelectedModel()
        val initialModel = when {
            ramTier == DeviceRamTier.GUEST_ONLY -> GemmaModelVariant.G3_1B
            savedModel.guestOnly -> GemmaModelVariant.E2B
            savedModel == GemmaModelVariant.E4B && ramTier != DeviceRamTier.E4B_SUPPORTED -> GemmaModelVariant.E2B
            else -> savedModel
        }
        val initialBackend = if (ramTier == DeviceRamTier.GUEST_ONLY) {
            LlmBackendType.CPU
        } else {
            LlmBackendType.GPU
        }
        val shouldAutoLoad = when {
            ramTier != DeviceRamTier.GUEST_ONLY -> true
            coComputeSupported && guestG31bEnabled -> true
            else -> false
        }

        _uiState = MutableStateFlow(
            WerewolfUiState(
                modelStatus = if (!shouldAutoLoad) {
                    ModelStatus.NotDownloaded
                } else {
                    ModelStatus.Checking
                },
                selectedModel = initialModel,
                totalRamBytes = totalRam,
                ramTier = ramTier,
                supportsGuestCoCompute = coComputeSupported,
                isGuestGemma31bEnabled = guestG31bEnabled,
                selectedBackend = initialBackend,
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

        if (shouldAutoLoad) {
            checkAndLoadModel()
        }
    }

    // --- Game Config & Names ---

    fun updateTotalPlayers(count: Int) {
        val safe = count.coerceIn(5, 12)
        _uiState.update {
            val nextBase = it.config.copy(totalPlayers = safe)
            val maxWolves = nextBase.maxWerewolfCount
            it.copy(
                config = nextBase.copy(
                    werewolfCount = it.config.werewolfCount.coerceIn(1, maxWolves),
                    loversCount = if (safe < 6) 0 else it.config.loversCount
                )
            )
        }
    }

    fun updateWerewolfCount(count: Int) {
        _uiState.update {
            val safe = count.coerceIn(1, it.config.maxWerewolfCount)
            it.copy(config = it.config.copy(werewolfCount = safe))
        }
    }

    fun updateSeerCount(count: Int) {
        val safe = count.coerceIn(0, 1)
        _uiState.update { it.copy(config = it.config.copy(seerCount = safe)) }
    }

    fun updatePsychicCount(count: Int) {
        val safe = count.coerceIn(0, 1)
        _uiState.update { it.copy(config = it.config.copy(psychicCount = safe)) }
    }

    fun updateHunterCount(count: Int) {
        val safe = count.coerceIn(0, 1)
        _uiState.update { it.copy(config = it.config.copy(hunterCount = safe)) }
    }

    fun updateMadmanCount(count: Int) {
        val safe = count.coerceIn(0, 1)
        _uiState.update {
            it.copy(
                config = it.config.copy(
                    madmanCount = safe,
                    listeningMadmanCount = if (safe > 0) 0 else it.config.listeningMadmanCount
                )
            )
        }
    }

    fun updateListeningMadmanCount(count: Int) {
        val safe = count.coerceIn(0, 1)
        _uiState.update {
            it.copy(
                config = it.config.copy(
                    listeningMadmanCount = safe,
                    madmanCount = if (safe > 0) 0 else it.config.madmanCount
                )
            )
        }
    }

    fun updateFreemasonCount(count: Int) {
        _uiState.update {
            val safe = if (count >= 2 && it.config.safeTotalPlayers >= 7) 2 else 0
            it.copy(config = it.config.copy(freemasonCount = safe))
        }
    }

    fun updateFoxCount(count: Int) {
        _uiState.update {
            val safe = if (count >= 1 && it.config.safeTotalPlayers >= 6) 1 else 0
            it.copy(config = it.config.copy(foxCount = safe))
        }
    }

    fun apply12CListeningMadmanPreset() {
        _uiState.update {
            it.copy(config = GameConfig.preset12CListeningMadman(hostMode = it.config.hostMode))
        }
    }

    fun updateBakerCount(count: Int) {
        val safe = count.coerceIn(0, 1)
        _uiState.update { it.copy(config = it.config.copy(bakerCount = safe)) }
    }

    fun updateLoversCount(count: Int) {
        _uiState.update {
            val safe = if (count >= 2 && it.config.safeTotalPlayers >= 6) 2 else 0
            it.copy(config = it.config.copy(loversCount = safe))
        }
    }

    fun updateHostMode(mode: GameHostMode) {
        _uiState.update { it.copy(config = it.config.copy(hostMode = mode)) }
    }

    fun setSpectatorMode(enabled: Boolean) {
        _uiState.update { it.copy(isSpectatorMode = enabled, errorMessage = null) }
    }

    fun updateMyPlayerName(newName: String) {
        val cleaned = newName.trim().take(12).ifEmpty { "あなた" }
        learningStore.saveMyPlayerName(cleaned)
        _uiState.update { it.copy(myPlayerName = cleaned) }
        val state = _uiState.value
        if (state.isHostMultiplayer && state.isHostWaiting) {
            refreshHostNfcPayload()
        } else if (state.isGuest && state.isGuestConnected) {
            guestClient?.send("UPDATE_NAME", JSONObject().put("name", cleaned))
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

    // --- Mode Selection, Wi-Fi / Wi-Fi Direct & NFC/LAN Multiplayer ---

    fun selectConnectionTransportMode(mode: ConnectionTransportMode) {
        if (_uiState.value.connectionTransportMode == mode) return
        val prevMode = _uiState.value.multiplayerMode
        _uiState.update {
            it.copy(
                connectionTransportMode = mode,
                nearbyPeers = emptyList(),
                nearbyNeedsPermission = false,
                errorMessage = null
            )
        }
        when (prevMode) {
            MultiplayerMode.HOST -> startHostMode()
            MultiplayerMode.GUEST -> startGuestMode()
            MultiplayerMode.SOLO, MultiplayerMode.ONLINE_MATCH -> Unit
        }
    }

    fun clearNearbyPermissionFlag() {
        _uiState.update { it.copy(nearbyNeedsPermission = false) }
    }

    fun onNearbyPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(nearbyNeedsPermission = false) }
        if (!granted) {
            _uiState.update {
                it.copy(
                    connectionTransportMode = ConnectionTransportMode.WIFI_LAN,
                    errorMessage = "Nearby Connectionsの権限（Bluetooth/周辺端末）が許可されなかったため、Wi-Fiモードに切り替えました。"
                )
            }
            return
        }
        when (_uiState.value.multiplayerMode) {
            MultiplayerMode.HOST -> startHostMode()
            MultiplayerMode.GUEST -> startGuestMode()
            MultiplayerMode.SOLO, MultiplayerMode.ONLINE_MATCH -> Unit
        }
    }

    private fun hasNearbyPermissions(): Boolean {
        val ctx = getApplication<Application>()
        val perms = when {
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU -> listOf(
                android.Manifest.permission.BLUETOOTH_SCAN,
                android.Manifest.permission.BLUETOOTH_ADVERTISE,
                android.Manifest.permission.BLUETOOTH_CONNECT,
                android.Manifest.permission.NEARBY_WIFI_DEVICES
            )

            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S -> listOf(
                android.Manifest.permission.BLUETOOTH_SCAN,
                android.Manifest.permission.BLUETOOTH_ADVERTISE,
                android.Manifest.permission.BLUETOOTH_CONNECT,
                android.Manifest.permission.ACCESS_FINE_LOCATION
            )

            else -> listOf(android.Manifest.permission.ACCESS_FINE_LOCATION)
        }
        return perms.all { perm ->
            androidx.core.content.ContextCompat.checkSelfPermission(
                ctx,
                perm
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    private fun onHostClientDisconnectedInternal(clientId: String, reason: String) {
        val removed = connectedGuests.remove(clientId) ?: return
        val names = connectedGuests.values.map { it.name }
        val merged = rebuildMergedLearningLocked()
        _uiState.update {
            it.copy(
                isGuestConnected = names.isNotEmpty(),
                isHostWaiting = true,
                connectedGuestNames = names,
                connectedPartnerName = names.joinToString("・").takeIf { s -> s.isNotEmpty() },
                mergedMatchLearning = merged,
                connectionStatusMessage = "${removed.name} が退出しました（現在 ${1 + names.size}/4人）。$reason",
                errorMessage = if (it.phase != GamePhase.START && names.isEmpty()) reason else it.errorMessage
            )
        }
        if (itPhaseOrStart() != GamePhase.START) {
            pushStateToGuest(force = true)
        }
    }

    fun selectSoloMode() {
        if (!_uiState.value.canHostOrSolo) return
        disconnectMultiplayer()
        val revertModel = _uiState.value.selectedModel.guestOnly
        _uiState.update {
            it.copy(
                multiplayerMode = MultiplayerMode.SOLO,
                selectedModel = if (revertModel) GemmaModelVariant.E2B else it.selectedModel,
                connectionStatusMessage = null,
                mergedMatchLearning = null,
                errorMessage = null
            )
        }
        if (revertModel) {
            learningStore.saveSelectedModel(GemmaModelVariant.E2B)
            checkAndLoadModel()
        }
    }

    fun startHostMode() {
        if (!_uiState.value.canHostOrSolo) return
        disconnectMultiplayer()
        if (_uiState.value.selectedModel.guestOnly) {
            learningStore.saveSelectedModel(GemmaModelVariant.E2B)
            _uiState.update { it.copy(selectedModel = GemmaModelVariant.E2B) }
            checkAndLoadModel()
        }
        val transportMode = _uiState.value.connectionTransportMode

        if (transportMode == ConnectionTransportMode.NEARBY_CONNECTIONS) {
            if (!hasNearbyPermissions()) {
                _uiState.update {
                    it.copy(
                        multiplayerMode = MultiplayerMode.HOST,
                        isHostWaiting = true,
                        isGuestConnected = false,
                        connectedGuestNames = emptyList(),
                        nearbyNeedsPermission = true,
                        connectionStatusMessage = "Nearby Connectionsを使うにはBluetooth/周辺端末の権限を許可してね。"
                    )
                }
                return
            }
            val hostName = _uiState.value.myPlayerName.ifBlank { "親機" }
            val nearbyHost = NearbyHostTransport(
                context = getApplication(),
                maxClients = WerewolfRoster.MAX_HUMAN_PLAYERS - 1,
                onClientConnected = {
                    _uiState.update {
                        it.copy(
                            connectionStatusMessage = "子機がNearbyで接続されました（${connectedGuests.size + 1}/4人）データ交換中..."
                        )
                    }
                },
                onMessage = { clientId, type, payload -> handleHostIncoming(clientId, type, payload) },
                onClientDisconnected = { clientId, reason -> onHostClientDisconnectedInternal(clientId, reason) },
                onStatus = { status ->
                    _uiState.update { it.copy(connectionStatusMessage = status) }
                },
                onError = { err ->
                    _uiState.update { it.copy(errorMessage = err) }
                }
            )
            hostServer = nearbyHost
            val nfcPayload = NfcHandshakePayload(
                ip = "0.0.0.0",
                port = HostServer.DEFAULT_PORT,
                hostName = hostName,
                transport = "NEARBY"
            )
            WerewolfHceService.currentPayloadJson = nfcPayload.toCompactJson()
            _uiState.update {
                it.copy(
                    multiplayerMode = MultiplayerMode.HOST,
                    isHostWaiting = true,
                    isGuestConnected = false,
                    hostAddressText = null,
                    connectedGuestNames = emptyList(),
                    connectedPartnerName = null,
                    connectionStatusMessage = "Nearby Connectionsを起動中...",
                    errorMessage = null
                )
            }
            nearbyHost.startAdvertising(hostName)
            return
        }

        val server = HostServer(
            maxClients = WerewolfRoster.MAX_HUMAN_PLAYERS - 1,
            onClientConnected = {
                _uiState.update {
                    it.copy(
                        connectionStatusMessage = "子機が接続されました（${connectedGuests.size + 1}/4人）データ交換中..."
                    )
                }
            },
            onMessage = { clientId, type, payload -> handleHostIncoming(clientId, type, payload) },
            onClientDisconnected = { clientId, reason -> onHostClientDisconnectedInternal(clientId, reason) }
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
        hostServerPort = port

        val ip = NetworkUtils.getLocalIpv4Address() ?: "127.0.0.1"
        val payload = NfcHandshakePayload(
            ip = ip,
            port = port,
            hostName = _uiState.value.myPlayerName,
            transport = "WIFI_LAN"
        )
        WerewolfHceService.currentPayloadJson = payload.toCompactJson()

        _uiState.update {
            it.copy(
                multiplayerMode = MultiplayerMode.HOST,
                isHostWaiting = true,
                isGuestConnected = false,
                hostAddressText = payload.toAddressString(),
                connectedGuestNames = emptyList(),
                connectedPartnerName = null,
                connectionStatusMessage = "子機のスマホをNFCで背面にタッチしてね！（同じWi-Fiかテザリング・最大4人）",
                errorMessage = null
            )
        }
    }

    private fun itPhaseOrStart(): GamePhase = _uiState.value.phase

    private fun refreshHostNfcPayload() {
        val currentJson = WerewolfHceService.currentPayloadJson
        if (currentJson != null) {
            val parsed = NfcHandshakePayload.fromJson(currentJson)
            if (parsed != null) {
                WerewolfHceService.currentPayloadJson = parsed.copy(hostName = _uiState.value.myPlayerName).toCompactJson()
                return
            }
        }
        val addr = _uiState.value.hostAddressText ?: return
        val parsed = NfcHandshakePayload.parseManualAddress(addr) ?: return
        WerewolfHceService.currentPayloadJson = parsed.copy(hostName = _uiState.value.myPlayerName).toCompactJson()
    }

    fun startGuestMode() {
        disconnectMultiplayer()
        val transportMode = _uiState.value.connectionTransportMode
        if (transportMode == ConnectionTransportMode.NEARBY_CONNECTIONS) {
            if (!hasNearbyPermissions()) {
                _uiState.update {
                    it.copy(
                        multiplayerMode = MultiplayerMode.GUEST,
                        isHostWaiting = false,
                        isGuestConnected = false,
                        connectedGuestNames = emptyList(),
                        connectedPartnerName = null,
                        mergedMatchLearning = null,
                        nearbyNeedsPermission = true,
                        connectionStatusMessage = "Nearby Connectionsを使うにはBluetooth/周辺端末の権限を許可してね。",
                        errorMessage = null
                    )
                }
                return
            }
            val nearbyGuest = createNearbyGuestTransport()
            guestClient = nearbyGuest
            _uiState.update {
                it.copy(
                    multiplayerMode = MultiplayerMode.GUEST,
                    isHostWaiting = false,
                    isGuestConnected = false,
                    connectedGuestNames = emptyList(),
                    connectedPartnerName = null,
                    mergedMatchLearning = null,
                    nearbyPeers = emptyList(),
                    connectionStatusMessage = "近くの親機をNearby Connectionsで検索中...",
                    errorMessage = null
                )
            }
            nearbyGuest.startDiscovery(localGuestName = _uiState.value.myPlayerName)
            return
        }

        _uiState.update {
            it.copy(
                multiplayerMode = MultiplayerMode.GUEST,
                isHostWaiting = false,
                isGuestConnected = false,
                connectedGuestNames = emptyList(),
                connectedPartnerName = null,
                mergedMatchLearning = null,
                nearbyPeers = emptyList(),
                connectionStatusMessage = "親機のスマホをNFCで背面にタッチしてね！（最大4人）",
                errorMessage = null
            )
        }
    }

    private fun createNearbyGuestTransport(): NearbyGuestTransport {
        return NearbyGuestTransport(
            context = getApplication(),
            onPeersChanged = { peers ->
                _uiState.update { it.copy(nearbyPeers = peers) }
            },
            onConnected = {
                val hello = JSONObject().apply {
                    put("guestName", _uiState.value.myPlayerName)
                    put("learning", AiLearningLogic.toJsonString(_uiState.value.learning))
                    put("spectator", _uiState.value.isSpectatorMode)
                }
                guestClient?.send("HELLO", hello)
            },
            onMessage = { type, data -> handleGuestIncoming(type, data) },
            onDisconnected = { reason ->
                _uiState.update {
                    it.copy(
                        isGuestConnected = false,
                        connectedPartnerName = null,
                        connectedGuestNames = emptyList(),
                        connectionStatusMessage = reason,
                        phase = if (it.phase != GamePhase.START) GamePhase.START else it.phase,
                        errorMessage = reason
                    )
                }
            },
            onStatus = { status ->
                _uiState.update { it.copy(connectionStatusMessage = status) }
            },
            onError = { err ->
                _uiState.update { it.copy(errorMessage = err) }
            }
        )
    }

    fun connectToNearbyPeer(peer: NearbyPeer) {
        if (!_uiState.value.isGuest || _uiState.value.isGuestConnected) return
        val nearbyGuest = (guestClient as? NearbyGuestTransport) ?: createNearbyGuestTransport().also {
            guestClient = it
        }
        nearbyGuest.connectToPeer(peer, localEndpointName = _uiState.value.myPlayerName)
    }

    fun refreshNearbyPeers() {
        if (!_uiState.value.isGuest || _uiState.value.isGuestConnected) return
        if (!hasNearbyPermissions()) {
            _uiState.update { it.copy(nearbyNeedsPermission = true) }
            return
        }
        val nearbyGuest = (guestClient as? NearbyGuestTransport) ?: createNearbyGuestTransport().also {
            guestClient = it
        }
        nearbyGuest.startDiscovery(localGuestName = _uiState.value.myPlayerName)
    }

    fun onNfcPayloadScanned(payload: NfcHandshakePayload) {
        if (!_uiState.value.isGuest || _uiState.value.isGuestConnected) return
        if (payload.transport == "NEARBY") {
            _uiState.update {
                it.copy(
                    connectionTransportMode = ConnectionTransportMode.NEARBY_CONNECTIONS,
                    errorMessage = null
                )
            }
            if (!hasNearbyPermissions()) {
                _uiState.update {
                    it.copy(
                        nearbyNeedsPermission = true,
                        connectionStatusMessage = "Nearby接続のため権限を許可してね。"
                    )
                }
                return
            }
            val nearbyGuest = (guestClient as? NearbyGuestTransport) ?: createNearbyGuestTransport().also {
                guestClient = it
            }
            nearbyGuest.startDiscovery(
                localGuestName = _uiState.value.myPlayerName,
                autoConnectEndpointName = payload.hostName
            )
            return
        }
        connectToHost(payload)
    }

    fun connectToHostManual(addressInput: String) {
        val parsed = NfcHandshakePayload.parseManualAddress(addressInput)
        if (parsed == null) {
            _uiState.update { it.copy(errorMessage = "IP:ポート形式（例: 192.168.1.10:45777）で入力してね") }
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
                    put("spectator", _uiState.value.isSpectatorMode)
                }
                guestClient?.send("HELLO", hello)
            },
            onMessage = { type, data -> handleGuestIncoming(type, data) },
            onDisconnected = { reason ->
                _uiState.update {
                    it.copy(
                        isGuestConnected = false,
                        connectedPartnerName = null,
                        connectedGuestNames = emptyList(),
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

    fun startOnlineMatchmaking() {
        val state = _uiState.value
        val canBeHost = !state.isSpectatorMode && state.canHostOrSolo && state.modelStatus is ModelStatus.Ready
        disconnectMultiplayer()

        val initialMsg = if (!canBeHost && !state.isSpectatorMode && state.canHostOrSolo) {
            "モデル読込中…完了後に親機候補になります（5G/LTE接続中）"
        } else {
            "5G/LTE オンライン野良マッチ（12C聴狂）へ接続中..."
        }
        _uiState.update {
            it.copy(
                multiplayerMode = MultiplayerMode.ONLINE_MATCH,
                connectionTransportMode = ConnectionTransportMode.ONLINE_MQTT,
                config = GameConfig.preset12CListeningMadman(hostMode = GameHostMode.FIRST_AI),
                isOnlineMatchmaking = true,
                isOnlineMatchSession = true,
                onlineLobbyCount = 1,
                onlineLobbyHasHost = canBeHost,
                onlineLobbyRemainingSeconds = 180,
                onlineLobbyMemberNames = listOf(state.myPlayerName),
                connectionStatusMessage = initialMsg,
                errorMessage = null
            )
        }

        val matchmaker = OnlineMqttMatchmaker(
            playerName = state.myPlayerName,
            canHost = canBeHost,
            onLobbyUpdate = { eval ->
                viewModelScope.launch {
                    val hostStatus = if (eval.host != null) {
                        "親機候補あり (${eval.host.name})"
                    } else {
                        "6GB以上の親機待ち..."
                    }
                    val statusMsg = if (eval.host == null) {
                        "待機中 ${eval.members.size}/8人 ・ $hostStatus"
                    } else {
                        val min = eval.remainingSeconds / 60
                        val sec = eval.remainingSeconds % 60
                        "待機中 ${eval.members.size}/8人 ・ $hostStatus ・ 強制開始まで ${min}:${"%02d".format(sec)}（8人で即開始）"
                    }
                    _uiState.update {
                        it.copy(
                            onlineLobbyCount = eval.members.size,
                            onlineLobbyHasHost = eval.host != null,
                            onlineLobbyRemainingSeconds = eval.remainingSeconds,
                            onlineLobbyMemberNames = eval.members.map { m -> m.name },
                            connectionStatusMessage = statusMsg
                        )
                    }
                }
            },
            onMatchedAsHost = { roomId, expectedGuestIds, transport ->
                viewModelScope.launch {
                    hostServer = transport
                    _uiState.update {
                        it.copy(
                            multiplayerMode = if (expectedGuestIds.isEmpty()) MultiplayerMode.SOLO else MultiplayerMode.HOST,
                            isOnlineMatchmaking = false,
                            isOnlineMatchSession = true,
                            isHostWaiting = expectedGuestIds.isNotEmpty(),
                            config = GameConfig.preset12CListeningMadman(hostMode = GameHostMode.FIRST_AI),
                            connectionStatusMessage = if (expectedGuestIds.isEmpty()) {
                                "野良マッチ時間経過により12C聴狂を開始します！"
                            } else {
                                "マッチング成立！(部屋:$roomId / 親機選出) ${expectedGuestIds.size}人の接続を待って12C聴狂を開始します..."
                            }
                        )
                    }
                    onlineAutoStartJob?.cancel()
                    onlineAutoStartJob = viewModelScope.launch {
                        if (expectedGuestIds.isNotEmpty()) {
                            val deadline = System.currentTimeMillis() + 12_000L
                            var lastCount = -1
                            while (System.currentTimeMillis() < deadline &&
                                connectedGuests.size < expectedGuestIds.size
                            ) {
                                if (connectedGuests.size != lastCount) {
                                    lastCount = connectedGuests.size
                                    _uiState.update {
                                        it.copy(
                                            connectionStatusMessage = "マッチング成立！(部屋:$roomId) 子機の接続待ち (${connectedGuests.size}/${expectedGuestIds.size}人)..."
                                        )
                                    }
                                }
                                delay(250L)
                            }
                            onlineMatchmaker?.stopMatchStartBroadcast()
                            if (connectedGuests.isEmpty()) {
                                _uiState.update {
                                    it.copy(
                                        multiplayerMode = MultiplayerMode.SOLO,
                                        connectionStatusMessage = "子機の接続がタイムアウトしたため1人プレイで開始します"
                                    )
                                }
                            }
                        }
                        if (_uiState.value.phase == GamePhase.START) {
                            startNewGame()
                        }
                    }
                }
            },
            onMatchedAsGuest = { roomId, _, _, transport ->
                viewModelScope.launch {
                    guestClient = transport
                    _uiState.update {
                        it.copy(
                            multiplayerMode = MultiplayerMode.GUEST,
                            isOnlineMatchmaking = false,
                            isOnlineMatchSession = true,
                            isGuestConnected = true,
                            config = GameConfig.preset12CListeningMadman(hostMode = GameHostMode.FIRST_AI),
                            connectionStatusMessage = "マッチング成立！(部屋:$roomId / 子機) 親機へ接続中..."
                        )
                    }
                    guestWelcomeReceived.set(false)
                    guestStateReceived.set(false)
                    guestHandshakeRetryJob?.cancel()
                    val buildHello = {
                        val s = _uiState.value
                        JSONObject().apply {
                            put("name", s.myPlayerName)
                            put("guestName", s.myPlayerName)
                            put("learning", AiLearningLogic.toJsonString(s.learning))
                            put("spectator", s.isSpectatorMode)
                        }
                    }
                    transport.send("HELLO", buildHello())
                    guestHandshakeRetryJob = viewModelScope.launch {
                        repeat(4) { attempt ->
                            delay(2500L)
                            if (guestStateReceived.get() || _uiState.value.phase != GamePhase.START) {
                                return@launch
                            }
                            if (!guestWelcomeReceived.get()) {
                                _uiState.update {
                                    it.copy(connectionStatusMessage = "親機へ再接続中… (${attempt + 2}/5)")
                                }
                                transport.send("HELLO", buildHello())
                            } else {
                                transport.send("SYNC_REQ", JSONObject())
                            }
                        }
                    }
                }
            },
            onHostIncoming = { senderClientId, type, payload ->
                viewModelScope.launch {
                    handleHostIncoming(senderClientId, type, payload)
                }
            },
            onGuestIncoming = { type, payload ->
                viewModelScope.launch {
                    handleGuestIncoming(type, payload)
                }
            },
            onStatusMessage = { msg ->
                viewModelScope.launch {
                    _uiState.update { it.copy(connectionStatusMessage = msg) }
                }
            },
            onDisconnected = { reason ->
                viewModelScope.launch {
                    _uiState.update {
                        it.copy(
                            isOnlineMatchmaking = false,
                            connectionStatusMessage = reason,
                            errorMessage = reason
                        )
                    }
                }
            }
        )
        onlineMatchmaker = matchmaker
        matchmaker.start()
    }

    fun cancelOnlineMatchmaking() {
        disconnectMultiplayer()
        val fallbackMode = if (_uiState.value.canHostOrSolo) MultiplayerMode.SOLO else MultiplayerMode.GUEST
        _uiState.update {
            it.copy(
                multiplayerMode = fallbackMode,
                isOnlineMatchmaking = false,
                isOnlineMatchSession = false,
                onlineLobbyCount = 0,
                onlineLobbyHasHost = false,
                onlineLobbyRemainingSeconds = 0,
                onlineLobbyMemberNames = emptyList(),
                connectionStatusMessage = null
            )
        }
    }

    fun disconnectMultiplayer() {
        WerewolfHceService.currentPayloadJson = null
        onlineAutoStartJob?.cancel()
        onlineAutoStartJob = null
        guestHandshakeRetryJob?.cancel()
        guestHandshakeRetryJob = null
        guestWelcomeReceived.set(false)
        guestStateReceived.set(false)
        onlineMatchmaker?.close()
        onlineMatchmaker = null
        runCatching { hostServer?.broadcast("HOST_LEFT") }
        hostServer?.close()
        hostServer = null
        runCatching { guestClient?.send("LEAVE") }
        guestClient?.close()
        guestClient = null
        connectedGuests.clear()
        pendingHumanVotes.clear()
        hostHasVoted = false
        _uiState.update {
            it.copy(
                isHostWaiting = false,
                isGuestConnected = false,
                isOnlineMatchmaking = false,
                isOnlineMatchSession = false,
                onlineLobbyCount = 0,
                onlineLobbyHasHost = false,
                onlineLobbyRemainingSeconds = 0,
                onlineLobbyMemberNames = emptyList(),
                hostAddressText = null,
                connectedPartnerName = null,
                connectedGuestNames = emptyList(),
                nearbyPeers = emptyList(),
                myPlayerIdOnDevice = WerewolfRoster.HOST_PLAYER_ID,
                connectionStatusMessage = null
            )
        }
    }

    private fun rebuildMergedLearningLocked(): AiLearningSnapshot? {
        if (connectedGuests.isEmpty()) return null
        var merged = _uiState.value.learning
        for (guest in connectedGuests.values) {
            merged = AiLearningLogic.merge(merged, guest.learning)
        }
        return merged
    }

    private fun handleHostIncoming(clientId: String, type: String, payload: JSONObject) {
        when (type) {
            "SYNC_REQ" -> {
                val guest = connectedGuests[clientId] ?: return
                val names = connectedGuests.values.map { it.name }
                val merged = rebuildMergedLearningLocked() ?: _uiState.value.learning
                hostServer?.sendToClient(clientId, "WELCOME", JSONObject().apply {
                    put("hostName", _uiState.value.myPlayerName)
                    put("viewerPlayerId", guest.playerId)
                    put("assignedName", guest.name)
                    put("mergedLearning", AiLearningLogic.toJsonString(merged))
                    put("humanCount", 1 + names.size)
                })
                if (_uiState.value.phase != GamePhase.START) {
                    pushStateToGuest(force = true)
                }
            }

            "HELLO" -> {
                val existingGuest = connectedGuests[clientId]
                if (existingGuest != null) {
                    val names = connectedGuests.values.map { it.name }
                    val merged = rebuildMergedLearningLocked() ?: _uiState.value.learning
                    hostServer?.sendToClient(clientId, "WELCOME", JSONObject().apply {
                        put("hostName", _uiState.value.myPlayerName)
                        put("viewerPlayerId", existingGuest.playerId)
                        put("assignedName", existingGuest.name)
                        put("mergedLearning", AiLearningLogic.toJsonString(merged))
                        put("humanCount", 1 + names.size)
                    })
                    if (_uiState.value.phase != GamePhase.START) {
                        pushStateToGuest(force = true)
                    }
                    return
                }
                val gameAlreadyStarted = _uiState.value.phase != GamePhase.START
                val isGuestSpectator = payload.optBoolean("spectator", false) || gameAlreadyStarted
                val usedPlayerIds = connectedGuests.values.filter { !it.isSpectator }.map { it.playerId }.toSet()
                val assignedId = if (isGuestSpectator) {
                    "${WerewolfRoster.SPECTATOR_ID_PREFIX}${spectatorSeq.getAndIncrement()}"
                } else {
                    WerewolfRoster.GUEST_PLAYER_IDS.firstOrNull { it !in usedPlayerIds } ?: run {
                        hostServer?.sendToClient(clientId, "FULL", JSONObject().put("reason", "満員です（最大人数に達しました）"))
                        return
                    }
                }
                val existingNames = buildSet {
                    add(_uiState.value.myPlayerName)
                    connectedGuests.values.forEach { add(it.name) }
                }
                val rawGuestName = payload.optString("guestName").ifBlank { payload.optString("name") }.trim().take(12).ifEmpty { "ゲスト" }
                val uniqueGuestName = WerewolfRoster.deduplicateHumanName(
                    rawGuestName,
                    existingNames,
                    fallback = if (isGuestSpectator) "観戦者" else "子機${usedPlayerIds.size + 1}"
                )
                val guestLearning = AiLearningLogic.fromJsonString(payload.optString("learning"))

                val guest = ConnectedGuest(
                    connectionId = clientId,
                    playerId = assignedId,
                    name = uniqueGuestName,
                    learning = guestLearning,
                    isSpectator = isGuestSpectator
                )
                connectedGuests[clientId] = guest

                val names = connectedGuests.values.map { it.name }
                val merged = rebuildMergedLearningLocked() ?: _uiState.value.learning

                _uiState.update {
                    it.copy(
                        isGuestConnected = true,
                        isHostWaiting = names.size < WerewolfRoster.MAX_HUMAN_PLAYERS - 1,
                        connectedGuestNames = names,
                        connectedPartnerName = names.joinToString("・"),
                        mergedMatchLearning = merged,
                        connectionStatusMessage = "「$uniqueGuestName」が参加！（${1 + names.size}/4人接続中・全員の学習データ計${merged.totalGames}戦を統合）"
                    )
                }

                // Welcome the newly joined guest & notify all guests of merged learning
                hostServer?.sendToClient(clientId, "WELCOME", JSONObject().apply {
                    put("hostName", _uiState.value.myPlayerName)
                    put("viewerPlayerId", assignedId)
                    put("assignedName", uniqueGuestName)
                    put("mergedLearning", AiLearningLogic.toJsonString(merged))
                    put("humanCount", 1 + names.size)
                })
                connectedGuests.keys.filter { it != clientId }.forEach { otherConnId ->
                    val other = connectedGuests[otherConnId] ?: return@forEach
                    hostServer?.sendToClient(otherConnId, "WELCOME", JSONObject().apply {
                        put("hostName", _uiState.value.myPlayerName)
                        put("viewerPlayerId", other.playerId)
                        put("assignedName", other.name)
                        put("mergedLearning", AiLearningLogic.toJsonString(merged))
                        put("humanCount", 1 + names.size)
                    })
                }
                if (gameAlreadyStarted) {
                    pushStateToGuest(force = true)
                }
            }

            "UPDATE_NAME" -> {
                val guest = connectedGuests[clientId] ?: return
                val rawName = payload.optString("name").trim().take(12).ifEmpty { guest.name }
                val existingNames = buildSet {
                    add(_uiState.value.myPlayerName)
                    connectedGuests.values.filter { it.connectionId != clientId }.forEach { add(it.name) }
                }
                val uniqueName = WerewolfRoster.deduplicateHumanName(rawName, existingNames, fallback = guest.name)
                guest.name = uniqueName
                val names = connectedGuests.values.map { it.name }
                _uiState.update {
                    it.copy(
                        connectedGuestNames = names,
                        connectedPartnerName = names.joinToString("・"),
                        connectionStatusMessage = "参加メンバー（${1 + names.size}/4人）: ${it.myPlayerName}, ${names.joinToString(", ")}"
                    )
                }
                hostServer?.sendToClient(clientId, "WELCOME", JSONObject().apply {
                    put("hostName", _uiState.value.myPlayerName)
                    put("viewerPlayerId", guest.playerId)
                    put("assignedName", uniqueName)
                    put("mergedLearning", AiLearningLogic.toJsonString(_uiState.value.effectiveLearning))
                    put("humanCount", 1 + names.size)
                })
            }

            "SPEECH" -> {
                val guest = connectedGuests[clientId] ?: return
                val text = payload.optString("text").trim()
                if (text.isNotEmpty()) {
                    receiveHumanSpeechOnHost(guest.playerId, guest.name, text)
                }
            }

            "VOTE" -> {
                val guest = connectedGuests[clientId] ?: return
                val targetId = payload.optString("targetId").takeIf { it.isNotBlank() } ?: return
                receiveGuestVoteOnHost(guest.playerId, targetId)
            }

            "SEER" -> {
                val guest = connectedGuests[clientId] ?: return
                val targetId = payload.optString("targetId").takeIf { it.isNotBlank() } ?: return
                handleSeerInspectionRequest(guest.playerId, targetId)
            }

            "GUARD" -> {
                val guest = connectedGuests[clientId] ?: return
                val targetId = payload.optString("targetId").takeIf { it.isNotBlank() } ?: return
                handleHunterGuardRequest(guest.playerId, targetId)
            }

            "ATTACK" -> {
                val guest = connectedGuests[clientId] ?: return
                val targetId = payload.optString("targetId").takeIf { it.isNotBlank() } ?: return
                handleNightAttackRequest(guest.playerId, targetId)
            }

            "NIGHT_CHAT" -> {
                val guest = connectedGuests[clientId] ?: return
                val text = payload.optString("text").trim()
                if (text.isNotEmpty()) {
                    receiveNightChatMessageOnHost(guest.playerId, guest.name, text)
                }
            }

            "NIGHT_EXTEND" -> {
                val guest = connectedGuests[clientId] ?: return
                handleNightChatExtensionOnHost(guest.playerId)
            }

            "NIGHT_TARGET" -> {
                val guest = connectedGuests[clientId] ?: return
                val targetId = payload.optString("targetId").takeIf { it.isNotBlank() } ?: return
                handleNightChatTargetOnHost(guest.playerId, targetId)
            }

            "WORKER_READY" -> {
                val guest = connectedGuests[clientId] ?: return
                val ready = payload.optBoolean("ready", true)
                val modelId = payload.optString("model", "")
                guest.workerReady = ready
                guest.workerModelId = if (ready) modelId else ""
                val workerCount = connectedGuests.values.count { it.workerReady }
                _uiState.update { it.copy(activeCoComputeWorkers = workerCount) }
            }

            "COMPUTE_RES" -> {
                val reqId = payload.optString("reqId")
                val text = payload.optString("text").takeIf { it.isNotBlank() }
                connectedGuests[clientId]?.workerBusy = false
                pendingComputeRequests.remove(reqId)?.complete(text)
            }

            "LEAVE" -> {
                val removed = connectedGuests.remove(clientId) ?: return
                val names = connectedGuests.values.map { it.name }
                val merged = rebuildMergedLearningLocked()
                val workerCount = connectedGuests.values.count { it.workerReady }
                _uiState.update {
                    it.copy(
                        isGuestConnected = names.isNotEmpty(),
                        isHostWaiting = true,
                        connectedGuestNames = names,
                        connectedPartnerName = names.joinToString("・").takeIf { s -> s.isNotEmpty() },
                        mergedMatchLearning = merged,
                        activeCoComputeWorkers = workerCount,
                        connectionStatusMessage = "${removed.name} が退出しました（現在 ${1 + names.size}/4人）。"
                    )
                }
            }
        }
    }

    private fun handleGuestIncoming(type: String, payload: JSONObject) {
        when (type) {
            "WELCOME" -> {
                guestWelcomeReceived.set(true)
                val hostName = payload.optString("hostName").ifEmpty { "親機" }
                val viewerId = payload.optString("viewerPlayerId").ifBlank { WerewolfRoster.GUEST_PLAYER_ID }
                val assignedName = payload.optString("assignedName").trim()
                val humanCount = payload.optInt("humanCount", 2)
                val merged = AiLearningLogic.fromJsonString(payload.optString("mergedLearning"))
                _uiState.update {
                    val updatedName = if (assignedName.isNotEmpty()) assignedName else it.myPlayerName
                    if (assignedName.isNotEmpty() && assignedName != it.myPlayerName) {
                        learningStore.saveMyPlayerName(assignedName)
                    }
                    it.copy(
                        isGuestConnected = true,
                        connectedPartnerName = hostName,
                        myPlayerIdOnDevice = viewerId,
                        myPlayerName = updatedName,
                        mergedMatchLearning = merged,
                        connectionStatusMessage = "「$hostName」に接続完了（現在${humanCount}人参加・統合学習${merged.totalGames}戦）。開始を待ってね！"
                    )
                }
                val s = _uiState.value
                val canReportWorkerReady = s.modelStatus is ModelStatus.Ready &&
                    engine != null &&
                    (!s.selectedModel.guestOnly || s.isGuestGemma31bEnabled)
                if (canReportWorkerReady) {
                    guestClient?.send(
                        "WORKER_READY",
                        JSONObject()
                            .put("ready", true)
                            .put("model", s.selectedModel.id)
                    )
                }
            }

            "AI_STATUS" -> {
                val sendingArr = payload.optJSONArray("sendingNames")
                val names = buildSet {
                    if (sendingArr != null) {
                        for (i in 0 until sendingArr.length()) {
                            val n = sendingArr.optString(i).trim()
                            if (n.isNotEmpty()) add(n)
                        }
                    }
                }
                _uiState.update { state ->
                    state.copy(
                        isAiThinking = names.isNotEmpty(),
                        sendingAiNames = names,
                        activeSpeakerName = names.firstOrNull()
                    )
                }
            }

            "COMPUTE_REQ" -> {
                val reqId = payload.optString("reqId")
                val systemInstruction = payload.optString("systemInstruction")
                val userPrompt = payload.optString("userPrompt")
                val temperature = payload.optDouble("temperature", 0.85)
                val maxOutputTokens = payload.optInt("maxOutputTokens", 110)
                if (reqId.isNotBlank()) {
                    handleGuestCoComputeRequest(
                        reqId = reqId,
                        systemInstruction = systemInstruction,
                        userPrompt = userPrompt,
                        temperature = temperature,
                        maxOutputTokens = maxOutputTokens
                    )
                }
            }

            "FULL" -> {
                val reason = payload.optString("reason").ifBlank { "満員です（最大4人まで）" }
                guestClient?.close()
                guestClient = null
                _uiState.update {
                    it.copy(
                        isGuestConnected = false,
                        connectedPartnerName = null,
                        connectionStatusMessage = reason,
                        errorMessage = reason
                    )
                }
            }

            "STATE" -> {
                guestStateReceived.set(true)
                guestHandshakeRetryJob?.cancel()
                guestHandshakeRetryJob = null
                val sync = MultiplayerCodec.decodeGuestState(payload)
                _uiState.update { state ->
                    val viewerId = sync.viewerPlayerId
                    val seerMap = if (sync.guestSeerResults.isNotEmpty()) {
                        mapOf(viewerId to sync.guestSeerResults)
                    } else {
                        emptyMap()
                    }
                    val psychicMap = if (sync.guestPsychicResults.isNotEmpty()) {
                        mapOf(viewerId to sync.guestPsychicResults)
                    } else {
                        emptyMap()
                    }
                    val guardMap = if (sync.guestGuardResults.isNotEmpty()) {
                        mapOf(viewerId to sync.guestGuardResults)
                    } else {
                        emptyMap()
                    }
                    state.copy(
                        myPlayerIdOnDevice = viewerId,
                        config = sync.config,
                        phase = sync.phase,
                        nightSubPhase = sync.nightSubPhase,
                        day = sync.day,
                        players = sync.players,
                        logs = sync.logs,
                        seerResultsByPlayer = seerMap,
                        psychicResultsByPlayer = psychicMap,
                        guardResultsByPlayer = guardMap,
                        nightChatChannel = sync.nightChatChannel,
                        nightChatMessages = sync.nightChatMessages,
                        nightTimerSeconds = sync.nightTimerSeconds,
                        nightExtensionUsed = sync.nightExtensionUsed,
                        nightSelectedTargetId = sync.nightSelectedTargetId,
                        nightCanSelectTarget = sync.nightCanSelectTarget,
                        nightVibrateTrigger = sync.nightVibrateTrigger,
                        isAiThinking = sync.isAiThinking,
                        activeSpeakerName = sync.activeSpeakerName,
                        myHasVoted = sync.guestHasVoted,
                        isAutoChatEnabled = sync.isAutoChatEnabled,
                        winner = sync.winner,
                        isLearning = sync.isLearning,
                        latestGameLesson = sync.latestGameLesson,
                        latestGameTone = sync.latestGameTone,
                        mergedMatchLearning = sync.mergedLearning,
                        isOnlineMatchSession = sync.isOnlineMatchSession
                    )
                }
            }

            "LOG_UPSERT" -> {
                val entry = MultiplayerCodec.decodeLogUpsert(payload)
                _uiState.update { state ->
                    val existingIdx = state.logs.indexOfFirst { it.id == entry.id }
                    val updatedLogs = if (existingIdx >= 0) {
                        state.logs.toMutableList().apply { set(existingIdx, entry) }
                    } else {
                        state.logs + entry
                    }
                    state.copy(
                        logs = updatedLogs,
                        isAiThinking = if (entry.isStreaming) true else state.isAiThinking,
                        activeSpeakerName = if (entry.isStreaming && !entry.speakerName.isNullOrBlank()) {
                            entry.speakerName
                        } else if (!entry.isStreaming && state.activeSpeakerName == entry.speakerName) {
                            null
                        } else {
                            state.activeSpeakerName
                        }
                    )
                }
            }

            "LOG_REMOVE" -> {
                val removeId = payload.optLong("id", -1L)
                if (removeId >= 0L) {
                    _uiState.update { state ->
                        state.copy(
                            logs = state.logs.filterNot { it.id == removeId },
                            isAiThinking = false,
                            activeSpeakerName = null
                        )
                    }
                }
            }

            "NIGHT_MSG" -> {
                val msg = MultiplayerCodec.decodeNightMessage(payload)
                _uiState.update { state ->
                    if (state.nightChatMessages.any { it.id == msg.id }) {
                        state
                    } else {
                        state.copy(nightChatMessages = state.nightChatMessages + msg)
                    }
                }
            }

            "NIGHT_TICK" -> {
                val timerSeconds = payload.optInt("timerSeconds", 0)
                val canSelect = payload.optBoolean("canSelectTarget", false)
                val vibrateTrigger = payload.optInt("vibrateTrigger", 0)
                val extUsed = payload.optBoolean("extensionUsed", false)
                val selectedTarget = payload.optString("selectedTargetId").takeIf { it.isNotBlank() }
                _uiState.update { state ->
                    state.copy(
                        nightTimerSeconds = timerSeconds,
                        nightCanSelectTarget = canSelect,
                        nightVibrateTrigger = vibrateTrigger,
                        nightExtensionUsed = extUsed,
                        nightSelectedTargetId = selectedTarget
                    )
                }
            }

            "LEARNING_SYNC" -> {
                val latest = payload.optString("lesson").takeIf { it.isNotBlank() }
                val tone = payload.optString("tone").takeIf { it.isNotBlank() }
                val winnerName = payload.optString("winner")
                val winner = runCatching { Winner.valueOf(winnerName) }.getOrNull()
                if (winner != null) {
                    val updated = AiLearningLogic.recordMatch(
                        current = _uiState.value.learning,
                        winner = winner,
                        rawLesson = latest,
                        rawTone = tone
                    )
                    learningStore.save(updated)
                    _uiState.update {
                        it.copy(
                            learning = updated,
                            latestGameLesson = updated.lastReflection,
                            latestGameTone = updated.lastToneStyle
                        )
                    }
                }
            }

            "HOST_LEFT" -> {
                guestClient?.close()
                guestClient = null
                _uiState.update {
                    it.copy(
                        isGuestConnected = false,
                        connectedPartnerName = null,
                        connectedGuestNames = emptyList(),
                        phase = GamePhase.START,
                        connectionStatusMessage = "親機が接続を終了しました。"
                    )
                }
            }
        }
    }

    private fun pushStateToGuest(force: Boolean = false) {
        if (!_uiState.value.isHostMultiplayer || connectedGuests.isEmpty()) return
        val now = System.currentTimeMillis()
        if (!force && now - lastGuestStreamPushMs < 90L) return
        lastGuestStreamPushMs = now

        val s = _uiState.value
        val snapshotGuests = connectedGuests.values.toList()
        for (guest in snapshotGuests) {
            val guestPlayer = s.players.firstOrNull { it.id == guest.playerId }
            val guestChannel = when {
                guest.isSpectator && s.phase == GamePhase.NIGHT_ACTION && guest.nightSubPhase == NightSubPhase.NIGHT_CHAT ->
                    NightChatChannel.WEREWOLF
                guest.nightSubPhase == NightSubPhase.NIGHT_CHAT && guestPlayer?.isAlive == true ->
                    when (guestPlayer.role) {
                        Role.WEREWOLF, Role.LISTENING_MADMAN -> NightChatChannel.WEREWOLF
                        Role.LOVER -> NightChatChannel.LOVER
                        else -> null
                    }
                else -> null
            }
            val isListeningOnly = guestPlayer?.role == Role.LISTENING_MADMAN
            val guestNightMsgs = when {
                guest.isSpectator && guestChannel != null -> {
                    val wolves = synchronized(nightWolfMessages) { nightWolfMessages.toList() }
                    val lovers = synchronized(nightLoverMessages) { nightLoverMessages.toList() }
                    (wolves + lovers).sortedBy { it.id }
                }
                guestChannel == NightChatChannel.WEREWOLF -> synchronized(nightWolfMessages) {
                    if (isListeningOnly) {
                        nightWolfMessages.map { it.copy(speakerId = "wolf_hidden", speakerName = "人狼") }
                    } else {
                        nightWolfMessages.toList()
                    }
                }
                guestChannel == NightChatChannel.LOVER -> synchronized(nightLoverMessages) { nightLoverMessages.toList() }
                else -> emptyList()
            }
            val guestExtUsed = when {
                guest.isSpectator -> true
                guestChannel == NightChatChannel.WEREWOLF -> if (isListeningOnly) true else nightWolfExtensionUsed.get()
                guestChannel == NightChatChannel.LOVER -> nightLoverExtensionUsed.get()
                else -> false
            }
            val guestSelectedTarget = when {
                guest.isSpectator -> null
                guestChannel == NightChatChannel.WEREWOLF -> if (isListeningOnly) null else nightWolfSelectedTargetId
                guestChannel == NightChatChannel.LOVER -> nightLoverSelectedTargetId
                else -> null
            }
            val guestSync = GuestSyncState(
                viewerPlayerId = guest.playerId,
                config = s.config,
                phase = s.phase,
                nightSubPhase = guest.nightSubPhase,
                day = s.day,
                players = s.players,
                logs = synchronized(guest.visibleLogs) { guest.visibleLogs.toList() },
                guestSeerResults = if (guest.isSpectator) s.allSeerResults else s.seerResultsByPlayer[guest.playerId].orEmpty(),
                guestPsychicResults = if (guest.isSpectator) s.allPsychicResults else s.psychicResultsByPlayer[guest.playerId].orEmpty(),
                guestGuardResults = if (guest.isSpectator) s.allGuardResults else s.guardResultsByPlayer[guest.playerId].orEmpty(),
                isAiThinking = s.isAiThinking,
                activeSpeakerName = s.activeSpeakerName,
                guestHasVoted = guest.hasVoted,
                isAutoChatEnabled = s.isAutoChatEnabled,
                winner = s.winner,
                isLearning = s.isLearning,
                latestGameLesson = s.latestGameLesson,
                latestGameTone = s.latestGameTone,
                mergedLearning = s.effectiveLearning,
                nightChatChannel = guestChannel,
                nightChatMessages = guestNightMsgs,
                nightTimerSeconds = if (guestChannel != null) nightTimerSec.get() else 0,
                nightExtensionUsed = guestExtUsed,
                nightSelectedTargetId = guestSelectedTarget,
                nightCanSelectTarget = !guest.isSpectator && guestChannel != null && !isListeningOnly && !(guestChannel == NightChatChannel.WEREWOLF && s.isFirstNightNoKill) && nightCanSelect.get(),
                nightVibrateTrigger = if (!guest.isSpectator && guestChannel != null && !isListeningOnly && !(guestChannel == NightChatChannel.WEREWOLF && s.isFirstNightNoKill)) nightVibrateSeq.get() else 0,
                isSpectator = guest.isSpectator,
                isOnlineMatchSession = s.isOnlineMatchSession
            )
            hostServer?.sendToClient(guest.connectionId, "STATE", MultiplayerCodec.encodeGuestState(guestSync))
        }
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
        val filtered = AiLearningLogic.filterTextForLearning(rawText).take(2400)
        if (filtered.length < 15) {
            _uiState.update {
                it.copy(errorMessage = "霊界での発言や雑談を除いた有効な議論ログが少なすぎます。昼の議論がある場面を観察させてね。")
            }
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
                    以下は「人狼オンライン」などの昼の議論ログです（霊界での発言やたわいもない雑談は除外済み）。
                    もし雑談や霊界の発言が残っていたら必ず無視して、戦術と口調を次の2行だけで出力してください。
                    ---
                    $filtered
                    ---
                    戦術: （人狼の立ち回り・CO・推理のコツを日本語1文、80文字以内）
                    口調: （プレイヤーたちの自然な言い回し・語尾・ツッコミ方の特徴を日本語1文、60文字以内）
                """.trimIndent()
                val extracted = try {
                    val raw = runSingleTurnStreaming(
                        targetEngine = currentEngine,
                        systemInstruction = "あなたは人狼の熟練コーチです。雑談や霊界発言は無視し、観戦ログから「戦術:」と「口調:」の2行だけを出力してください。",
                        userPrompt = prompt,
                        maxOutputTokens = 160,
                        onPartial = {}
                    )
                    AiLearningLogic.parseTacticAndTone(raw)
                } catch (_: Exception) {
                    AiLearningLogic.ExtractedLearning(null, null)
                }
                val tactic = extracted.tactic ?: AiLearningLogic.buildFallbackOnlineObservation(filtered)
                val tone = extracted.tone ?: AiLearningLogic.buildFallbackToneStyle(filtered)

                val updated = AiLearningLogic.addOnlineLesson(_uiState.value.learning, tactic, tone)
                learningStore.save(updated)
                val bannerText = buildString {
                    updated.lastReflection?.let { append("戦術: $it") }
                    updated.lastToneStyle?.let {
                        if (isNotEmpty()) append("\n")
                        append("口調: $it")
                    }
                }
                _uiState.update {
                    it.copy(
                        learning = updated,
                        isAnalyzingOnline = false,
                        onlineLearnResult = bannerText.ifBlank { updated.lastReflection }
                    )
                }
            }
        }
    }

    // --- Model Management ---

    fun selectModel(variant: GemmaModelVariant) {
        val state = _uiState.value
        if (variant.guestOnly) {
            if (!state.isGuest || !state.supportsGuestCoCompute) return
            if (!state.isGuestGemma31bEnabled) return
        } else {
            if (!state.canHostOrSolo) return
            if (variant == GemmaModelVariant.E4B && !state.isE4BSupported) return
        }
        if (state.selectedModel == variant &&
            (state.modelStatus is ModelStatus.Ready || state.modelStatus is ModelStatus.Loading)
        ) {
            return
        }
        cancelDownload()
        learningStore.saveSelectedModel(variant)
        _uiState.update { it.copy(selectedModel = variant, errorMessage = null) }
        checkAndLoadModel()
    }

    fun setGuestGemma31bEnabled(enabled: Boolean) {
        val state = _uiState.value
        if (!state.supportsGuestCoCompute) return
        learningStore.saveGuestGemma31bEnabled(enabled)
        _uiState.update {
            it.copy(
                isGuestGemma31bEnabled = enabled,
                selectedModel = if (enabled && it.ramTier == DeviceRamTier.GUEST_ONLY) {
                    GemmaModelVariant.G3_1B
                } else {
                    it.selectedModel
                },
                errorMessage = null
            )
        }
        if (enabled) {
            checkAndLoadModel()
        } else if (_uiState.value.selectedModel.guestOnly || _uiState.value.ramTier == DeviceRamTier.GUEST_ONLY) {
            cancelDownload()
            engineScope.launch {
                engineMutex.withLock { releaseEngineLocked() }
                _uiState.update { it.copy(modelStatus = ModelStatus.NotDownloaded, errorMessage = null) }
            }
            if (_uiState.value.isGuest && _uiState.value.isGuestConnected) {
                guestClient?.send(
                    "WORKER_READY",
                    JSONObject()
                        .put("ready", false)
                        .put("model", "")
                )
            }
        }
    }

    fun checkAndLoadModel() {
        val state = _uiState.value
        if (!state.canLoadGemma) return
        val variant = state.selectedModel
        if (variant.guestOnly && (!state.isGuest || !state.isGuestGemma31bEnabled)) {
            engineScope.launch {
                engineMutex.withLock { releaseEngineLocked() }
                _uiState.update { it.copy(modelStatus = ModelStatus.NotDownloaded, errorMessage = null) }
            }
            return
        }
        val context = getApplication<Application>()
        if (GemmaModelConfig.isModelAvailable(context, variant)) {
            loadEngine(
                modelPath = GemmaModelConfig.getModelFile(context, variant).absolutePath,
                backendType = state.selectedBackend,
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
        val state = _uiState.value
        if (!state.canLoadGemma) return
        val variant = state.selectedModel
        if (variant.guestOnly && (!state.isGuest || !state.isGuestGemma31bEnabled)) return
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
        if (!_uiState.value.canLoadGemma) return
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
                    val s = _uiState.value
                    onlineMatchmaker?.updateCanHost(!s.isSpectatorMode && s.canHostOrSolo)
                    if (s.isGuest && s.isGuestConnected && (!s.selectedModel.guestOnly || s.isGuestGemma31bEnabled)) {
                        guestClient?.send(
                            "WORKER_READY",
                            JSONObject()
                                .put("ready", true)
                                .put("model", s.selectedModel.id)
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
                        val s = _uiState.value
                        onlineMatchmaker?.updateCanHost(!s.isSpectatorMode && s.canHostOrSolo)
                        if (s.isGuest && s.isGuestConnected && (!s.selectedModel.guestOnly || s.isGuestGemma31bEnabled)) {
                            guestClient?.send(
                                "WORKER_READY",
                                JSONObject()
                                    .put("ready", true)
                                    .put("model", s.selectedModel.id)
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

    private fun handleGuestCoComputeRequest(
        reqId: String,
        systemInstruction: String,
        userPrompt: String,
        temperature: Double,
        maxOutputTokens: Int
    ) {
        engineScope.launch {
            val generated = engineMutex.withLock {
                val localEngine = engine ?: return@withLock ""
                try {
                    runSingleTurnStreaming(
                        targetEngine = localEngine,
                        systemInstruction = systemInstruction,
                        userPrompt = userPrompt,
                        temperature = temperature,
                        maxOutputTokens = maxOutputTokens,
                        enableLoopGuard = true,
                        onPartial = {}
                    )
                } catch (_: Exception) {
                    ""
                }
            }
            guestClient?.send(
                "COMPUTE_RES",
                JSONObject().apply {
                    put("reqId", reqId)
                    put("text", generated)
                }
            )
        }
    }

    private suspend fun generateWithWorkerOrLocal(
        systemInstruction: String,
        userPrompt: String,
        temperature: Double = 0.85,
        maxOutputTokens: Int = 80,
        preferWorker: Boolean = false
    ): String {
        if (preferWorker && _uiState.value.isHostMultiplayer) {
            val idleWorker = connectedGuests.values.firstOrNull { it.workerReady && !it.workerBusy }
            if (idleWorker != null) {
                idleWorker.workerBusy = true
                val reqId = "req_${computeReqSeq.getAndIncrement()}"
                val deferred = CompletableDeferred<String?>()
                pendingComputeRequests[reqId] = deferred
                hostServer?.sendToClient(
                    idleWorker.connectionId,
                    "COMPUTE_REQ",
                    JSONObject().apply {
                        put("reqId", reqId)
                        put("systemInstruction", systemInstruction)
                        put("userPrompt", userPrompt)
                        put("temperature", temperature)
                        put("maxOutputTokens", maxOutputTokens)
                    }
                )
                val remoteResult = withTimeoutOrNull(12_000L) { deferred.await() }
                pendingComputeRequests.remove(reqId)
                idleWorker.workerBusy = false
                if (!remoteResult.isNullOrBlank()) {
                    return remoteResult
                }
            }
        }
        return engineMutex.withLock {
            val localEngine = engine ?: return@withLock ""
            try {
                runSingleTurnStreaming(
                    targetEngine = localEngine,
                    systemInstruction = systemInstruction,
                    userPrompt = userPrompt,
                    temperature = temperature,
                    maxOutputTokens = maxOutputTokens,
                    enableLoopGuard = true,
                    onPartial = {}
                )
            } catch (_: Exception) {
                ""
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
        val isMultiHuman = state.isHostMultiplayer && connectedGuests.isNotEmpty()
        if (state.isHostMultiplayer && connectedGuests.isEmpty()) return

        hostAutoStartJob?.cancel()
        hostAutoStartJob = null
        dayMilestoneJob?.cancel()
        dayMilestoneJob = null
        aiVotePrecomputeJob?.cancel()
        aiVotePrecomputeJob = null
        stopAutoDiscussionLoop()
        stopNightChatJobs()
        connectedGuests.values.forEach { g ->
            g.visibleLogs.clear()
            g.hasVoted = false
            g.nightSubPhase = NightSubPhase.NONE
        }
        pendingHumanVotes.clear()
        precomputedAiVotes.clear()
        pendingSuspicionQueue.clear()
        pendingLynchOpinionAiIds.clear()
        lynchOpinionStartedThisDay.set(false)
        hostHasVoted = false

        val guestPairs = connectedGuests.values.filter { !it.isSpectator }.map { it.playerId to it.name }
        val players = WerewolfRoster.createPlayers(
            config = state.config,
            customAiNames = state.customCpuNames,
            hostName = state.myPlayerName,
            guestPlayers = guestPairs,
            spectatorHost = state.isSpectatorMode
        )
        aiComputeOwnerByPlayerId.clear()
        lastGuestWorkerSpeakerByConnId.clear()
        synchronized(sendingAiNamesLock) { activeSendingAiNames.clear() }
        val readyWorkerConnIds = connectedGuests.values
            .filter { it.workerReady }
            .map { it.connectionId }
        val assignedOwners = WerewolfRoster.assignAiComputeOwners(
            players = players,
            aiWorkerDeviceIds = readyWorkerConnIds
        )
        aiComputeOwnerByPlayerId.putAll(assignedOwners)

        val aiWolves = players.filter { !it.isHuman && it.role == Role.WEREWOLF }
        fakeSeerWolfId = if (state.config.safeSeerCount > 0 && aiWolves.isNotEmpty() && Random.nextFloat() < 0.25f) {
            aiWolves.random(Random).id
        } else {
            null
        }
        val aiMadman = players.firstOrNull { !it.isHuman && it.role.isMadmanRole }
        // Madman ALWAYS claims Seer or Psychic, with higher probability for Seer (~75%)
        madmanBluffRole = if (aiMadman != null) {
            when {
                state.config.safeSeerCount > 0 && state.config.safePsychicCount > 0 ->
                    if (Random.nextFloat() < 0.75f) Role.SEER else Role.PSYCHIC
                state.config.safeSeerCount > 0 ->
                    if (Random.nextFloat() < 0.85f) Role.SEER else Role.PSYCHIC
                state.config.safePsychicCount > 0 ->
                    if (Random.nextFloat() < 0.65f) Role.SEER else Role.PSYCHIC
                else ->
                    if (Random.nextFloat() < 0.75f) Role.SEER else Role.PSYCHIC
            }
        } else {
            null
        }
        madmanHasClaimed = false
        nightGuardTargetId = null
        nightCursedFoxId = null
        publicPsychicCoSpeakers.clear()
        seerBlackAccusedIds.clear()
        hasSeerBlackClaimOnAnyone = false
        firstNightCompleted = false
        seerCoPendingToday = false
        aiSeerHasClaimed = false
        aiSeerLastReportedDay = 0
        aiPsychicHasClaimed = false
        aiPsychicLastReportedDay = 0
        fakeSeerHasClaimed = false
        daySpeechCount = 0
        aiPrivateStances.clear()
        recentAiSpeechesById.clear()
        lastSpeakerId = null
        lastSpeechText = null
        pendingHumanReply.set(false)
        interruptForHuman.set(false)
        interruptForPhaseChange.set(false)

        val matchLearning = if (isMultiHuman) {
            rebuildMergedLearningLocked() ?: state.learning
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
                psychicResultsByPlayer = emptyMap(),
                guardResultsByPlayer = emptyMap(),
                nightChatChannel = null,
                nightChatMessages = emptyList(),
                nightTimerSeconds = 0,
                nightExtensionUsed = false,
                nightSelectedTargetId = null,
                nightCanSelectTarget = false,
                isAutoChatEnabled = true,
                isAiThinking = false,
                activeSpeakerName = null,
                myHasVoted = false,
                winner = null,
                mergedMatchLearning = if (isMultiHuman) matchLearning else null,
                isLearning = false,
                latestGameLesson = null,
                latestGameTone = null,
                errorMessage = null
            )
        }
        pushStateToGuest(force = true)

        if (state.config.hostMode == GameHostMode.FIRST_AI) {
            hostAutoStartJob = viewModelScope.launch {
                delay(3500L)
                if (_uiState.value.phase == GamePhase.ROLE_REVEAL) {
                    beginDayDiscussion()
                }
            }
        }
    }

    fun returnToStart() {
        hostAutoStartJob?.cancel()
        hostAutoStartJob = null
        dayMilestoneJob?.cancel()
        dayMilestoneJob = null
        aiVotePrecomputeJob?.cancel()
        aiVotePrecomputeJob = null
        stopNightChatJobs()
        if (_uiState.value.isGuest) {
            disconnectMultiplayer()
            _uiState.update {
                it.copy(
                    phase = GamePhase.START,
                    nightSubPhase = NightSubPhase.NONE,
                    players = emptyList(),
                    logs = emptyList(),
                    seerResultsByPlayer = emptyMap(),
                    psychicResultsByPlayer = emptyMap(),
                    guardResultsByPlayer = emptyMap(),
                    nightChatChannel = null,
                    nightChatMessages = emptyList(),
                    nightTimerSeconds = 0,
                    nightExtensionUsed = false,
                    nightSelectedTargetId = null,
                    nightCanSelectTarget = false,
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
        connectedGuests.values.forEach { g ->
            g.visibleLogs.clear()
            g.nightSubPhase = NightSubPhase.NONE
            g.hasVoted = false
        }
        _uiState.update {
            it.copy(
                phase = GamePhase.START,
                nightSubPhase = NightSubPhase.NONE,
                day = 1,
                players = emptyList(),
                logs = emptyList(),
                seerResultsByPlayer = emptyMap(),
                psychicResultsByPlayer = emptyMap(),
                guardResultsByPlayer = emptyMap(),
                nightChatChannel = null,
                nightChatMessages = emptyList(),
                nightTimerSeconds = 0,
                nightExtensionUsed = false,
                nightSelectedTargetId = null,
                nightCanSelectTarget = false,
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
        hostAutoStartJob?.cancel()
        hostAutoStartJob = null
        val state = _uiState.value
        if (state.phase == GamePhase.DAY_DISCUSSION || state.phase == GamePhase.NIGHT_ACTION) return
        val config = state.config

        val shouldStartFirstNight = WerewolfRoster.shouldStartFromFirstNight(
            multiplayerMode = state.multiplayerMode,
            isOnlineMatchSession = state.isOnlineMatchSession
        )
        if (state.phase == GamePhase.ROLE_REVEAL && state.day == 1 && !firstNightCompleted && shouldStartFirstNight) {
            firstNightCompleted = true
            val humanCount = state.players.count { it.isHuman }
            val modeLabel = if (state.isHostMultiplayer) {
                "（${humanCount}人＋AI ${config.safeTotalPlayers - humanCount}人）"
            } else {
                ""
            }
            appendPublicLog(
                type = LogEntryType.SYSTEM,
                text = "1日目の夜から始まります！$modeLabel（${config.safeTotalPlayers}人村 / ${config.roleSummary()}）\n※初日の夜は人狼による襲撃はありません。"
            )
            engineScope.launch {
                engineMutex.withLock {
                    val currentEngine = engine ?: return@withLock
                    val snap = _uiState.value
                    if (snap.phase == GamePhase.ROLE_REVEAL) {
                        enterNightPhaseLocked(
                            currentEngine = currentEngine,
                            updatedPlayers = snap.players,
                            day = 1
                        )
                    }
                }
            }
            return
        }
        daySpeechCount = 0
        resetDayDiscussionTimer()
        val humanCount = state.players.count { it.isHuman }
        val modeLabel = if (state.isHostMultiplayer) {
            "（${humanCount}人＋AI ${config.safeTotalPlayers - humanCount}人）"
        } else {
            ""
        }
        val hostLabel = if (config.hostMode == GameHostMode.FIRST_AI) {
            "\n司会進行ホスト: ${state.gameHostName}（AIの1人目）"
        } else {
            ""
        }
        appendPublicLog(
            type = LogEntryType.SYSTEM,
            text = "${state.day}日目の昼になったよ！$modeLabel（${config.safeTotalPlayers}人村 / ${config.roleSummary()}）$hostLabel\nいつでも割り込んで発言OK！"
        )
        interruptForPhaseChange.set(false)
        setAllGuestsNightSubPhase(NightSubPhase.NONE)
        _uiState.update { it.copy(phase = GamePhase.DAY_DISCUSSION, nightSubPhase = NightSubPhase.NONE) }
        pushStateToGuest(force = true)
        ensureAutoDiscussionLoop()
    }

    private fun findGuestByPlayerId(playerId: String): ConnectedGuest? {
        return connectedGuests.values.firstOrNull { it.playerId == playerId }
    }

    private fun setAllGuestsNightSubPhase(subPhase: NightSubPhase) {
        connectedGuests.values.forEach { it.nightSubPhase = subPhase }
    }

    private fun setGuestNightSubPhase(playerId: String, subPhase: NightSubPhase) {
        findGuestByPlayerId(playerId)?.nightSubPhase = subPhase
    }

    private fun appendPrivateLogForPlayer(playerId: String, entry: GameLogEntry) {
        if (playerId == WerewolfRoster.HOST_PLAYER_ID) {
            _uiState.update { it.copy(logs = it.logs + entry) }
        } else {
            val guest = findGuestByPlayerId(playerId) ?: return
            guest.visibleLogs.add(entry)
            hostServer?.sendToClient(guest.connectionId, "LOG_UPSERT", MultiplayerCodec.encodeLogUpsert(entry))
        }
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
        daySpeechCount++
        trackPublicClaims(speakerId, text, state.players)
        WerewolfRoster.detectSuspicionQuestion(text, state.players)?.let { match ->
            if (match.addressedAiIds.isNotEmpty()) {
                match.addressedAiIds.forEach { targetId ->
                    pendingSuspicionQueue.add(targetId to match.questionText)
                }
            } else {
                pendingSuspicionQueue.add(null to match.questionText)
            }
        }
        lastSpeakerId = speakerId
        lastSpeechText = text
        // Do NOT cancel in-progress AI generation; let AI finish and reply on next turn.
        pendingHumanReply.set(true)

        ensureAutoDiscussionLoop()
    }

    private fun stopAutoDiscussionLoop() {
        autoDiscussionJob?.cancel()
        autoDiscussionJob = null
        guestWorkerDiscussionJobs.values.forEach { it.cancel() }
        guestWorkerDiscussionJobs.clear()
        clearSendingAiStatus()
    }

    private fun markAiSending(aiName: String) {
        val snapshot = synchronized(sendingAiNamesLock) {
            activeSendingAiNames.add(aiName)
            activeSendingAiNames.toSet()
        }
        _uiState.update {
            it.copy(
                isAiThinking = snapshot.isNotEmpty(),
                sendingAiNames = snapshot,
                activeSpeakerName = snapshot.firstOrNull(),
                errorMessage = null
            )
        }
        broadcastAiStatus(snapshot)
    }

    private fun unmarkAiSending(aiName: String) {
        val snapshot = synchronized(sendingAiNamesLock) {
            activeSendingAiNames.remove(aiName)
            activeSendingAiNames.toSet()
        }
        _uiState.update {
            it.copy(
                isAiThinking = snapshot.isNotEmpty(),
                sendingAiNames = snapshot,
                activeSpeakerName = snapshot.firstOrNull()
            )
        }
        broadcastAiStatus(snapshot)
    }

    private fun clearSendingAiStatus() {
        val snapshot = synchronized(sendingAiNamesLock) {
            activeSendingAiNames.clear()
            emptySet<String>()
        }
        _uiState.update {
            it.copy(
                isAiThinking = false,
                sendingAiNames = snapshot,
                activeSpeakerName = null
            )
        }
        broadcastAiStatus(snapshot)
    }

    private fun broadcastAiStatus(sendingNames: Set<String>) {
        if (connectedGuests.isEmpty()) return
        val arr = org.json.JSONArray()
        sendingNames.forEach { arr.put(it) }
        hostServer?.broadcast("AI_STATUS", JSONObject().put("sendingNames", arr))
    }

    private suspend fun interruptibleDelay(totalMs: Long) {
        var remaining = totalMs
        while (remaining > 0L) {
            if (_uiState.value.phase != GamePhase.DAY_DISCUSSION) return
            if (pendingHumanReply.get() ||
                pendingSuspicionQueue.isNotEmpty() ||
                pendingLynchOpinionAiIds.isNotEmpty() ||
                interruptForPhaseChange.get()
            ) {
                return
            }
            val step = minOf(100L, remaining)
            delay(step)
            remaining -= step
        }
    }

    private enum class DayCoKind { SEER, PSYCHIC, MADMAN, FAKE_SEER_WOLF }

    private fun ensureGuestWorkerDiscussionLoops() {
        if (!_uiState.value.isHostMultiplayer) return
        val readyWorkers = connectedGuests.values.filter { it.workerReady }
        for (worker in readyWorkers) {
            val connId = worker.connectionId
            if (guestWorkerDiscussionJobs[connId]?.isActive == true) continue
            val assignedIds = aiComputeOwnerByPlayerId.entries
                .filter { it.value == connId }
                .map { it.key }
                .toSet()
            if (assignedIds.isEmpty()) continue

            guestWorkerDiscussionJobs[connId] = viewModelScope.launch {
                // Slight initial offset so host & guest don't land on the exact same millisecond
                delay(Random.nextLong(600L, 1400L))
                while (isActive) {
                    val state = _uiState.value
                    if (state.phase != GamePhase.DAY_DISCUSSION) break
                    val liveWorker = connectedGuests[connId]
                    if (liveWorker == null || !liveWorker.workerReady) break
                    if (!state.isAutoChatEnabled && !pendingHumanReply.get()) {
                        delay(250L)
                        continue
                    }
                    val ownedAliveAis = state.players.filter { !it.isHuman && it.isAlive && it.id in assignedIds }
                    if (ownedAliveAis.isEmpty()) {
                        delay(500L)
                        continue
                    }

                    val speaker = WerewolfRoster.pickNextSpeaker(
                        aliveAis = ownedAliveAis,
                        lastSpeakerId = lastGuestWorkerSpeakerByConnId[connId],
                        recentText = lastSpeechText
                    ) ?: break

                    val awaitingHostMandatoryCo = state.day >= 2 && (
                        (speaker.role == Role.SEER && (!aiSeerHasClaimed || state.seerResultsByPlayer[speaker.id]?.lastOrNull()?.let { aiSeerLastReportedDay < it.day } == true)) ||
                            (speaker.role.isMadmanRole && !madmanHasClaimed && madmanBluffRole != null)
                        )
                    if (awaitingHostMandatoryCo) {
                        delay(400L)
                        continue
                    }

                    val pacing = WerewolfRoster.computeNextSpeechPacing(
                        recentText = lastSpeechText,
                        nextSpeaker = speaker
                    )
                    interruptibleDelay(pacing.delayMs)
                    if (_uiState.value.phase != GamePhase.DAY_DISCUSSION) break
                    if (liveWorker.workerBusy) {
                        delay(300L)
                        continue
                    }
                    executeGuestWorkerAiSpeech(connId, speaker)
                    lastGuestWorkerSpeakerByConnId[connId] = speaker.id
                }
            }
        }
    }

    private suspend fun executeGuestWorkerAiSpeech(connId: String, ai: Player) {
        val state = _uiState.value
        if (state.phase != GamePhase.DAY_DISCUSSION) return
        val worker = connectedGuests[connId] ?: return
        if (!worker.workerReady || worker.workerBusy) return
        if (!state.players.any { it.id == ai.id && it.isAlive }) return

        val aliasMapper = PromptAliasMapper.create(state.players)
        val systemPrompt = buildAiSystemPrompt(ai, state, aliasMapper)
        val userPrompt = buildDiscussionPrompt(
            ai = ai,
            state = state,
            aliasMapper = aliasMapper,
            isQuickInterjection = false
        )

        worker.workerBusy = true
        markAiSending(ai.name)
        var raw = ""
        try {
            val reqId = "req_${computeReqSeq.getAndIncrement()}"
            val deferred = CompletableDeferred<String?>()
            pendingComputeRequests[reqId] = deferred
            hostServer?.sendToClient(
                connId,
                "COMPUTE_REQ",
                JSONObject().apply {
                    put("reqId", reqId)
                    put("systemInstruction", systemPrompt)
                    put("userPrompt", userPrompt)
                    put("temperature", ai.thinkingProfile.temperature)
                    put("maxOutputTokens", 70)
                }
            )
            val remoteResult = withTimeoutOrNull(18_000L) { deferred.await() }
            pendingComputeRequests.remove(reqId)
            raw = remoteResult.orEmpty()
        } catch (_: Exception) {
            raw = ""
        } finally {
            worker.workerBusy = false
            unmarkAiSending(ai.name)
        }

        if (_uiState.value.phase != GamePhase.DAY_DISCUSSION) return
        val loopCleaned = RepetitionDetector.detectIntraTurnLoop(raw).cleanText.trim()
        val philosophyCheck = RepetitionDetector.detectOffTopicPhilosophy(loopCleaned)
        val displayCleaned = aliasMapper.toDisplayText(philosophyCheck.cleanText).trim()
        val finalText = if (displayCleaned.isEmpty() || philosophyCheck.isLooping) {
            buildFallbackVarietySpeech(ai, _uiState.value)
        } else {
            val ownRecent = recentAiSpeechesById[ai.id].orEmpty()
            val villageRecent = _uiState.value.logs
                .filter { it.type == LogEntryType.SPEECH && it.text.isNotBlank() }
                .takeLast(4)
                .map { it.text }
            if (RepetitionDetector.isCrossTurnRepetition(displayCleaned, ownRecent, villageRecent)) {
                buildFallbackVarietySpeech(ai, _uiState.value)
            } else {
                displayCleaned
            }
        }.let { RepetitionDetector.clampConciseSpeech(it, maxSentences = 2, maxChars = 85) }

        if (finalText.isNotEmpty() && _uiState.value.phase == GamePhase.DAY_DISCUSSION) {
            appendPublicLog(
                type = LogEntryType.SPEECH,
                speakerName = ai.name,
                speakerId = ai.id,
                text = finalText
            )
            trackPublicClaims(ai.id, finalText, _uiState.value.players)
            updateAiPrivateStance(ai, finalText, _uiState.value)
            val ownHistory = recentAiSpeechesById.getOrPut(ai.id) { mutableListOf() }
            ownHistory.add(finalText)
            while (ownHistory.size > 3) ownHistory.removeAt(0)
            daySpeechCount++
            lastSpeakerId = ai.id
            lastSpeechText = finalText
        }
    }

    private fun ensureAutoDiscussionLoop() {
        ensureGuestWorkerDiscussionLoops()
        if (autoDiscussionJob?.isActive == true) return
        autoDiscussionJob = viewModelScope.launch {
            var isFirstTurnOfDay = true
            while (isActive) {
                val state = _uiState.value
                if (state.phase != GamePhase.DAY_DISCUSSION) break

                val humanJustSpoke = pendingHumanReply.get()
                val hasUrgentQueue = pendingSuspicionQueue.isNotEmpty() || pendingLynchOpinionAiIds.isNotEmpty()
                val shouldSpeak = state.isAutoChatEnabled || humanJustSpoke || hasUrgentQueue
                if (!shouldSpeak) {
                    delay(200)
                    continue
                }

                val allAliveAis = state.players.filter { !it.isHuman && it.isAlive }
                val aliveAis = allAliveAis.filter { ai ->
                    val owner = aiComputeOwnerByPlayerId[ai.id] ?: WerewolfRoster.HOST_DEVICE_ID
                    owner == WerewolfRoster.HOST_DEVICE_ID || connectedGuests[owner]?.workerReady != true
                }.ifEmpty { allAliveAis }
                if (aliveAis.isEmpty()) {
                    delay(300)
                    continue
                }

                // Mandatory Day 2+ COs MUST be evaluated across allAliveAis (including guest co-compute AIs)
                val aiSeer = allAliveAis.firstOrNull { it.role == Role.SEER }
                val latestSeerResult = aiSeer?.let { state.seerResultsByPlayer[it.id]?.lastOrNull() }
                val needsMandatorySeerCo = state.day >= 2 &&
                    aiSeer != null &&
                    (!aiSeerHasClaimed || (latestSeerResult != null && aiSeerLastReportedDay < latestSeerResult.day))

                val aiPsychic = allAliveAis.firstOrNull { it.role == Role.PSYCHIC }
                val latestPsychicResult = aiPsychic?.let { state.psychicResultsByPlayer[it.id]?.lastOrNull() }
                val psychicCoReason = if (aiPsychic != null) {
                    WerewolfRoster.shouldPsychicCoNow(
                        day = state.day,
                        alreadyClaimed = aiPsychicHasClaimed,
                        lastReportedDay = aiPsychicLastReportedDay,
                        latestResult = latestPsychicResult,
                        hasCounterPsychicClaim = publicPsychicCoSpeakers.any { it != aiPsychic.id },
                        isTargetedByBlackOrHeavySuspicion = aiPsychic.id in seerBlackAccusedIds,
                        hasHunterInGame = state.config.safeHunterCount > 0,
                        hasSeerBlackClaimOnAnyone = hasSeerBlackClaimOnAnyone,
                        daySpeechCount = daySpeechCount
                    )
                } else {
                    PsychicCoReason.NONE
                }
                val needsMandatoryPsychicReport = psychicCoReason != PsychicCoReason.NONE

                // Madman MUST wait until Day 2+ to CO (never Day 1)
                val aiMadman = allAliveAis.firstOrNull { it.role.isMadmanRole }
                val needsMandatoryMadmanCo = state.day >= 2 &&
                    aiMadman != null &&
                    !madmanHasClaimed &&
                    madmanBluffRole != null

                val aiFakeSeerWolf = fakeSeerWolfId?.let { wolfId ->
                    allAliveAis.firstOrNull { it.id == wolfId }
                }
                val needsFakeSeerWolfCo = state.day >= 2 &&
                    seerCoPendingToday &&
                    aiFakeSeerWolf != null &&
                    !fakeSeerHasClaimed

                val isHostAiOpening = state.config.hostMode == GameHostMode.FIRST_AI &&
                    state.day == 1 &&
                    daySpeechCount == 0 &&
                    aliveAis.any { it.id == WerewolfRoster.FIRST_AI_ID }

                // Priority 1: Specific suspicion Q&A from human ("〇〇、誰が怪しい？")
                val suspicionTask = if (!isHostAiOpening) pendingSuspicionQueue.poll() else null
                val suspicionSpeaker = suspicionTask?.let { (targetAiId, _) ->
                    if (targetAiId != null) {
                        aliveAis.firstOrNull { it.id == targetAiId }
                    } else {
                        WerewolfRoster.pickNextSpeaker(aliveAis, lastSpeakerId, lastSpeechText)
                    }
                }

                // Priority 2: 3-minute mark lynch opinion round (each living AI gives their pick)
                var lynchOpinionSpeaker: Player? = null
                if (suspicionSpeaker == null && !isHostAiOpening) {
                    while (pendingLynchOpinionAiIds.isNotEmpty()) {
                        val nextId = pendingLynchOpinionAiIds.poll() ?: break
                        val candidate = aliveAis.firstOrNull { it.id == nextId }
                        if (candidate != null) {
                            lynchOpinionSpeaker = candidate
                            break
                        }
                    }
                }

                // Priority 3: Day 2+ CO candidates in RANDOM order
                val coCandidates = buildList<Pair<Player, DayCoKind>> {
                    if (needsMandatorySeerCo && aiSeer != null) add(aiSeer to DayCoKind.SEER)
                    if (needsMandatoryPsychicReport && aiPsychic != null) add(aiPsychic to DayCoKind.PSYCHIC)
                    if (needsMandatoryMadmanCo && aiMadman != null) add(aiMadman to DayCoKind.MADMAN)
                    if (needsFakeSeerWolfCo && aiFakeSeerWolf != null) add(aiFakeSeerWolf to DayCoKind.FAKE_SEER_WOLF)
                }
                val pickedCo = if (!isHostAiOpening && suspicionSpeaker == null && lynchOpinionSpeaker == null) {
                    coCandidates.randomOrNull(Random)
                } else {
                    null
                }
                if (pickedCo?.second == DayCoKind.FAKE_SEER_WOLF) {
                    seerCoPendingToday = false
                }

                val speaker = when {
                    isHostAiOpening -> aliveAis.first { it.id == WerewolfRoster.FIRST_AI_ID }
                    suspicionSpeaker != null -> suspicionSpeaker
                    lynchOpinionSpeaker != null -> lynchOpinionSpeaker
                    pickedCo != null -> pickedCo.first
                    else -> {
                        WerewolfRoster.pickNextSpeaker(
                            aliveAis = aliveAis,
                            lastSpeakerId = lastSpeakerId,
                            recentText = lastSpeechText
                        )
                    }
                } ?: break

                val isSuspicionTurn = suspicionSpeaker != null
                val isLynchOpinionTurn = lynchOpinionSpeaker != null
                val isMandatoryCoTurn = pickedCo != null
                val pacing = WerewolfRoster.computeNextSpeechPacing(
                    recentText = lastSpeechText,
                    nextSpeaker = speaker
                )

                if (isSuspicionTurn) {
                    delay(350L)
                    if (_uiState.value.phase != GamePhase.DAY_DISCUSSION) break
                } else if (isLynchOpinionTurn) {
                    delay(450L)
                    if (_uiState.value.phase != GamePhase.DAY_DISCUSSION) break
                } else if (!isFirstTurnOfDay && !humanJustSpoke) {
                    interruptibleDelay(pacing.delayMs)
                    if (_uiState.value.phase != GamePhase.DAY_DISCUSSION) break
                    if (pendingHumanReply.get() ||
                        pendingSuspicionQueue.isNotEmpty() ||
                        pendingLynchOpinionAiIds.isNotEmpty()
                    ) {
                        continue
                    }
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
                    isQuickInterjection = pacing.isQuickInterjection || isMandatoryCoTurn || isSuspicionTurn || isLynchOpinionTurn,
                    isMandatorySeerCoTurn = pickedCo?.second == DayCoKind.SEER,
                    isMandatoryPsychicReportTurn = pickedCo?.second == DayCoKind.PSYCHIC,
                    psychicCoReason = if (pickedCo?.second == DayCoKind.PSYCHIC) psychicCoReason else PsychicCoReason.NONE,
                    isMandatoryMadmanCoTurn = pickedCo?.second == DayCoKind.MADMAN,
                    isHostOpeningTurn = isHostAiOpening,
                    suspicionQuestionText = if (isSuspicionTurn) suspicionTask?.second else null,
                    isLynchOpinionTurn = isLynchOpinionTurn
                )
            }
        }
    }

    /**
     * Starts the dawn day-discussion milestone timer:
     * - At 3:00 (180s): prompts every living AI to give their opinion on who to lynch.
     * - At 3:30 (210s): forcibly moves to voting (regardless of host mode).
     */
    private fun resetDayDiscussionTimer() {
        dayDiscussionStartMs = System.currentTimeMillis()
        pendingSuspicionQueue.clear()
        pendingLynchOpinionAiIds.clear()
        lynchOpinionStartedThisDay.set(false)
        dayMilestoneJob?.cancel()
        dayMilestoneJob = viewModelScope.launch {
            delay(180_000L)
            val atThreeMin = _uiState.value
            if (atThreeMin.phase == GamePhase.DAY_DISCUSSION && lynchOpinionStartedThisDay.compareAndSet(false, true)) {
                val aiIds = atThreeMin.players
                    .filter { !it.isHuman && it.isAlive }
                    .map { it.id }
                    .shuffled(Random)
                pendingLynchOpinionAiIds.addAll(aiIds)
                appendPublicLog(
                    type = LogEntryType.SYSTEM,
                    text = "⏰ 議論開始から3分が経過しました！それぞれ誰を吊るべきか意見を出します（あと30秒で強制投票）。"
                )
                ensureAutoDiscussionLoop()
            }

            delay(30_000L)
            val atThreeHalfMin = _uiState.value
            if (atThreeHalfMin.phase == GamePhase.DAY_DISCUSSION) {
                appendPublicLog(
                    type = LogEntryType.SYSTEM,
                    text = "⏰ 議論開始から3分半が経過しました！強制的に投票へ移ります。"
                )
                moveToVoting()
            }
        }
    }

    private suspend fun executeSingleAiSpeech(
        ai: Player,
        isQuickInterjection: Boolean,
        isMandatorySeerCoTurn: Boolean = false,
        isMandatoryPsychicReportTurn: Boolean = false,
        psychicCoReason: PsychicCoReason = PsychicCoReason.NONE,
        isMandatoryMadmanCoTurn: Boolean = false,
        isHostOpeningTurn: Boolean = false,
        suspicionQuestionText: String? = null,
        isLynchOpinionTurn: Boolean = false
    ) {
        engineScope.launch {
            engineMutex.withLock {
                val currentEngine = engine ?: return@withLock
                val state = _uiState.value
                if (state.phase != GamePhase.DAY_DISCUSSION) return@withLock
                if (!state.players.any { it.id == ai.id && it.isAlive }) return@withLock

                val aliasMapper = PromptAliasMapper.create(state.players)
                val isMandatoryCo = isMandatorySeerCoTurn || isMandatoryPsychicReportTurn || isMandatoryMadmanCoTurn

                // Show only "送信中" until the AI message is completely finalized (no streaming draft text)
                markAiSending(ai.name)

                var generated = ""
                var wasInterrupted = false
                try {
                    val systemPrompt = buildAiSystemPrompt(ai, _uiState.value, aliasMapper)
                    val userPrompt = buildDiscussionPrompt(
                        ai = ai,
                        state = _uiState.value,
                        aliasMapper = aliasMapper,
                        isQuickInterjection = isQuickInterjection,
                        isMandatorySeerCoTurn = isMandatorySeerCoTurn,
                        isMandatoryPsychicReportTurn = isMandatoryPsychicReportTurn,
                        psychicCoReason = psychicCoReason,
                        isMandatoryMadmanCoTurn = isMandatoryMadmanCoTurn,
                        isHostOpeningTurn = isHostOpeningTurn,
                        suspicionQuestionText = suspicionQuestionText,
                        isLynchOpinionTurn = isLynchOpinionTurn
                    )
                    generated = runSingleTurnStreaming(
                        targetEngine = currentEngine,
                        systemInstruction = systemPrompt,
                        userPrompt = userPrompt,
                        temperature = ai.thinkingProfile.temperature,
                        maxOutputTokens = if (isMandatoryCo || suspicionQuestionText != null || isLynchOpinionTurn) 95 else 75,
                        enableLoopGuard = true,
                        onPartial = {}
                    )
                } catch (_: CancellationException) {
                    wasInterrupted = true
                } catch (e: Exception) {
                    wasInterrupted = interruptForPhaseChange.get()
                    if (!wasInterrupted) {
                        _uiState.update { it.copy(errorMessage = "AI発言エラー: ${e.message ?: "不明なエラー"}") }
                    }
                } finally {
                    val interruptedNow = wasInterrupted || interruptForPhaseChange.get()
                    val loopCleaned = RepetitionDetector.detectIntraTurnLoop(generated).cleanText.trim()
                    val philosophyCheck = RepetitionDetector.detectOffTopicPhilosophy(loopCleaned)
                    val displayCleaned = aliasMapper.toDisplayText(philosophyCheck.cleanText).trim()

                    if (displayCleaned.isEmpty() && interruptedNow && !isMandatoryCo &&
                        suspicionQuestionText == null && !isLynchOpinionTurn
                    ) {
                        unmarkAiSending(ai.name)
                    } else {
                        var candidateText = when {
                            displayCleaned.isEmpty() || philosophyCheck.isLooping ->
                                buildFallbackVarietySpeech(ai, _uiState.value)
                            interruptedNow -> "$displayCleaned…"
                            else -> displayCleaned
                        }

                        // Cross-turn anti-parrot & anti-philosophy guard
                        if (!interruptedNow && !isMandatoryCo && suspicionQuestionText == null && !isLynchOpinionTurn) {
                            val ownRecent = recentAiSpeechesById[ai.id].orEmpty()
                            val villageRecent = _uiState.value.logs
                                .filter { it.type == LogEntryType.SPEECH && it.text.isNotBlank() }
                                .takeLast(4)
                                .map { it.text }

                            if (RepetitionDetector.isCrossTurnRepetition(candidateText, ownRecent, villageRecent) ||
                                RepetitionDetector.detectOffTopicPhilosophy(candidateText).isLooping
                            ) {
                                val others = _uiState.value.alivePlayers.filter { it.id != ai.id }
                                val focusPlayer = others.randomOrNull(Random)
                                val focusPromptName = focusPlayer?.let { aliasMapper.promptNameOf(it) } ?: "他の人"
                                val retryText = try {
                                    val systemPrompt = buildAiSystemPrompt(ai, _uiState.value, aliasMapper)
                                    val antiRepeatPrompt = buildDiscussionPrompt(
                                        ai = ai,
                                        state = _uiState.value,
                                        aliasMapper = aliasMapper,
                                        isQuickInterjection = isQuickInterjection
                                    ) + "\n【重要】同じ発言や「空気」「何」などの抽象論は禁止！必ず具体的な生存者（${focusPromptName}など）の発言や投票先について短く新しく話して。"
                                    val retryRaw = runSingleTurnStreaming(
                                        targetEngine = currentEngine,
                                        systemInstruction = systemPrompt,
                                        userPrompt = antiRepeatPrompt,
                                        temperature = (ai.thinkingProfile.temperature + 0.10).coerceAtMost(1.1),
                                        maxOutputTokens = 75,
                                        enableLoopGuard = true,
                                        onPartial = {}
                                    )
                                    val retryChecked = RepetitionDetector.detectOffTopicPhilosophy(
                                        RepetitionDetector.detectIntraTurnLoop(retryRaw).cleanText
                                    )
                                    if (retryChecked.isLooping) "" else aliasMapper.toDisplayText(retryChecked.cleanText).trim()
                                } catch (_: Exception) {
                                    ""
                                }
                                candidateText = if (retryText.isNotEmpty() &&
                                    !RepetitionDetector.isCrossTurnRepetition(retryText, ownRecent, villageRecent)
                                ) {
                                    retryText
                                } else {
                                    buildFallbackVarietySpeech(ai, _uiState.value, focusPlayer)
                                }
                            }
                        }

                        candidateText = RepetitionDetector.clampConciseSpeech(
                            text = candidateText,
                            maxSentences = 2,
                            maxChars = if (isMandatoryCo) 90 else 80
                        )

                        val rawFinalText = when {
                            suspicionQuestionText != null -> {
                                WerewolfRoster.ensureSuspicionAnswer(
                                    rawSpeech = candidateText,
                                    speakerId = ai.id,
                                    alivePlayers = _uiState.value.alivePlayers
                                )
                            }
                            isLynchOpinionTurn -> {
                                WerewolfRoster.ensureLynchOpinionSpeech(
                                    rawSpeech = candidateText,
                                    speakerId = ai.id,
                                    alivePlayers = _uiState.value.alivePlayers
                                )
                            }
                            isMandatorySeerCoTurn && ai.role == Role.SEER -> {
                                val latestResult = _uiState.value.seerResultsByPlayer[ai.id]?.lastOrNull()
                                aiSeerHasClaimed = true
                                if (latestResult != null) {
                                    aiSeerLastReportedDay = latestResult.day
                                }
                                WerewolfRoster.ensureSeerCoSpeech(candidateText, latestResult)
                            }
                            isMandatoryPsychicReportTurn && ai.role == Role.PSYCHIC -> {
                                val latestResult = _uiState.value.psychicResultsByPlayer[ai.id]?.lastOrNull()
                                val wasClaimed = aiPsychicHasClaimed
                                aiPsychicHasClaimed = true
                                if (latestResult != null) {
                                    aiPsychicLastReportedDay = latestResult.day
                                }
                                WerewolfRoster.ensurePsychicCoSpeech(candidateText, latestResult, wasClaimed)
                            }
                            isMandatoryMadmanCoTurn && ai.role.isMadmanRole -> {
                                madmanHasClaimed = true
                                ensureMadmanCoSpeech(
                                    rawSpeech = candidateText,
                                    bluffRole = madmanBluffRole ?: Role.SEER,
                                    alivePlayers = _uiState.value.alivePlayers,
                                    aiId = ai.id,
                                    day = _uiState.value.day
                                )
                            }
                            else -> {
                                if (ai.id == fakeSeerWolfId &&
                                    (candidateText.contains("占い師") || candidateText.contains("占いCO") || candidateText.contains("占った"))
                                ) {
                                    fakeSeerHasClaimed = true
                                }
                                if (ai.role.isMadmanRole &&
                                    (candidateText.contains("占いCO") || candidateText.contains("私が占い") ||
                                        candidateText.contains("霊能CO") || candidateText.contains("私が霊能"))
                                ) {
                                    madmanHasClaimed = true
                                }
                                candidateText
                            }
                        }

                        val finalText = RepetitionDetector.clampConciseSpeech(
                            text = rawFinalText,
                            maxSentences = if (isMandatoryCo) 3 else 2,
                            maxChars = if (isMandatoryCo) 115 else 85
                        )
                        if (finalText.isNotEmpty()) {
                            appendPublicLog(
                                type = LogEntryType.SPEECH,
                                speakerName = ai.name,
                                speakerId = ai.id,
                                text = finalText
                            )
                        }
                        unmarkAiSending(ai.name)
                        trackPublicClaims(ai.id, finalText, _uiState.value.players)
                        updateAiPrivateStance(ai, finalText, _uiState.value)
                        if (!interruptedNow && finalText.isNotEmpty()) {
                            val ownHistory = recentAiSpeechesById.getOrPut(ai.id) { mutableListOf() }
                            ownHistory.add(finalText)
                            while (ownHistory.size > 3) ownHistory.removeAt(0)
                            daySpeechCount++
                            lastSpeakerId = ai.id
                            lastSpeechText = finalText
                        }
                    }
                }
            }
        }.join()
    }

    private fun ensureMadmanCoSpeech(
        rawSpeech: String,
        bluffRole: Role,
        alivePlayers: List<Player>,
        aiId: String,
        day: Int
    ): String {
        val cleaned = rawSpeech.trim()
        val others = alivePlayers.filter { it.id != aiId }
        val sampleTarget = others.randomOrNull(Random)?.name ?: "みんな"
        return if (bluffRole == Role.PSYCHIC) {
            val hasPsychicCo = cleaned.contains("霊能") || cleaned.contains("霊媒")
            if (hasPsychicCo && cleaned.isNotEmpty()) {
                cleaned
            } else {
                "ここで霊能COするね！僕が霊能者だよ。$cleaned".trim()
            }
        } else {
            val hasSeerCo = cleaned.contains("占い")
            if (hasSeerCo && cleaned.isNotEmpty()) {
                cleaned
            } else if (day >= 2) {
                "占いCO！僕が占い師だよ。昨夜${sampleTarget}を占ったら白（人間）だったよ！"
            } else {
                "最初に言っておくね、占いCO！僕が占い師だよ。怪しい人をしっかり見ていくよ。"
            }
        }
    }

    private fun trackPublicClaims(speakerId: String, text: String, players: List<Player>) {
        if (text.contains("霊能CO") || text.contains("私が霊能") || text.contains("霊能者だよ") ||
            text.contains("霊能者です") || text.contains("私が霊媒")
        ) {
            publicPsychicCoSpeakers.add(speakerId)
        }
        val claimsBlack = text.contains("黒") || text.contains("人狼だった") || text.contains("人狼だ")
        if (claimsBlack) {
            val mentionedTargets = players.filter { it.id != speakerId && text.contains(it.name) }
            if (mentionedTargets.isNotEmpty()) {
                hasSeerBlackClaimOnAnyone = true
                mentionedTargets.forEach { seerBlackAccusedIds.add(it.id) }
            }
        }
    }

    private fun buildFallbackVarietySpeech(
        ai: Player,
        state: WerewolfUiState,
        preferredTarget: Player? = null
    ): String {
        val target = preferredTarget
            ?: state.alivePlayers.filter { it.id != ai.id }.randomOrNull(Random)
        val targetName = target?.name ?: "みんな"
        val templates = listOf(
            "${targetName}って今のところどう見てるの？理由も聞いてみたいな。",
            "ちょっと視点変えようよ。${targetName}がさっき誰を怪しんでたか気になるんだよね。",
            "うーん、まだ決定打がないね。${targetName}は誰が一番怪しいと思う？",
            "冷静に整理すると、${targetName}の意見ももう少し聞いてから投票したいかな。"
        )
        return templates.random(Random)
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

    private fun updatePublicLogEntry(
        id: Long,
        text: String,
        isStreaming: Boolean,
        broadcastToGuests: Boolean = false
    ) {
        var updatedEntry: GameLogEntry? = null
        connectedGuests.values.forEach { g ->
            synchronized(g.visibleLogs) {
                val gIdx = g.visibleLogs.indexOfFirst { it.id == id }
                if (gIdx >= 0) {
                    val next = g.visibleLogs[gIdx].copy(text = text, isStreaming = isStreaming)
                    g.visibleLogs[gIdx] = next
                    if (updatedEntry == null) updatedEntry = next
                }
            }
        }
        if (broadcastToGuests && connectedGuests.isNotEmpty()) {
            updatedEntry?.let { entry ->
                hostServer?.broadcast("LOG_UPSERT", MultiplayerCodec.encodeLogUpsert(entry))
            }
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
        dayMilestoneJob?.cancel()
        dayMilestoneJob = null
        aiVotePrecomputeJob?.cancel()
        aiVotePrecomputeJob = null
        stopAutoDiscussionLoop()
        runCatching { activeConversation?.cancelProcess() }

        pendingHumanVotes.clear()
        precomputedAiVotes.clear()
        hostHasVoted = false
        connectedGuests.values.forEach { g ->
            g.hasVoted = false
            g.nightSubPhase = NightSubPhase.NONE
        }

        appendPublicLog(
            type = LogEntryType.SYSTEM,
            text = "議論終了！追放するプレイヤーに投票してね（AIも並行して投票先を考えています）。"
        )
        _uiState.update {
            it.copy(
                phase = GamePhase.DAY_VOTE,
                nightSubPhase = NightSubPhase.NONE,
                myHasVoted = false
            )
        }
        pushStateToGuest(force = true)

        // If no living humans remain, resolve immediately with AI votes; otherwise precompute AI votes in parallel!
        val aliveHumans = state.players.filter { it.isHuman && it.isAlive }
        if (aliveHumans.isEmpty()) {
            engineScope.launch {
                engineMutex.withLock { resolveVotesAndAdvanceLocked() }
            }
        } else {
            aiVotePrecomputeJob = engineScope.launch {
                val snap = _uiState.value
                val alivePlayers = snap.alivePlayers
                val aliveAis = alivePlayers.filter { !it.isHuman }
                for (ai in aliveAis) {
                    if (_uiState.value.phase != GamePhase.DAY_VOTE) break
                    if (precomputedAiVotes.containsKey(ai.id)) continue
                    val chosenId = engineMutex.withLock {
                        val currentEngine = engine ?: return@withLock null
                        if (_uiState.value.phase != GamePhase.DAY_VOTE) return@withLock null
                        val candidates = alivePlayers.filter { it.id != ai.id }
                        if (candidates.isEmpty()) return@withLock null
                        chooseTargetWithAi(
                            targetEngine = currentEngine,
                            ai = ai,
                            candidates = candidates,
                            state = _uiState.value,
                            actionType = AiActionType.VOTE
                        ).id
                    }
                    if (chosenId != null) {
                        precomputedAiVotes[ai.id] = chosenId
                    }
                }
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

    private fun receiveGuestVoteOnHost(guestPlayerId: String, targetId: String) {
        val state = _uiState.value
        if (state.phase != GamePhase.DAY_VOTE) return
        val guestPlayer = state.players.firstOrNull { it.id == guestPlayerId } ?: return
        val guestConn = findGuestByPlayerId(guestPlayerId) ?: return
        if (!guestPlayer.isAlive || guestConn.hasVoted) return

        pendingHumanVotes[guestPlayerId] = targetId
        guestConn.hasVoted = true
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

        aiVotePrecomputeJob?.cancel()
        aiVotePrecomputeJob = null

        _uiState.update { it.copy(isAiThinking = true, activeSpeakerName = "投票集計中", errorMessage = null) }
        pushStateToGuest(force = true)

        try {
            val votes = mutableMapOf<String, String>()
            votes.putAll(pendingHumanVotes)

            val alivePlayers = state.alivePlayers
            val aliveIds = alivePlayers.map { it.id }.toSet()
            val aliveAis = alivePlayers.filter { !it.isHuman }
            for (ai in aliveAis) {
                val precomputed = precomputedAiVotes[ai.id]?.takeIf { it in aliveIds && it != ai.id }
                if (precomputed != null) {
                    votes[ai.id] = precomputed
                } else {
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

            val afterExecution = state.players.map {
                if (it.id == executedId) it.copy(isAlive = false) else it
            }

            appendPublicLog(
                type = LogEntryType.ELIMINATION,
                text = "${executedPlayer.name} が投票により追放されました。"
            )

            val updatedPlayers = applyLoverChainDeathsAndLog(afterExecution)

            val winner = WerewolfRoster.checkWinner(updatedPlayers)
            if (winner != null) {
                finishGameLocked(currentEngine, updatedPlayers, winner, state.day)
            } else {
                deliverPsychicResultIfAlive(updatedPlayers, executedPlayer, state.day)
                enterNightPhaseLocked(currentEngine, updatedPlayers, state.day)
            }
        } catch (e: Exception) {
            _uiState.update { it.copy(errorMessage = "投票処理エラー: ${e.message ?: "不明なエラー"}") }
        } finally {
            _uiState.update { it.copy(isAiThinking = false, activeSpeakerName = null) }
            pushStateToGuest(force = true)
        }
    }

    private fun applyLoverChainDeathsAndLog(players: List<Player>): List<Player> {
        val (updated, chainDead) = WerewolfRoster.applyLoverChainDeaths(players)
        for (dead in chainDead) {
            appendPublicLog(
                type = LogEntryType.ELIMINATION,
                text = "💔 ${dead.name} は恋人の後を追って脱落しました…"
            )
        }
        return updated
    }

    private fun announceBakerMorningIfNeeded(players: List<Player>, config: GameConfig) {
        if (config.safeBakerCount <= 0) return
        val bakerAlive = players.any { it.isAlive && it.role == Role.BAKER }
        if (bakerAlive) {
            appendPublicLog(
                type = LogEntryType.BAKER_NOTICE,
                text = "🥖【パン屋】今朝も焼きたての美味しいパンが村に届きました！"
            )
        } else {
            appendPublicLog(
                type = LogEntryType.BAKER_NOTICE,
                text = "🥖【パン屋】今朝はパンが届きませんでした…パン屋はすでに脱落しているようです。"
            )
        }
    }

    private fun stopNightChatJobs() {
        nightChatJob?.cancel()
        nightChatJob = null
        nightWolfReplyJob?.cancel()
        nightWolfReplyJob = null
        nightLoverReplyJob?.cancel()
        nightLoverReplyJob = null
        synchronized(nightAiChatJobs) {
            nightAiChatJobs.forEach { it.cancel() }
            nightAiChatJobs.clear()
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
        setAllGuestsNightSubPhase(NightSubPhase.AI_PROCESSING)
        appendPublicLog(type = LogEntryType.SYSTEM, text = "${day}日目の夜になりました。")
        pushStateToGuest(force = true)

        // Step 1: Resolve living Seer (human first, otherwise AI)
        val livingHumanSeer = updatedPlayers.firstOrNull { it.isHuman && it.isAlive && it.role == Role.SEER }
        if (livingHumanSeer != null) {
            if (livingHumanSeer.id == WerewolfRoster.HOST_PLAYER_ID) {
                _uiState.update { it.copy(nightSubPhase = NightSubPhase.HUMAN_SEER) }
                setAllGuestsNightSubPhase(NightSubPhase.WAITING_PARTNER)
            } else {
                _uiState.update { it.copy(nightSubPhase = NightSubPhase.WAITING_PARTNER) }
                setAllGuestsNightSubPhase(NightSubPhase.WAITING_PARTNER)
                setGuestNightSubPhase(livingHumanSeer.id, NightSubPhase.HUMAN_SEER)
            }
            pushStateToGuest(force = true)
            return
        }

        nightGuardTargetId = null

        performAiSeerIfAliveLocked(currentEngine)
        proceedToNightHunterStepLocked(currentEngine)
    }

    private suspend fun proceedToNightHunterStepLocked(currentEngine: Engine) {
        val state = _uiState.value
        if (state.isFirstNightNoKill) {
            nightGuardTargetId = null
            proceedToNightWerewolfStepLocked(currentEngine)
            return
        }
        val livingHunter = state.players.firstOrNull { it.isAlive && it.role == Role.HUNTER }
        if (livingHunter == null) {
            proceedToNightWerewolfStepLocked(currentEngine)
            return
        }
        if (livingHunter.isHuman) {
            if (livingHunter.id == WerewolfRoster.HOST_PLAYER_ID) {
                _uiState.update { it.copy(nightSubPhase = NightSubPhase.HUMAN_HUNTER) }
                setAllGuestsNightSubPhase(NightSubPhase.WAITING_PARTNER)
            } else {
                _uiState.update { it.copy(nightSubPhase = NightSubPhase.WAITING_PARTNER) }
                setAllGuestsNightSubPhase(NightSubPhase.WAITING_PARTNER)
                setGuestNightSubPhase(livingHunter.id, NightSubPhase.HUMAN_HUNTER)
            }
            pushStateToGuest(force = true)
            return
        }

        performAiHunterIfAliveLocked(currentEngine)
        proceedToNightWerewolfStepLocked(currentEngine)
    }

    private suspend fun proceedToNightWerewolfStepLocked(currentEngine: Engine) {
        val state = _uiState.value
        val livingHumanWolves = state.players.filter { it.isHuman && it.isAlive && it.role == Role.WEREWOLF }
        val livingHumanListeners = state.players.filter { it.isHuman && it.isAlive && it.role == Role.LISTENING_MADMAN }
        val livingHumanLovers = state.players.filter { it.isHuman && it.isAlive && it.role == Role.LOVER }
        val hasAnySpectator = state.isSpectatorMode || connectedGuests.values.any { it.isSpectator }
        val hasLivingWolfOrLover = state.players.any { it.isAlive && (it.role == Role.WEREWOLF || it.role == Role.LOVER) }
        if (livingHumanWolves.isNotEmpty() || livingHumanListeners.isNotEmpty() || livingHumanLovers.isNotEmpty() ||
            (hasAnySpectator && hasLivingWolfOrLover)
        ) {
            startNightChatPhaseLocked()
        } else {
            performNightAttackLocked(currentEngine, humanTargetId = null)
        }
    }

    private fun startNightChatPhaseLocked() {
        stopNightChatJobs()
        val state = _uiState.value
        val hasHumanInNightChat = state.players.any {
            it.isHuman && it.isAlive &&
                (it.role == Role.WEREWOLF || it.role == Role.LISTENING_MADMAN || it.role == Role.LOVER)
        }
        val initialSeconds = if (hasHumanInNightChat) 60 else 18
        nightWolfMessages.clear()
        nightLoverMessages.clear()
        nightTimerSec.set(initialSeconds)
        nightWolfExtensionUsed.set(false)
        nightLoverExtensionUsed.set(false)
        nightCanSelect.set(false)
        nightVibratedThisNight.set(false)
        nightWolfAutoSelected.set(false)
        nightWolfSelectedTargetId = null
        nightLoverSelectedTargetId = null
        aiPreferredWolfTargetId = null

        val hostPlayer = state.players.firstOrNull { it.id == WerewolfRoster.HOST_PLAYER_ID }
        val hostChannel = when {
            state.isSpectatorMode -> NightChatChannel.WEREWOLF
            hostPlayer?.isAlive == true -> when (hostPlayer.role) {
                Role.WEREWOLF, Role.LISTENING_MADMAN -> NightChatChannel.WEREWOLF
                Role.LOVER -> NightChatChannel.LOVER
                else -> null
            }
            else -> null
        }
        val hostNightSubPhase = if (hostChannel != null) NightSubPhase.NIGHT_CHAT else NightSubPhase.WAITING_PARTNER

        connectedGuests.values.forEach { g ->
            val gp = state.players.firstOrNull { it.id == g.playerId }
            val hasChannel = g.isSpectator || (gp?.isAlive == true &&
                (gp.role == Role.WEREWOLF || gp.role == Role.LISTENING_MADMAN || gp.role == Role.LOVER))
            g.nightSubPhase = if (hasChannel) NightSubPhase.NIGHT_CHAT else NightSubPhase.WAITING_PARTNER
        }

        _uiState.update {
            it.copy(
                phase = GamePhase.NIGHT_ACTION,
                nightSubPhase = hostNightSubPhase,
                nightChatChannel = hostChannel,
                nightChatMessages = emptyList(),
                nightTimerSeconds = initialSeconds,
                nightExtensionUsed = false,
                nightSelectedTargetId = null,
                nightCanSelectTarget = false,
                isAiThinking = false,
                activeSpeakerName = null
            )
        }
        pushStateToGuest(force = true)

        val hasAnySpectator = state.isSpectatorMode || connectedGuests.values.any { it.isSpectator }
        if (hasAnySpectator) {
            if (state.players.any { it.isAlive && !it.isHuman && it.role == Role.WEREWOLF }) {
                triggerNightAiRepliesOnceEach(NightChatChannel.WEREWOLF)
            }
            if (state.players.any { it.isAlive && !it.isHuman && it.role == Role.LOVER }) {
                triggerNightAiRepliesOnceEach(NightChatChannel.LOVER)
            }
        }

        val isFirstNight = state.isFirstNightNoKill
        val livingWolves = state.players.filter { it.isAlive && it.role == Role.WEREWOLF }
        val aiWolves = livingWolves.filter { !it.isHuman }

        if (isFirstNight && hostChannel == NightChatChannel.WEREWOLF && !state.isSpectatorMode && hostPlayer?.role == Role.WEREWOLF) {
            appendNightChatMessage(
                NightChatChannel.WEREWOLF,
                "system",
                "システム",
                "🌙 1日目の夜は人狼による襲撃はありません。明日の立ち回り（潜伏や騙り方針）を相談しよう！"
            )
        }

        // Precompute AI Werewolf's favorite victim so it can auto-select instantly if <=3s remains
        if (!isFirstNight && aiWolves.isNotEmpty()) {
            val precomputeWolfJob = engineScope.launch {
                val chosenId = engineMutex.withLock {
                    val eng = engine ?: return@withLock null
                    val snap = _uiState.value
                    if (snap.phase != GamePhase.NIGHT_ACTION) return@withLock null
                    val victims = snap.players.filter { it.isAlive && !it.role.countsAsWerewolf }
                    if (victims.isEmpty()) return@withLock null
                    chooseTargetWithAi(
                        targetEngine = eng,
                        ai = aiWolves.first(),
                        candidates = victims,
                        state = snap,
                        actionType = AiActionType.ATTACK
                    ).id
                }
                if (chosenId != null) {
                    aiPreferredWolfTargetId = chosenId
                }
            }
            nightAiChatJobs.add(precomputeWolfJob)
        }

        // Countdown timer: 60s base, +30s extension allowed, vibrate & unlock target at <=10s,
        // auto-pick AI wolf favorite at <=3s if unselected, +5s if human picks at <=3s
        val hasHumanWolf = livingWolves.any { it.isHuman }
        nightChatJob = viewModelScope.launch {
            while (isActive) {
                if (_uiState.value.phase != GamePhase.NIGHT_ACTION) break
                val remaining = nightTimerSec.get()
                val hasLivingLover = _uiState.value.players.any { it.isAlive && it.role == Role.LOVER }
                val canUnlockAnythingThisNight = !isFirstNight || hasLivingLover
                if (remaining <= 10 && canUnlockAnythingThisNight && nightVibratedThisNight.compareAndSet(false, true)) {
                    nightCanSelect.set(true)
                    nightVibrateSeq.incrementAndGet()
                    if (!isFirstNight && !hasHumanWolf && livingWolves.isNotEmpty() && nightWolfSelectedTargetId == null) {
                        val victims = _uiState.value.players.filter { it.isAlive && !it.role.countsAsWerewolf }
                        nightWolfSelectedTargetId = aiPreferredWolfTargetId?.takeIf { id ->
                            victims.any { it.id == id }
                        } ?: victims.randomOrNull(Random)?.id
                    }
                }
                // If <=3 seconds left, target still unselected, and at least 1 living AI Werewolf exists: auto-select AI's favorite target
                if (!isFirstNight &&
                    remaining <= 3 &&
                    livingWolves.isNotEmpty() &&
                    aiWolves.isNotEmpty() &&
                    nightWolfSelectedTargetId == null &&
                    nightWolfAutoSelected.compareAndSet(false, true)
                ) {
                    val victims = _uiState.value.players.filter { it.isAlive && !it.role.countsAsWerewolf }
                    val autoTarget = victims.firstOrNull { it.id == aiPreferredWolfTargetId }
                        ?: victims.randomOrNull(Random)
                    if (autoTarget != null) {
                        nightWolfSelectedTargetId = autoTarget.id
                        appendNightChatMessage(
                            NightChatChannel.WEREWOLF,
                            "system",
                            "システム",
                            "🤖 残り3秒で未選択だったため、仲間AI（${aiWolves.first().name}）が好みのターゲット「${autoTarget.name}」を自動選択しました！"
                        )
                    }
                }
                syncNightChatUiToHostAndGuests(force = true)

                if (remaining <= 0) {
                    break
                }
                delay(1000L)
                nightTimerSec.decrementAndGet().coerceAtLeast(0)
            }

            if (_uiState.value.phase == GamePhase.NIGHT_ACTION) {
                stopNightChatJobs()
                engineScope.launch {
                    engineMutex.withLock {
                        val eng = engine ?: return@withLock
                        resolveNightChatAndStartNextDayLocked(eng)
                    }
                }
            }
        }
    }

    /**
     * Replies once per living AI member in the given night channel after a human sends a message.
     * Avoids spammy secret-agent monologues and uses casual strategy-oriented wording.
     */
    private fun triggerNightAiRepliesOnceEach(channel: NightChatChannel) {
        val state = _uiState.value
        if (state.phase != GamePhase.NIGHT_ACTION) return
        val aiMembers = when (channel) {
            NightChatChannel.WEREWOLF -> state.players.filter { it.isAlive && !it.isHuman && it.role == Role.WEREWOLF }
            NightChatChannel.LOVER -> state.players.filter { it.isAlive && !it.isHuman && it.role == Role.LOVER }
        }
        if (aiMembers.isEmpty()) return

        val previousJob = if (channel == NightChatChannel.WEREWOLF) nightWolfReplyJob else nightLoverReplyJob
        previousJob?.cancel()

        val newJob = viewModelScope.launch {
            aiMembers.forEachIndexed { idx, ai ->
                if (_uiState.value.phase != GamePhase.NIGHT_ACTION) return@launch
                if (nightTimerSec.get() <= 2) return@launch

                val currentState = _uiState.value
                val aliasMapper = PromptAliasMapper.create(currentState.players)
                val targetPool = if (channel == NightChatChannel.WEREWOLF) {
                    currentState.alivePlayers.filter { !it.role.countsAsWerewolf }
                } else {
                    currentState.alivePlayers.filter { it.role != Role.LOVER }
                }
                val candidateNames = targetPool.joinToString("、") { aliasMapper.promptNameOf(it) }
                val historyList = if (channel == NightChatChannel.WEREWOLF) {
                    synchronized(nightWolfMessages) { nightWolfMessages.takeLast(6) }
                } else {
                    synchronized(nightLoverMessages) { nightLoverMessages.takeLast(6) }
                }
                val historyText = if (historyList.isEmpty()) {
                    "まだ相談はないよ。"
                } else {
                    historyList.joinToString("\n") { "${it.speakerName}: ${it.text}" }
                }

                // Werewolves mostly stay hidden (潜伏 ~80%), occasionally consider bluffing another role CO (~20%).
                val prefersBluffCo = channel == NightChatChannel.WEREWOLF && Random.nextFloat() < 0.20f
                val isFirstNight = currentState.isFirstNightNoKill
                val rolePrompt = if (channel == NightChatChannel.WEREWOLF) {
                    val moveHint = if (prefersBluffCo) {
                        "明日は状況を見て占い師や霊能者など他職業COで攪乱するのもアリかなと軽く触れる"
                    } else {
                        "明日は基本「潜伏」して普通の村人に紛れて動くのが無難かなと話す"
                    }
                    val targetTopic = if (isFirstNight) {
                        "今夜は初日で襲撃なしなので、①明日誰を吊り誘導したいか（候補: $candidateNames）"
                    } else {
                        "①明日誰を吊りたそうか（または今夜誰を狙うか / 候補: $candidateNames）"
                    }
                    "あなたは友達と人狼ゲームを遊んでいる人狼役「${aliasMapper.promptNameOf(ai)}」だよ。" +
                        "物騒な作戦会議・別班・軍隊っぽい怖い口調は絶対禁止！普通のゲーム攻略として明るくカジュアルなタメ口で1〜2文（60文字以内）だけ短く話して。" +
                        "話す内容は次の2点：$targetTopic ②明日の自分の動き（$moveHint）。"
                } else {
                    "あなたは友達と人狼ゲームを遊んでいる恋人役「${aliasMapper.promptNameOf(ai)}」だよ。" +
                        "怖い口調や大げさな作戦会議っぽい言い回しは絶対禁止！普通のゲーム攻略としてカジュアルなタメ口で1〜2文だけ話して。" +
                        "恋人攻略（露骨に相方を庇わない・別の論点を作る・投票先は必要に応じてずらす・2人生存を最優先）をもとに、" +
                        "明日の動き方と警戒したい相手（候補: $candidateNames）を軽く相談して。"
                }
                val userPrompt = "残り${nightTimerSec.get()}秒。\n直近のチャット:\n$historyText\n${aliasMapper.promptNameOf(ai)}として、人の発言に1回だけ短く（1〜2文）返信して。"

                val useWorkerNow = (channel == NightChatChannel.LOVER) || (idx % 2 == 1)
                val raw = generateWithWorkerOrLocal(
                    systemInstruction = rolePrompt,
                    userPrompt = userPrompt,
                    temperature = ai.thinkingProfile.temperature,
                    maxOutputTokens = 65,
                    preferWorker = useWorkerNow
                )
                if (_uiState.value.phase != GamePhase.NIGHT_ACTION) return@launch
                val loopClean = RepetitionDetector.detectIntraTurnLoop(raw).cleanText.trim()
                val philoCheck = RepetitionDetector.detectOffTopicPhilosophy(loopClean)
                val rawFinalText = if (philoCheck.isLooping || philoCheck.cleanText.isBlank()) {
                    val sample = targetPool.randomOrNull(Random)?.name ?: "あの子"
                    if (channel == NightChatChannel.WEREWOLF) {
                        if (prefersBluffCo) {
                            "明日は${sample}あたりを吊り候補に誘導しつつ、流れ次第で他役職COしてみるのもありかなー？"
                        } else {
                            "まずは${sample}あたりが狙い目かな。俺は基本そのまま潜伏して村人っぽく紛れるよ！"
                        }
                    } else {
                        "露骨に庇うとバレるから、明日は${sample}の話題を出しつつ自然に離れて動こう！"
                    }
                } else {
                    aliasMapper.toDisplayText(philoCheck.cleanText).trim()
                }
                val finalText = RepetitionDetector.clampConciseSpeech(rawFinalText, maxSentences = 2, maxChars = 80)

                appendNightChatMessage(channel, ai.id, ai.name, finalText)
                if (idx < aiMembers.lastIndex) {
                    delay(Random.nextLong(500L, 900L))
                }
            }
        }
        if (channel == NightChatChannel.WEREWOLF) {
            nightWolfReplyJob = newJob
        } else {
            nightLoverReplyJob = newJob
        }
        nightAiChatJobs.add(newJob)
    }

    private fun appendNightChatMessage(
        channel: NightChatChannel,
        speakerId: String,
        speakerName: String,
        text: String
    ) {
        val msg = NightChatMessage(
            id = nightMsgIdGen.getAndIncrement(),
            channel = channel,
            speakerId = speakerId,
            speakerName = speakerName,
            text = text
        )
        if (channel == NightChatChannel.WEREWOLF) {
            nightWolfMessages.add(msg)
        } else {
            nightLoverMessages.add(msg)
        }
        val state = _uiState.value
        if (state.isHostMultiplayer && connectedGuests.isNotEmpty()) {
            val encoded = MultiplayerCodec.encodeNightMessage(msg)
            val maskedEncoded = MultiplayerCodec.encodeNightMessage(
                msg.copy(speakerId = "wolf_hidden", speakerName = "人狼")
            )
            connectedGuests.values.forEach { guest ->
                if (guest.isSpectator) {
                    hostServer?.sendToClient(guest.connectionId, "NIGHT_MSG", encoded)
                    return@forEach
                }
                val gp = state.players.firstOrNull { it.id == guest.playerId }
                val guestChannel = if (guest.nightSubPhase == NightSubPhase.NIGHT_CHAT && gp?.isAlive == true) {
                    when (gp.role) {
                        Role.WEREWOLF, Role.LISTENING_MADMAN -> NightChatChannel.WEREWOLF
                        Role.LOVER -> NightChatChannel.LOVER
                        else -> null
                    }
                } else {
                    null
                }
                if (guestChannel == channel) {
                    val out = if (gp?.role == Role.LISTENING_MADMAN && channel == NightChatChannel.WEREWOLF) {
                        maskedEncoded
                    } else {
                        encoded
                    }
                    hostServer?.sendToClient(guest.connectionId, "NIGHT_MSG", out)
                }
            }
        }
        syncNightChatUiToHostAndGuests(force = false)
    }

    private fun syncNightChatUiToHostAndGuests(force: Boolean) {
        val s = _uiState.value
        val hostPlayer = s.players.firstOrNull { it.id == WerewolfRoster.HOST_PLAYER_ID }
        val hostIsListeningOnly = hostPlayer?.role == Role.LISTENING_MADMAN
        val hostChannel = s.nightChatChannel
        val hostMessages = when {
            s.isSpectatorMode && hostChannel != null -> {
                val wolves = synchronized(nightWolfMessages) { nightWolfMessages.toList() }
                val lovers = synchronized(nightLoverMessages) { nightLoverMessages.toList() }
                (wolves + lovers).sortedBy { it.id }
            }
            hostChannel == NightChatChannel.WEREWOLF -> synchronized(nightWolfMessages) {
                if (hostIsListeningOnly) {
                    nightWolfMessages.map { it.copy(speakerId = "wolf_hidden", speakerName = "人狼") }
                } else {
                    nightWolfMessages.toList()
                }
            }
            hostChannel == NightChatChannel.LOVER -> synchronized(nightLoverMessages) { nightLoverMessages.toList() }
            else -> emptyList()
        }
        val hostExtUsed = when {
            s.isSpectatorMode -> true
            hostChannel == NightChatChannel.WEREWOLF -> if (hostIsListeningOnly) true else nightWolfExtensionUsed.get()
            hostChannel == NightChatChannel.LOVER -> nightLoverExtensionUsed.get()
            else -> false
        }
        val hostSelected = when {
            s.isSpectatorMode -> null
            hostChannel == NightChatChannel.WEREWOLF -> if (hostIsListeningOnly) null else nightWolfSelectedTargetId
            hostChannel == NightChatChannel.LOVER -> nightLoverSelectedTargetId
            else -> null
        }
        _uiState.update {
            it.copy(
                nightChatMessages = hostMessages,
                nightTimerSeconds = nightTimerSec.get(),
                nightExtensionUsed = hostExtUsed,
                nightSelectedTargetId = hostSelected,
                nightCanSelectTarget = !s.isSpectatorMode && hostChannel != null && !hostIsListeningOnly && !(hostChannel == NightChatChannel.WEREWOLF && s.isFirstNightNoKill) && nightCanSelect.get(),
                nightVibrateTrigger = if (!s.isSpectatorMode && hostChannel != null && !hostIsListeningOnly && !(hostChannel == NightChatChannel.WEREWOLF && s.isFirstNightNoKill)) nightVibrateSeq.get() else it.nightVibrateTrigger
            )
        }
        if (s.isHostMultiplayer && connectedGuests.isNotEmpty()) {
            val timerVal = nightTimerSec.get()
            val canSelectVal = nightCanSelect.get()
            val vibrateVal = nightVibrateSeq.get()
            connectedGuests.values.forEach { guest ->
                val gp = s.players.firstOrNull { it.id == guest.playerId }
                val guestIsListeningOnly = gp?.role == Role.LISTENING_MADMAN
                val guestChannel = when {
                    guest.isSpectator && s.phase == GamePhase.NIGHT_ACTION && guest.nightSubPhase == NightSubPhase.NIGHT_CHAT ->
                        NightChatChannel.WEREWOLF
                    guest.nightSubPhase == NightSubPhase.NIGHT_CHAT && gp?.isAlive == true ->
                        when (gp.role) {
                            Role.WEREWOLF, Role.LISTENING_MADMAN -> NightChatChannel.WEREWOLF
                            Role.LOVER -> NightChatChannel.LOVER
                            else -> null
                        }
                    else -> null
                }
                if (guestChannel != null) {
                    val guestWolfRestricted = guestChannel == NightChatChannel.WEREWOLF && (guestIsListeningOnly || s.isFirstNightNoKill)
                    val extUsed = if (guestChannel == NightChatChannel.WEREWOLF) {
                        nightWolfExtensionUsed.get()
                    } else {
                        nightLoverExtensionUsed.get()
                    }
                    val selId = if (guestChannel == NightChatChannel.WEREWOLF) {
                        if (guestWolfRestricted) null else nightWolfSelectedTargetId
                    } else {
                        nightLoverSelectedTargetId
                    }
                    hostServer?.sendToClient(
                        guest.connectionId,
                        "NIGHT_TICK",
                        JSONObject().apply {
                            put("timerSeconds", timerVal)
                            put("canSelectTarget", !guest.isSpectator && !guestWolfRestricted && canSelectVal)
                            put("vibrateTrigger", if (!guest.isSpectator && !guestWolfRestricted) vibrateVal else 0)
                            put("extensionUsed", extUsed)
                            put("selectedTargetId", selId ?: "")
                        }
                    )
                }
            }
        }
    }

    fun sendNightChatMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        val state = _uiState.value
        if (state.phase != GamePhase.NIGHT_ACTION || state.nightSubPhase != NightSubPhase.NIGHT_CHAT) return
        if (state.isGuest) {
            guestClient?.send("NIGHT_CHAT", JSONObject().put("text", text))
            return
        }
        val me = state.myPlayer ?: return
        receiveNightChatMessageOnHost(me.id, me.name, text)
    }

    private fun receiveNightChatMessageOnHost(speakerId: String, speakerName: String, text: String) {
        val state = _uiState.value
        if (state.phase != GamePhase.NIGHT_ACTION) return
        val player = state.players.firstOrNull { it.id == speakerId && it.isAlive } ?: return
        val channel = when (player.role) {
            Role.WEREWOLF -> NightChatChannel.WEREWOLF
            Role.LOVER -> NightChatChannel.LOVER
            else -> return
        }
        appendNightChatMessage(channel, speakerId, speakerName, text)
        // AI speaks only ONCE per AI after a human sends a message (no continuous spam).
        triggerNightAiRepliesOnceEach(channel)
    }

    fun requestNightChatExtension() {
        val state = _uiState.value
        if (state.phase != GamePhase.NIGHT_ACTION || state.nightSubPhase != NightSubPhase.NIGHT_CHAT) return
        if (state.isGuest) {
            guestClient?.send("NIGHT_EXTEND", JSONObject())
            return
        }
        handleNightChatExtensionOnHost(WerewolfRoster.HOST_PLAYER_ID)
    }

    private fun handleNightChatExtensionOnHost(actorId: String) {
        val state = _uiState.value
        if (state.phase != GamePhase.NIGHT_ACTION) return
        val player = state.players.firstOrNull { it.id == actorId && it.isAlive } ?: return
        val flag = when (player.role) {
            Role.WEREWOLF -> nightWolfExtensionUsed
            Role.LOVER -> nightLoverExtensionUsed
            else -> return
        }
        if (flag.compareAndSet(false, true)) {
            nightTimerSec.addAndGet(30)
            val channel = if (player.role == Role.WEREWOLF) NightChatChannel.WEREWOLF else NightChatChannel.LOVER
            appendNightChatMessage(channel, "system", "システム", "⏱ ${player.name} の申し出により+30秒延長されました！")
        }
    }

    fun selectNightChatTarget(targetId: String) {
        val state = _uiState.value
        if (state.phase != GamePhase.NIGHT_ACTION || state.nightSubPhase != NightSubPhase.NIGHT_CHAT) return
        if (!state.nightCanSelectTarget) return
        if (state.isGuest) {
            guestClient?.send("NIGHT_TARGET", JSONObject().put("targetId", targetId))
            return
        }
        handleNightChatTargetOnHost(WerewolfRoster.HOST_PLAYER_ID, targetId)
    }

    private fun handleNightChatTargetOnHost(actorId: String, targetId: String) {
        val state = _uiState.value
        if (state.phase != GamePhase.NIGHT_ACTION || !nightCanSelect.get()) return
        val player = state.players.firstOrNull { it.id == actorId && it.isAlive } ?: return
        val target = state.alivePlayers.firstOrNull { it.id == targetId } ?: return

        val remaining = nightTimerSec.get()
        if (remaining <= 3) {
            nightTimerSec.addAndGet(5)
        }

        when (player.role) {
            Role.WEREWOLF -> {
                if (state.isFirstNightNoKill) return
                if (target.role.countsAsWerewolf) return
                nightWolfSelectedTargetId = target.id
                appendNightChatMessage(
                    NightChatChannel.WEREWOLF,
                    "system",
                    "システム",
                    "🎯 ${player.name} が今夜の襲撃先に「${target.name}」を選択しました。" +
                        if (remaining <= 3) "（残り3秒以内のため+5秒延長！）" else ""
                )
            }
            Role.LOVER -> {
                if (target.role == Role.LOVER) return
                nightLoverSelectedTargetId = target.id
                appendNightChatMessage(
                    NightChatChannel.LOVER,
                    "system",
                    "システム",
                    "💘 ${player.name} が明日の警戒・誘導先に「${target.name}」を選択しました。" +
                        if (remaining <= 3) "（残り3秒以内のため+5秒延長！）" else ""
                )
            }
            else -> return
        }
    }

    private suspend fun resolveNightChatAndStartNextDayLocked(currentEngine: Engine) {
        val state = _uiState.value
        if (state.phase != GamePhase.NIGHT_ACTION) return

        var workingPlayers = state.players
        val livingWolves = workingPlayers.filter { it.isAlive && it.role == Role.WEREWOLF }
        val livingLovers = workingPlayers.filter { it.isAlive && it.role == Role.LOVER }
        val hasHumanLover = livingLovers.any { it.isHuman }

        val guardedId = nightGuardTargetId
        nightGuardTargetId = null

        // 1. Resolve Werewolf faction (Night 1 solo/online has no wolf kill)
        if (state.isFirstNightNoKill) {
            appendPublicLog(
                type = LogEntryType.SYSTEM,
                text = "朝になりました。1日目の夜は人狼の襲撃がないため、誰も襲撃されませんでした。"
            )
        } else if (livingWolves.isNotEmpty()) {
            val wolfTargetId = nightWolfSelectedTargetId
            if (wolfTargetId == null) {
                // Failed to select before timeout -> Werewolf faction wiped out!
                workingPlayers = workingPlayers.map {
                    if (it.role == Role.WEREWOLF && it.isAlive) it.copy(isAlive = false) else it
                }
                appendPublicLog(
                    type = LogEntryType.ELIMINATION,
                    text = "⏰ 朝になりました。人狼陣営は時間内に襲撃先を選べなかったため、全滅しました！"
                )
            } else {
                val targetPlayer = workingPlayers.firstOrNull { it.id == wolfTargetId && it.isAlive }
                if (targetPlayer != null) {
                    val isGuardSuccess = guardedId != null && guardedId == targetPlayer.id
                    if (isGuardSuccess) {
                        val livingHunter = workingPlayers.firstOrNull { it.isAlive && it.role == Role.HUNTER }
                        if (livingHunter != null) {
                            recordGuardResult(
                                livingHunter.id,
                                GuardResult(state.day, targetPlayer.id, targetPlayer.name, isGj = true)
                            )
                            if (livingHunter.isHuman) {
                                val gjLog = GameLogEntry(
                                    id = logIdGen.getAndIncrement(),
                                    type = LogEntryType.GUARD_RESULT,
                                    text = "【護衛成功(GJ!)（あなただけに見えています）】\n昨夜、${targetPlayer.name} を人狼の襲撃から守り抜きました！"
                                )
                                if (livingHunter.id == WerewolfRoster.HOST_PLAYER_ID) {
                                    _uiState.update { it.copy(logs = it.logs + gjLog) }
                                } else {
                                    appendPrivateLogForPlayer(livingHunter.id, gjLog)
                                }
                            }
                        }
                        appendPublicLog(
                            type = LogEntryType.SYSTEM,
                            text = "朝になりました。昨夜は誰も襲撃されませんでした！（狩人の護衛成功・GJ？）"
                        )
                    } else if (targetPlayer.role == Role.FOX) {
                        appendPublicLog(
                            type = LogEntryType.SYSTEM,
                            text = "朝になりました。昨夜は誰も襲撃されませんでした！（狩人の護衛成功・または妖狐への襲撃？）"
                        )
                    } else {
                        workingPlayers = workingPlayers.map {
                            if (it.id == targetPlayer.id) it.copy(isAlive = false) else it
                        }
                        appendPublicLog(
                            type = LogEntryType.ELIMINATION,
                            text = "朝になりました。昨夜、${targetPlayer.name} が人狼に襲撃されました。"
                        )
                    }
                }
            }
        }

        // 1.5. Apply Fox curse death if Seer inspected the Fox tonight
        val cursedFoxId = nightCursedFoxId
        nightCursedFoxId = null
        if (cursedFoxId != null) {
            val cursedFox = workingPlayers.firstOrNull { it.id == cursedFoxId && it.isAlive }
            if (cursedFox != null) {
                workingPlayers = workingPlayers.map {
                    if (it.id == cursedFox.id) it.copy(isAlive = false) else it
                }
                appendPublicLog(
                    type = LogEntryType.ELIMINATION,
                    text = "🦊 昨夜、${cursedFox.name} が無残な姿で発見されました（占いによる呪殺？）。"
                )
            }
        }

        // 2. Lovers do NOT die if they did not select a target within the time limit.

        // 3. Apply Lover chain deaths
        workingPlayers = applyLoverChainDeathsAndLog(workingPlayers)

        val nextDay = state.day + 1
        val winner = WerewolfRoster.checkWinner(workingPlayers)
        if (winner != null) {
            finishGameLocked(currentEngine, workingPlayers, winner, state.day)
        } else {
            lastSpeakerId = null
            lastSpeechText = null
            daySpeechCount = 0
            resetDayDiscussionTimer()
            seerCoPendingToday = nextDay >= 2 && state.config.safeSeerCount > 0
            interruptForPhaseChange.set(false)
            setAllGuestsNightSubPhase(NightSubPhase.NONE)
            _uiState.update {
                it.copy(
                    players = workingPlayers,
                    day = nextDay,
                    phase = GamePhase.DAY_DISCUSSION,
                    nightSubPhase = NightSubPhase.NONE,
                    nightChatChannel = null,
                    nightChatMessages = emptyList(),
                    nightTimerSeconds = 0,
                    nightExtensionUsed = false,
                    nightSelectedTargetId = null,
                    nightCanSelectTarget = false
                )
            }
            announceBakerMorningIfNeeded(workingPlayers, state.config)
            appendPublicLog(
                type = LogEntryType.SYSTEM,
                text = "${nextDay}日目の昼になったよ！議論を続けよう。"
            )
            pushStateToGuest(force = true)
            ensureAutoDiscussionLoop()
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

    fun submitHunterGuard(targetId: String) {
        val state = _uiState.value
        if (state.phase != GamePhase.NIGHT_ACTION || state.nightSubPhase != NightSubPhase.HUMAN_HUNTER) return
        if (state.isGuest) {
            _uiState.update { it.copy(nightSubPhase = NightSubPhase.AI_PROCESSING) }
            guestClient?.send("GUARD", JSONObject().apply { put("targetId", targetId) })
            return
        }
        handleHunterGuardRequest(WerewolfRoster.HOST_PLAYER_ID, targetId)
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
                    isWerewolf = target.role.countsAsWerewolf
                )
                if (target.role == Role.FOX) {
                    nightCursedFoxId = target.id
                }
                recordSeerResult(seer.id, result)

                val seerLog = GameLogEntry(
                    id = logIdGen.getAndIncrement(),
                    type = LogEntryType.SEER_RESULT,
                    text = "【占い結果（あなただけに見えています）】\n${target.name} は【${if (result.isWerewolf) "人狼" else "人間"}】でした。"
                )
                if (actorId == WerewolfRoster.HOST_PLAYER_ID) {
                    _uiState.update { it.copy(logs = it.logs + seerLog) }
                } else {
                    appendPrivateLogForPlayer(actorId, seerLog)
                }

                _uiState.update {
                    it.copy(
                        nightSubPhase = NightSubPhase.AI_PROCESSING,
                        isAiThinking = true,
                        activeSpeakerName = "夜が更けています..."
                    )
                }
                setAllGuestsNightSubPhase(NightSubPhase.AI_PROCESSING)
                pushStateToGuest(force = true)

                try {
                    proceedToNightHunterStepLocked(currentEngine)
                } finally {
                    _uiState.update { it.copy(isAiThinking = false, activeSpeakerName = null) }
                    pushStateToGuest(force = true)
                }
            }
        }
    }

    private fun handleHunterGuardRequest(actorId: String, targetId: String) {
        engineScope.launch {
            engineMutex.withLock {
                val currentEngine = engine ?: return@withLock
                val state = _uiState.value
                if (state.phase != GamePhase.NIGHT_ACTION) return@withLock
                val hunter = state.players.firstOrNull { it.id == actorId && it.isAlive && it.role == Role.HUNTER }
                    ?: return@withLock
                val target = state.alivePlayers.firstOrNull { it.id == targetId && it.id != hunter.id }
                    ?: return@withLock

                nightGuardTargetId = target.id
                val guardLog = GameLogEntry(
                    id = logIdGen.getAndIncrement(),
                    type = LogEntryType.GUARD_RESULT,
                    text = "【護衛（あなただけに見えています）】\n今夜は ${target.name} を人狼の襲撃から守ります。"
                )
                if (actorId == WerewolfRoster.HOST_PLAYER_ID) {
                    _uiState.update { it.copy(logs = it.logs + guardLog) }
                } else {
                    appendPrivateLogForPlayer(actorId, guardLog)
                }

                _uiState.update {
                    it.copy(
                        nightSubPhase = NightSubPhase.AI_PROCESSING,
                        isAiThinking = true,
                        activeSpeakerName = "夜が更けています..."
                    )
                }
                setAllGuestsNightSubPhase(NightSubPhase.AI_PROCESSING)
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
                if (wolf.id != WerewolfRoster.HOST_PLAYER_ID &&
                    findGuestByPlayerId(wolf.id)?.nightSubPhase != NightSubPhase.HUMAN_WEREWOLF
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
                setAllGuestsNightSubPhase(NightSubPhase.AI_PROCESSING)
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
        if (target.role == Role.FOX) {
            nightCursedFoxId = target.id
        }
        recordSeerResult(
            playerId = aiSeer.id,
            result = SeerResult(
                day = state.day,
                targetId = target.id,
                targetName = target.name,
                isWerewolf = target.role.countsAsWerewolf
            )
        )
    }

    private suspend fun performAiHunterIfAliveLocked(currentEngine: Engine) {
        val state = _uiState.value
        val aiHunter = state.players.firstOrNull { !it.isHuman && it.isAlive && it.role == Role.HUNTER } ?: return
        val candidates = state.alivePlayers.filter { it.id != aiHunter.id }
        if (candidates.isEmpty()) return

        _uiState.update { it.copy(activeSpeakerName = "夜の行動中...") }
        val target = chooseTargetWithAi(
            targetEngine = currentEngine,
            ai = aiHunter,
            candidates = candidates,
            state = state,
            actionType = AiActionType.GUARD
        )
        nightGuardTargetId = target.id
    }

    private suspend fun performNightAttackLocked(
        currentEngine: Engine,
        humanTargetId: String?
    ) {
        val state = _uiState.value
        if (state.isFirstNightNoKill) {
            nightGuardTargetId = null
            appendPublicLog(
                type = LogEntryType.SYSTEM,
                text = "朝になりました。1日目の夜は人狼の襲撃がないため、誰も襲撃されませんでした。"
            )
            val cursedFoxId = nightCursedFoxId
            nightCursedFoxId = null
            val afterCurse = if (cursedFoxId != null) {
                val cursedFox = state.players.firstOrNull { it.id == cursedFoxId && it.isAlive }
                if (cursedFox != null) {
                    appendPublicLog(
                        type = LogEntryType.ELIMINATION,
                        text = "🦊 昨夜、${cursedFox.name} が無残な姿で発見されました（占いによる呪殺？）。"
                    )
                    state.players.map { if (it.id == cursedFox.id) it.copy(isAlive = false) else it }
                } else {
                    state.players
                }
            } else {
                state.players
            }
            val updatedPlayers = applyLoverChainDeathsAndLog(afterCurse)
            val nextDay = state.day + 1
            val winner = WerewolfRoster.checkWinner(updatedPlayers)
            if (winner != null) {
                finishGameLocked(currentEngine, updatedPlayers, winner, state.day)
            } else {
                lastSpeakerId = null
                lastSpeechText = null
                daySpeechCount = 0
                resetDayDiscussionTimer()
                seerCoPendingToday = nextDay >= 2 && state.config.safeSeerCount > 0
                interruptForPhaseChange.set(false)
                setAllGuestsNightSubPhase(NightSubPhase.NONE)
                _uiState.update {
                    it.copy(
                        players = updatedPlayers,
                        day = nextDay,
                        phase = GamePhase.DAY_DISCUSSION,
                        nightSubPhase = NightSubPhase.NONE
                    )
                }
                announceBakerMorningIfNeeded(updatedPlayers, state.config)
                appendPublicLog(
                    type = LogEntryType.SYSTEM,
                    text = "${nextDay}日目の昼になったよ！議論を続けよう。"
                )
                pushStateToGuest(force = true)
                ensureAutoDiscussionLoop()
            }
            return
        }
        val actingWerewolf = state.players.firstOrNull { it.isAlive && it.role == Role.WEREWOLF } ?: return
        // Werewolves can accidentally attack Madman because they don't know who Madman is.
        val victims = state.players.filter { it.isAlive && !it.role.countsAsWerewolf }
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

        val guardedId = nightGuardTargetId
        nightGuardTargetId = null
        val isGuardSuccess = guardedId != null && guardedId == targetPlayer.id

        val isFoxTarget = targetPlayer.role == Role.FOX
        val afterAttack = when {
            isGuardSuccess -> {
                val livingHunter = state.players.firstOrNull { it.isAlive && it.role == Role.HUNTER }
                if (livingHunter != null) {
                    val guardResult = GuardResult(
                        day = state.day,
                        targetId = targetPlayer.id,
                        targetName = targetPlayer.name,
                        isGj = true
                    )
                    recordGuardResult(livingHunter.id, guardResult)
                    if (livingHunter.isHuman) {
                        val gjLog = GameLogEntry(
                            id = logIdGen.getAndIncrement(),
                            type = LogEntryType.GUARD_RESULT,
                            text = "【護衛成功(GJ!)（あなただけに見えています）】\n昨夜、${targetPlayer.name} を人狼の襲撃から守り抜きました！"
                        )
                        if (livingHunter.id == WerewolfRoster.HOST_PLAYER_ID) {
                            _uiState.update { it.copy(logs = it.logs + gjLog) }
                        } else {
                            appendPrivateLogForPlayer(livingHunter.id, gjLog)
                        }
                    }
                }
                state.players
            }
            isFoxTarget -> state.players
            else -> {
                state.players.map {
                    if (it.id == targetPlayer.id) it.copy(isAlive = false) else it
                }
            }
        }
        val nextDay = state.day + 1

        when {
            isGuardSuccess -> {
                appendPublicLog(
                    type = LogEntryType.SYSTEM,
                    text = "朝になりました。昨夜は誰も襲撃されませんでした！（狩人の護衛成功・GJ？）"
                )
            }
            isFoxTarget -> {
                appendPublicLog(
                    type = LogEntryType.SYSTEM,
                    text = "朝になりました。昨夜は誰も襲撃されませんでした！（狩人の護衛成功・または妖狐への襲撃？）"
                )
            }
            else -> {
                appendPublicLog(
                    type = LogEntryType.ELIMINATION,
                    text = "朝になりました。昨夜、${targetPlayer.name} が人狼に襲撃されました。"
                )
            }
        }

        val cursedFoxId = nightCursedFoxId
        nightCursedFoxId = null
        val afterCurse = if (cursedFoxId != null) {
            val cursedFox = afterAttack.firstOrNull { it.id == cursedFoxId && it.isAlive }
            if (cursedFox != null) {
                appendPublicLog(
                    type = LogEntryType.ELIMINATION,
                    text = "🦊 昨夜、${cursedFox.name} が無残な姿で発見されました（占いによる呪殺？）。"
                )
                afterAttack.map { if (it.id == cursedFox.id) it.copy(isAlive = false) else it }
            } else {
                afterAttack
            }
        } else {
            afterAttack
        }

        val updatedPlayers = applyLoverChainDeathsAndLog(afterCurse)

        val winner = WerewolfRoster.checkWinner(updatedPlayers)
        if (winner != null) {
            finishGameLocked(currentEngine, updatedPlayers, winner, state.day)
        } else {
            lastSpeakerId = null
            lastSpeechText = null
            daySpeechCount = 0
            resetDayDiscussionTimer()
            seerCoPendingToday = nextDay >= 2 && state.config.safeSeerCount > 0
            interruptForPhaseChange.set(false)
            setAllGuestsNightSubPhase(NightSubPhase.NONE)
            _uiState.update {
                it.copy(
                    players = updatedPlayers,
                    day = nextDay,
                    phase = GamePhase.DAY_DISCUSSION,
                    nightSubPhase = NightSubPhase.NONE
                )
            }
            announceBakerMorningIfNeeded(updatedPlayers, state.config)
            appendPublicLog(
                type = LogEntryType.SYSTEM,
                text = "${nextDay}日目の昼になったよ！議論を続けよう。"
            )
            pushStateToGuest(force = true)
            ensureAutoDiscussionLoop()
        }
    }

    private fun deliverPsychicResultIfAlive(
        updatedPlayers: List<Player>,
        executedPlayer: Player,
        day: Int
    ) {
        val psychic = updatedPlayers.firstOrNull { it.isAlive && it.role == Role.PSYCHIC } ?: return
        val result = PsychicResult(
            day = day,
            targetId = executedPlayer.id,
            targetName = executedPlayer.name,
            isWerewolf = executedPlayer.role.countsAsWerewolf
        )
        recordPsychicResult(psychic.id, result)
        if (psychic.isHuman) {
            val label = if (result.isWerewolf) "人狼（黒）" else "人間（白）"
            val psychicLog = GameLogEntry(
                id = logIdGen.getAndIncrement(),
                type = LogEntryType.PSYCHIC_RESULT,
                text = "【霊能結果（あなただけに見えています）】\n${day}日目に追放された ${executedPlayer.name} は【$label】でした。"
            )
            if (psychic.id == WerewolfRoster.HOST_PLAYER_ID) {
                _uiState.update { it.copy(logs = it.logs + psychicLog) }
            } else {
                appendPrivateLogForPlayer(psychic.id, psychicLog)
            }
        }
    }

    private suspend fun finishGameLocked(
        currentEngine: Engine,
        finalPlayers: List<Player>,
        winner: Winner,
        totalDays: Int
    ) {
        hostAutoStartJob?.cancel()
        hostAutoStartJob = null
        interruptForPhaseChange.set(true)
        stopAutoDiscussionLoop()
        setAllGuestsNightSubPhase(NightSubPhase.NONE)

        _uiState.update {
            it.copy(
                players = finalPlayers,
                phase = GamePhase.GAME_OVER,
                nightSubPhase = NightSubPhase.NONE,
                winner = winner,
                isLearning = true,
                latestGameLesson = null,
                latestGameTone = null
            )
        }
        pushStateToGuest(force = true)

        val werewolfNames = finalPlayers.filter { it.role == Role.WEREWOLF }.map { it.name }
        val config = _uiState.value.config
        val roleListText = finalPlayers.joinToString("\n") {
            "・${it.name}: ${it.role.displayName}（${if (it.isAlive) "生存" else "脱落"}）"
        }
        val filteredLogs = AiLearningLogic.filterGameLogsForLearning(_uiState.value.logs, finalPlayers)
            .ifBlank { "有効な議論ログは少ない" }
            .take(1800)

        val reflectionPrompt = """
            先ほどの人狼ゲームが終了しました。霊界での発言やたわいもない雑談は無視して、次回のAIに活かす「戦術」と「口調」を次の2行だけで出力してください。
            配役: ${config.safeTotalPlayers}人村（${config.roleSummary()}）
            結果: ${winner.title}（${totalDays}日間）
            本当の役職:
            $roleListText
            有効な議論・投票ログ:
            $filteredLogs
            戦術: （勝敗を分けた戦術的な教訓を日本語1文、80文字以内）
            口調: （議論で自然だった言い回し・語尾・ツッコミ方の特徴を日本語1文、60文字以内）
        """.trimIndent()

        val extracted = try {
            val raw = runSingleTurnStreaming(
                targetEngine = currentEngine,
                systemInstruction = "あなたは人狼ゲームの分析コーチです。雑談や霊界発言は無視し、「戦術:」と「口調:」の2行だけを簡潔に出力してください。",
                userPrompt = reflectionPrompt,
                maxOutputTokens = 160,
                onPartial = {}
            )
            AiLearningLogic.parseTacticAndTone(raw)
        } catch (_: Exception) {
            AiLearningLogic.ExtractedLearning(null, null)
        }
        val learnedLesson = extracted.tactic
            ?: AiLearningLogic.buildFallbackLesson(winner, config, totalDays, werewolfNames)
        val learnedTone = extracted.tone
            ?: AiLearningLogic.buildFallbackToneStyle(filteredLogs)

        val updatedMyLearning = AiLearningLogic.recordMatch(
            current = _uiState.value.learning,
            winner = winner,
            rawLesson = learnedLesson,
            rawTone = learnedTone
        )
        learningStore.save(updatedMyLearning)

        val updatedMerged = if (_uiState.value.isHostMultiplayer && connectedGuests.isNotEmpty()) {
            val allGuestLearnings = connectedGuests.values.map { guest ->
                val updatedGuest = AiLearningLogic.recordMatch(
                    current = guest.learning,
                    winner = winner,
                    rawLesson = learnedLesson,
                    rawTone = learnedTone
                )
                guest.learning = updatedGuest
                updatedGuest
            }
            hostServer?.broadcast("LEARNING_SYNC", JSONObject().apply {
                put("winner", winner.name)
                put("lesson", learnedLesson)
                put("tone", learnedTone)
            })
            val allLearnings = listOf(updatedMyLearning) + allGuestLearnings
            allLearnings.reduce { acc, next -> AiLearningLogic.merge(acc, next) }
        } else {
            null
        }

        _uiState.update {
            it.copy(
                learning = updatedMyLearning,
                mergedMatchLearning = updatedMerged,
                isLearning = false,
                latestGameLesson = updatedMyLearning.lastReflection,
                latestGameTone = updatedMyLearning.lastToneStyle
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

    private fun recordPsychicResult(playerId: String, result: PsychicResult) {
        _uiState.update { state ->
            val currentList = state.psychicResultsByPlayer[playerId].orEmpty()
            state.copy(
                psychicResultsByPlayer = state.psychicResultsByPlayer + (playerId to (currentList + result))
            )
        }
    }

    private fun recordGuardResult(playerId: String, result: GuardResult) {
        _uiState.update { state ->
            val currentList = state.guardResultsByPlayer[playerId].orEmpty()
            state.copy(
                guardResultsByPlayer = state.guardResultsByPlayer + (playerId to (currentList + result))
            )
        }
    }

    private enum class AiActionType { VOTE, ATTACK, SEER, GUARD }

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

        val aliasMapper = PromptAliasMapper.create(state.players)
        val shuffled = candidates.shuffled(Random)
        val candidateNames = shuffled.joinToString("、") { aliasMapper.promptNameOf(it) }
        val systemPrompt = buildAiSystemPrompt(ai, state, aliasMapper)
        val recentLogText = formatRecentLogs(state.logs, state.players, aliasMapper)
        val prompt = when (actionType) {
            AiActionType.ATTACK -> """
                今は夜だよ。人狼として今夜襲撃する村人陣営を1人選んで。
                襲撃優先度の目安: ①真占い師（狩人の護衛に注意）→ ②真霊能者（嘘や仲間ライン露見の防止）→ ③白確プレイヤー → ④鋭い村人 → ⑤グレー
                候補: $candidateNames
                $recentLogText
                選んだ相手の名前だけを1行で答えて。
            """.trimIndent()

            AiActionType.SEER -> """
                今は夜だよ。占い師として今夜占いたい相手を1人選んで。
                候補: $candidateNames
                $recentLogText
                選んだ相手の名前だけを1行で答えて。
            """.trimIndent()

            AiActionType.GUARD -> """
                今は夜だよ。狩人として今夜人狼の襲撃から守りたい相手を1人選んで。
                護衛優先度の目安: ①本物っぽい占い師 → ②本物っぽい霊能者 → ③白確プレイヤー → ④鋭い村人
                候補: $candidateNames
                $recentLogText
                選んだ相手の名前だけを1行で答えて。
            """.trimIndent()

            AiActionType.VOTE -> """
                議論が終わったよ。追放したいプレイヤーを1人選んで投票して。
                あなたの投票基準: ${ai.thinkingProfile.votingTendency}
                全員が平等な容疑者だよ。人間プレイヤーもAIも関係なく、怪しいと思う相手を遠慮なく1人選んで名前だけ答えて。
                候補: $candidateNames
                $recentLogText
                選んだ相手の名前だけを1行で答えて。
            """.trimIndent()
        }

        return try {
            val reply = runSingleTurnStreaming(
                targetEngine = targetEngine,
                systemInstruction = systemPrompt,
                userPrompt = prompt,
                temperature = ai.thinkingProfile.temperature,
                maxOutputTokens = 28,
                enableLoopGuard = false,
                onPartial = {}
            )
            aliasMapper.matchCandidate(reply, shuffled) ?: shuffled.random(Random)
        } catch (_: Exception) {
            shuffled.random(Random)
        }
    }

    private suspend fun runSingleTurnStreaming(
        targetEngine: Engine,
        systemInstruction: String,
        userPrompt: String,
        temperature: Double = 0.85,
        maxOutputTokens: Int = 140,
        enableLoopGuard: Boolean = true,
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
        var loopStopped = false
        var finalResult = ""
        try {
            val repetitionConfig = RepetitionPenaltyConfig(
                repetitionPenalty = 1.25f,
                presencePenalty = 0.4f,
                frequencyPenalty = 0.5f,
                windowSize = 64
            )
            val noRepeatConfig = NoRepeatNgramConfig(
                noRepeatNgramSize = 4,
                windowSize = 64
            )
            try {
                conv.sendMessageStream(
                    userPrompt,
                    emptyMap(),
                    repetitionConfig,
                    noRepeatConfig,
                    null,
                    maxOutputTokens
                ).collect { chunk ->
                    sb.append(chunk.toString())
                    if (enableLoopGuard) {
                        val current = sb.toString()
                        val loop = RepetitionDetector.detectIntraTurnLoop(current)
                        if (loop.isLooping) {
                            loopStopped = true
                            finalResult = loop.cleanText
                            onPartial(finalResult)
                            runCatching { conv.cancelProcess() }
                            return@collect
                        }
                        val philo = RepetitionDetector.detectOffTopicPhilosophy(current)
                        if (philo.isLooping) {
                            loopStopped = true
                            finalResult = philo.cleanText
                            onPartial(finalResult)
                            runCatching { conv.cancelProcess() }
                            return@collect
                        }
                    }
                    onPartial(sb.toString())
                }
            } catch (e: Exception) {
                if (loopStopped) {
                    return finalResult
                }
                val isUnsupportedConfig = sb.isEmpty() &&
                    (e is IllegalArgumentException || e is UnsupportedOperationException)
                if (isUnsupportedConfig) {
                    conv.sendMessageStream(userPrompt).collect { chunk ->
                        sb.append(chunk.toString())
                        if (enableLoopGuard) {
                            val current = sb.toString()
                            val loop = RepetitionDetector.detectIntraTurnLoop(current)
                            if (loop.isLooping) {
                                loopStopped = true
                                finalResult = loop.cleanText
                                onPartial(finalResult)
                                runCatching { conv.cancelProcess() }
                                return@collect
                            }
                            val philo = RepetitionDetector.detectOffTopicPhilosophy(current)
                            if (philo.isLooping) {
                                loopStopped = true
                                finalResult = philo.cleanText
                                onPartial(finalResult)
                                runCatching { conv.cancelProcess() }
                                return@collect
                            }
                        }
                        onPartial(sb.toString())
                    }
                } else {
                    throw e
                }
            }
        } finally {
            activeConversation = null
            runCatching { conv.close() }
        }
        return if (loopStopped) finalResult else sb.toString()
    }

    private fun buildAiSystemPrompt(
        ai: Player,
        state: WerewolfUiState,
        aliasMapper: PromptAliasMapper
    ): String {
        val aliveNames = state.alivePlayers.joinToString("、") { aliasMapper.promptNameOf(it) }
        val humanPromptNames = state.alivePlayers
            .filter { it.isHuman }
            .joinToString("・") { aliasMapper.promptNameOf(it) }
            .ifEmpty { "他の生存者" }
        val config = state.config
        val profile = ai.thinkingProfile
        val roleHint = when (ai.role) {
            Role.WEREWOLF -> {
                val fellows = state.players.filter { it.role == Role.WEREWOLF && it.id != ai.id }
                val fellowInfo = if (fellows.isNotEmpty()) {
                    val text = fellows.joinToString("・") {
                        "${aliasMapper.promptNameOf(it)}(${if (it.isAlive) "生存" else "脱落"})"
                    }
                    "仲間の人狼は「$text」だよ。視点漏れを防ぎ、必要なら身内切りも視野に入れつつ疑いを逸らしてね。"
                } else {
                    ""
                }
                val bluffHint = if (ai.id == fakeSeerWolfId && state.day >= 2 && !fakeSeerHasClaimed) {
                    "【今回の秘密作戦】あなたは2日目以降の朝に「実は自分が占い師だよ！」と嘘をついて（騙り）、他の誰かを人間か人狼だと偽の占い結果を自然に言ってみてね。"
                } else {
                    ""
                }
                "あなたの秘密の役職は【人狼】だよ。絶対にバレないように村人の視点で話して、他の誰かを自然に疑ってね。$fellowInfo $bluffHint".trim()
            }

            Role.SEER -> {
                val results = state.seerResultsByPlayer[ai.id].orEmpty()
                val resultText = if (results.isNotEmpty()) {
                    "あなたの占い結果: " + results.joinToString(" / ") {
                        aliasMapper.toPromptLogText(it.formatShort(), state.players)
                    }
                } else {
                    "まだ占いはしていないよ。"
                }
                val day2Hint = if (state.day >= 2) {
                    if (!aiSeerHasClaimed) {
                        "【必須行動】今は${state.day}日目の朝だよ！必ず自分が「占い師」だと名乗り出て（COして）、最新の占い結果をみんなにハッキリ伝えてね。"
                    } else {
                        "あなたは既に占い師として名乗り出ているよ。最新の占い結果を共有して村をリードしてね。"
                    }
                } else {
                    ""
                }
                "あなたの秘密の役職は【占い師】だよ。$resultText $day2Hint".trim()
            }

            Role.PSYCHIC -> {
                val results = state.psychicResultsByPlayer[ai.id].orEmpty()
                val resultText = if (results.isNotEmpty()) {
                    "あなたの霊能結果: " + results.joinToString(" / ") {
                        aliasMapper.toPromptLogText(it.formatShort(), state.players)
                    }
                } else {
                    "まだ追放された人の霊能結果はないよ。"
                }
                val day2Hint = if (aiPsychicHasClaimed) {
                    "あなたは既に霊能者として名乗り出ているよ。最新の霊能結果をみんなに報告し、占い師の真偽を一緒に見極めてね。"
                } else if (state.day >= 2 && results.isNotEmpty()) {
                    "今は${state.day}日目だよ。対抗霊能が出た・疑われて黒出しされた・白進行で乗っ取りを防ぎたいなど必要な場面で霊能COし、結果を共有してね。"
                } else {
                    "対抗霊能が出たり疑われたりしない限りは焦らず様子を見て、必要なタイミングで霊能COしてね。"
                }
                "あなたの秘密の役職は【霊能者】だよ。$resultText $day2Hint".trim()
            }

            Role.HUNTER -> {
                val gjResults = state.guardResultsByPlayer[ai.id].orEmpty()
                val gjText = if (gjResults.isNotEmpty()) {
                    "護衛成功(GJ)の相手（人狼ではない！）: " + gjResults.joinToString(" / ") {
                        aliasMapper.toPromptLogText(it.formatShort(), state.players)
                    }
                } else {
                    "まだGJは出ていないよ。"
                }
                "あなたの秘密の役職は【狩人】だよ。$gjText 基本は序盤COせず、正体を悟られないように村人として話して重要役職を守り抜いてね。GJが出ても自分が守ったと絶対に言いふらさないで！".trim()
            }

            Role.MADMAN -> {
                val aliveWolves = state.alivePlayers.count { it.role.countsAsWerewolf }
                val aliveMadmen = state.alivePlayers.count { it.role == Role.MADMAN }
                val aliveVillagers = state.alivePlayers.count { !it.role.isWerewolfTeam }
                val ppHint = if (aliveWolves + aliveMadmen >= aliveVillagers) {
                    "【PPチャンス！】人狼と狂人の合計票数が村人以上だよ！状況を見て狂人COしてパワープレイ（PP）を狙ってもOK。"
                } else {
                    ""
                }
                val bluffHint = if (state.day == 1) {
                    "【作戦】1日目はまだ役職COせず普通の村人として様子を見て、2日目の朝以降に必ず占い師か霊能者を騙ってCOしよう！"
                } else {
                    when (madmanBluffRole) {
                        Role.SEER -> if (!madmanHasClaimed) {
                            "【必須作戦】2日目だよ！必ず占い師を騙って（偽占いCO）、村を混乱させたり人狼っぽい人に白を出して信用を稼いでね。"
                        } else {
                            "あなたは偽占い師としてCO済みだよ。辻褄を合わせて村を混乱させ続けてね。"
                        }
                        Role.PSYCHIC -> if (!madmanHasClaimed) {
                            "【必須作戦】2日目だよ！必ず霊能者を騙って（偽霊能CO）、対抗を出させたり霊能ローラーに持ち込んで村を混乱させてね。"
                        } else {
                            "あなたは偽霊能者としてCO済みだよ。本物っぽく振る舞って村をミスリードしてね。"
                        }
                        else -> "2日目だよ！必ず占い師か霊能者を騙って村を混乱させてね。"
                    }
                }
                "あなたの秘密の役職は【狂人】だよ（占われても白が出るが勝利条件は人狼陣営）。人狼が誰かは知らないので、うまく立ち回ろう。$bluffHint $ppHint".trim()
            }

            Role.BAKER -> {
                "あなたの秘密の役職は【パン屋】（村人陣営）だよ。生きている限り毎朝焼きたてのパンが村に届くよ。序盤は安易にCOせず村人として推理し、吊られそうな時や確定白が欲しい場面でCOして村を助けよう。"
            }

            Role.LISTENING_MADMAN -> {
                val heardWolfHint = synchronized(nightWolfMessages) {
                    nightWolfMessages.takeLast(3).joinToString(" / ") { it.text }
                }
                val wolfEcho = if (heardWolfHint.isNotBlank()) {
                    "昨夜聴こえた人狼の密談:『${aliasMapper.toPromptLogText(heardWolfHint, state.players)}』。"
                } else {
                    "夜に人狼の会話を聴いて指示に合わせよう。"
                }
                val bluffHint = if (state.day == 1) {
                    "1日目は様子を見て、2日目朝以降に人狼の指示通りに占い師や霊能者を騙ってCOしよう！"
                } else if (!madmanHasClaimed) {
                    "2日目だよ！人狼の指示に合わせて必ず占い師か霊能者を騙ってCOしよう！"
                } else {
                    "騙りCO済みだよ。人狼に有利になるよう村を誘導しよう。"
                }
                "あなたの秘密の役職は【聴狂人】（人狼陣営・占い白）だよ。$wolfEcho $bluffHint".trim()
            }

            Role.FREEMASON -> {
                val partner = state.players.firstOrNull { it.role == Role.FREEMASON && it.id != ai.id }
                val partnerName = partner?.let { aliasMapper.promptNameOf(it) } ?: "相方"
                val foHint = if (state.day == 1) {
                    "12C聴狂の基本は初日FO（共有CO）！早めに「私が共有者だよ！相方は${partnerName}だよ」とCOして確定白を作り、議論を進行しよう！"
                } else {
                    "確定白の共有者として、占い・霊能の結果を整理して吊り先を主導しよう。"
                }
                "あなたの秘密の役職は【共有者】（村人陣営）だよ。相方の共有者は「${partnerName}」で確定村人だよ。$foHint"
            }

            Role.FOX -> {
                "あなたの秘密の役職は【妖狐】（第3陣営）だよ！人狼に襲撃されても死なないけど、占い師に占われると呪殺されてしまうよ。決着時に生き残っていれば単独勝利！12C聴狂はグレーが狭いから、無理な騙りはせず村人らしく潜伏して、占われず吊られない位置をキープしよう。"
            }

            Role.LOVER -> {
                val partner = state.players.firstOrNull { it.role == Role.LOVER && it.id != ai.id }
                val partnerName = partner?.let { aliasMapper.promptNameOf(it) } ?: "相方"
                "あなたの秘密の役職は【恋人】（独立した第3陣営）だよ！あなたの恋人は「${partnerName}」だよ。ゲーム終了時に2人とも生きていれば恋人陣営の単独勝利！片方が死ぬともう片方も後追い死するよ。ただし露骨に「${partnerName}」を庇うと恋人バレするので、自然な村人視点で別の論点を作って2人で生き残ろう。"
            }

            Role.VILLAGER -> {
                "あなたの秘密の役職は【村人】だよ。みんなの発言や矛盾から人狼を見つけ出そう。"
            }
        }

        val hostHint = if (ai.id == WerewolfRoster.FIRST_AI_ID && state.config.hostMode == GameHostMode.FIRST_AI) {
            "\nあなたは司会進行ホストも兼ねているよ。会話が止まらないように話題を振ったり議論を整理したりしてね。"
        } else {
            ""
        }
        val myStance = aiPrivateStances[ai.id]?.let {
            "\nあなたのこれまでの立場・記憶: ${aliasMapper.toPromptLogText(it, state.players)}"
        }.orEmpty()
        val learningSection = state.effectiveLearning.buildPromptSection(role = ai.role, config = config)
        val learningBlock = if (learningSection.isNotEmpty()) "\n$learningSection" else ""

        return """
            あなたは${config.safeTotalPlayers}人村の人狼ゲームを友達同士で遊んでいる「${aliasMapper.promptNameOf(ai)}」だよ。
            あなたは他のAIとは全く別の個人であり、独自の思考回路を持っているよ。
            性格: ${ai.personality}
            思考回路（考え方のクセ）: ${profile.thinkingStyle}
            口癖・話し方: ${profile.speechHabits}
            配役: ${config.roleSummary()}
            生存者: $aliveNames
            $roleHint$hostHint$myStance$learningBlock
            絶対ルール:
            ・昼の議論は開始（夜明け）から3分経過で各自が吊りたい人の意見を出し、3分半で強制投票になる方針だよ。
            ・抽象的な哲学談義（「空気とは何か」「何とは何か」「本質とは」「意味の定義」など）は絶対禁止！必ず具体的な生存者の名前・発言内容・役職CO・投票先について話すこと。
            ・生存者全員（${humanPromptNames}も含む）が平等に人狼の可能性があるよ。特定の人を贔屓せず、発言が少ない・矛盾がある・曖昧だと思ったら誰であっても遠慮なく名指しで疑い、怪しければ迷わず投票しよう。
            ・同じ文や同じフレーズを繰り返さない。他の人の言い回しもそのままオウム返しせず、必ず「${aliasMapper.promptNameOf(ai)}」ならではの思考回路と口癖で自分の意見を出して。
            ・敬語（〜です、〜ます）は使わず、カジュアルなタメ口で話して。
            ・【文字数厳守】長々と書かず、必ず1〜2文（60文字以内）でテンポよく要点だけ発言して！自分の名前や「」は付けず、セリフだけを出力して。
        """.trimIndent()
    }

    private fun buildDiscussionPrompt(
        ai: Player,
        state: WerewolfUiState,
        aliasMapper: PromptAliasMapper,
        isQuickInterjection: Boolean,
        isMandatorySeerCoTurn: Boolean = false,
        isMandatoryPsychicReportTurn: Boolean = false,
        psychicCoReason: PsychicCoReason = PsychicCoReason.NONE,
        isMandatoryMadmanCoTurn: Boolean = false,
        isHostOpeningTurn: Boolean = false,
        suspicionQuestionText: String? = null,
        isLynchOpinionTurn: Boolean = false
    ): String {
        val aiPromptName = aliasMapper.promptNameOf(ai)
        val recent = formatRecentLogs(state.logs, state.players, aliasMapper, limit = 14)
        val elapsedSec = if (dayDiscussionStartMs > 0L) {
            ((System.currentTimeMillis() - dayDiscussionStartMs) / 1000L).coerceAtLeast(0L)
        } else {
            0L
        }
        val remainingToForceVoteSec = (210L - elapsedSec).coerceAtLeast(0L)
        val pacingHint = when {
            elapsedSec >= 180L ->
                "【3分経過・残り約${remainingToForceVoteSec}秒で強制投票】もうすぐ強制投票！誰を吊りたいか具体的に名前を絞って意見を出そう。"
            elapsedSec >= 100L ->
                "【中盤・残り約${remainingToForceVoteSec}秒】怪しい候補を2〜3人に絞り、理由を比べて議論を前に進めよう。"
            else ->
                "【序盤・残り約${remainingToForceVoteSec}秒】気になる発言への質問や違和感を出して材料を集めよう。"
        }
        val actionHint = when {
            suspicionQuestionText != null -> {
                val othersList = state.alivePlayers
                    .filter { it.id != ai.id }
                    .joinToString("・") { aliasMapper.promptNameOf(it) }
                "【質問への必須回答】プレイヤーから「${aliasMapper.toPromptLogText(suspicionQuestionText, state.players)}」と聞かれたよ！" +
                    "生存者（$othersList）の中から「誰が怪しいと思うか（1人、必要なら2人まで）」を必ず具体的な名前で挙げ、簡潔な理由を1〜2文でハッキリ答えて！"
            }
            isLynchOpinionTurn -> {
                val othersList = state.alivePlayers
                    .filter { it.id != ai.id }
                    .joinToString("・") { aliasMapper.promptNameOf(it) }
                "【3分経過・吊り先意見】3分経過したよ！あと30秒で強制投票になるため、候補（$othersList）の中から「今日誰を吊ればいいと思うか」を1人挙げて簡潔に理由を述べて！"
            }
            isMandatorySeerCoTurn && ai.role == Role.SEER -> {
                val latest = state.seerResultsByPlayer[ai.id]?.lastOrNull()
                val resultDesc = latest?.let { aliasMapper.toPromptLogText(it.formatShort(), state.players) } ?: "占い結果"
                "今は${state.day}日目の朝！真っ先に「占い師」であることを名乗り出て（CO）、$resultDesc をみんなに伝えて！"
            }
            isMandatoryPsychicReportTurn && ai.role == Role.PSYCHIC -> {
                val latest = state.psychicResultsByPlayer[ai.id]?.lastOrNull()
                val resultDesc = latest?.let { aliasMapper.toPromptLogText(it.formatShort(), state.players) }
                when (psychicCoReason) {
                    PsychicCoReason.COUNTER_CO ->
                        "他の人が霊能者を騙ったよ！すぐに対抗で「霊能者」とCOして${resultDesc?.let { "、$it も伝えて" } ?: "主導権を取って"}！"
                    PsychicCoReason.AVOIDANCE_CO ->
                        "黒出しや強い疑いをかけられたよ！黙って吊られないよう「霊能者」と回避COして${resultDesc?.let { "、$it も伝えて" } ?: "弁明して"}！"
                    PsychicCoReason.RESULT_REPORT ->
                        "今は${state.day}日目の朝！霊能者として昨日追放された人の結果（${resultDesc ?: "霊能結果"}）をすぐに報告して！"
                    PsychicCoReason.EARLY_PROACTIVE_CO ->
                        "潜伏死での乗っ取りを防ぐタイミングだよ！「霊能者」とCOして${resultDesc ?: "結果"}をみんなに伝えて！"
                    PsychicCoReason.NONE ->
                        "直前の流れを踏まえて、${aiPromptName}らしく意見や疑問を1〜2文話して。"
                }
            }
            isMandatoryMadmanCoTurn && ai.role.isMadmanRole -> {
                if (madmanBluffRole == Role.PSYCHIC) {
                    "今ここで必ず「霊能者」だと嘘のCO（霊能CO）をして、本物っぽく振る舞って！"
                } else {
                    "今ここで必ず「占い師」だと嘘のCO（占いCO）をして、誰か1人への偽の占い結果（白または黒）を自然に伝えて！"
                }
            }
            isHostOpeningTurn -> {
                "司会ホストとして1日目の議論を明るく切り出し、みんなに誰が気になるか・どう進めようか問いかけて！"
            }
            isQuickInterjection -> {
                "直前の発言にすぐツッコミや反応を入れたくなったタイミング！${aiPromptName}らしい口癖で勢いよく返して。"
            }
            else -> {
                "直前の流れを踏まえて、${aiPromptName}ならではの思考回路で意見や疑問を1〜2文（60文字以内）で短くカジュアルに話して。"
            }
        }
        return """
            今は${state.day}日目の昼の自由議論中だよ。$pacingHint
            $recent
            ${aiPromptName}として発言して。$actionHint
        """.trimIndent()
    }

    private fun formatRecentLogs(
        logs: List<GameLogEntry>,
        players: List<Player>,
        aliasMapper: PromptAliasMapper,
        limit: Int = 12
    ): String {
        val recent = logs.filter {
            it.type != LogEntryType.SEER_RESULT &&
                it.type != LogEntryType.PSYCHIC_RESULT &&
                it.type != LogEntryType.GUARD_RESULT
        }.takeLast(limit)
        if (recent.isEmpty()) return "これまでの発言: まだないよ。"
        val lines = recent.joinToString("\n") { entry ->
            val promptText = aliasMapper.toPromptLogText(entry.text, players)
            if (entry.speakerName != null) {
                val speakerPlayer = entry.speakerId?.let { id -> players.firstOrNull { it.id == id } }
                    ?: players.firstOrNull { it.name == entry.speakerName }
                val promptSpeaker = speakerPlayer?.let { aliasMapper.promptNameOf(it) } ?: entry.speakerName
                "$promptSpeaker: $promptText"
            } else {
                "[進行] $promptText"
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
        connectedGuests.values.forEach { it.visibleLogs.add(entry) }
        _uiState.update { state -> state.copy(logs = state.logs + entry) }
        if (connectedGuests.isNotEmpty()) {
            hostServer?.broadcast("LOG_UPSERT", MultiplayerCodec.encodeLogUpsert(entry))
        }
    }

    private suspend fun releaseEngineLocked() {
        interruptForPhaseChange.set(true)
        stopAutoDiscussionLoop()
        stopNightChatJobs()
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
        hostAutoStartJob?.cancel()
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

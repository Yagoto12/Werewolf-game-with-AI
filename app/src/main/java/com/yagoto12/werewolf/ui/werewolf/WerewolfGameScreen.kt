package com.yagoto12.werewolf.ui.werewolf

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HowToVote
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yagoto12.werewolf.game.GameHostMode
import com.yagoto12.werewolf.game.GameLogEntry
import com.yagoto12.werewolf.game.GamePhase
import com.yagoto12.werewolf.game.LogEntryType
import com.yagoto12.werewolf.game.NightChatChannel
import com.yagoto12.werewolf.game.NightSubPhase
import com.yagoto12.werewolf.game.Player
import com.yagoto12.werewolf.game.Role
import com.yagoto12.werewolf.game.WerewolfUiState
import com.yagoto12.werewolf.game.WerewolfViewModel
import com.yagoto12.werewolf.game.Winner

@Composable
fun WerewolfApp(
    viewModel: WerewolfViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    when (uiState.phase) {
        GamePhase.START -> {
            WerewolfStartScreen(
                uiState = uiState,
                onStartGame = { viewModel.startNewGame() },
                onSelectSoloMode = { viewModel.selectSoloMode() },
                onStartHostMode = { viewModel.startHostMode() },
                onStartGuestMode = { viewModel.startGuestMode() },
                onStartOnlineMatchmaking = { viewModel.startOnlineMatchmaking() },
                onCancelOnlineMatchmaking = { viewModel.cancelOnlineMatchmaking() },
                onToggleSpectatorMode = { viewModel.setSpectatorMode(it) },
                onSelectTransportMode = { viewModel.selectConnectionTransportMode(it) },
                onConnectNearbyPeer = { viewModel.connectToNearbyPeer(it) },
                onRefreshNearbyPeers = { viewModel.refreshNearbyPeers() },
                onConnectHostManual = { viewModel.connectToHostManual(it) },
                onDisconnectMultiplayer = { viewModel.disconnectMultiplayer() },
                onOpenOnlineObserver = { viewModel.openOnlineObserver() },
                onUpdateMyPlayerName = { viewModel.updateMyPlayerName(it) },
                onUpdateTotalPlayers = { viewModel.updateTotalPlayers(it) },
                onUpdateWerewolfCount = { viewModel.updateWerewolfCount(it) },
                onUpdateSeerCount = { viewModel.updateSeerCount(it) },
                onUpdatePsychicCount = { viewModel.updatePsychicCount(it) },
                onUpdateHunterCount = { viewModel.updateHunterCount(it) },
                onUpdateMadmanCount = { viewModel.updateMadmanCount(it) },
                onUpdateListeningMadmanCount = { viewModel.updateListeningMadmanCount(it) },
                onUpdateFreemasonCount = { viewModel.updateFreemasonCount(it) },
                onUpdateFoxCount = { viewModel.updateFoxCount(it) },
                onApply12CPreset = { viewModel.apply12CListeningMadmanPreset() },
                onUpdateBakerCount = { viewModel.updateBakerCount(it) },
                onUpdateLoversCount = { viewModel.updateLoversCount(it) },
                onUpdateHostMode = { viewModel.updateHostMode(it) },
                onUpdateCpuName = { index, name -> viewModel.updateCpuName(index, name) },
                onResetCpuNames = { viewModel.resetCpuNames() },
                onSelectModel = { viewModel.selectModel(it) },
                onToggleGuestGemma31b = { viewModel.setGuestGemma31bEnabled(it) },
                onResetLearning = { viewModel.resetLearning() },
                onDownloadModel = { viewModel.startDownload() },
                onCancelDownload = { viewModel.cancelDownload() },
                onRecheckModel = { viewModel.checkAndLoadModel() },
                onSwitchBackend = { viewModel.switchBackend(it) }
            )
        }

        GamePhase.ONLINE_OBSERVER -> {
            OnlineObserverScreen(
                uiState = uiState,
                onBack = { viewModel.closeOnlineObserver() },
                onAnalyzeLog = { viewModel.analyzeOnlineLog(it) }
            )
        }

        else -> {
            WerewolfGameScreen(
                uiState = uiState,
                onBackToStart = { viewModel.returnToStart() },
                onBeginDiscussion = { viewModel.beginDayDiscussion() },
                onSendMessage = { viewModel.sendHumanMessage(it) },
                onToggleAutoChat = { viewModel.toggleAutoChat() },
                onMoveToVote = { viewModel.moveToVoting() },
                onSubmitVote = { viewModel.submitVote(it) },
                onSubmitSeerInspection = { viewModel.submitSeerInspection(it) },
                onSubmitHunterGuard = { viewModel.submitHunterGuard(it) },
                onSubmitNightAttack = { viewModel.submitNightAttack(it) },
                onSendNightChat = { viewModel.sendNightChatMessage(it) },
                onRequestNightExtension = { viewModel.requestNightChatExtension() },
                onSelectNightTarget = { viewModel.selectNightChatTarget(it) },
                onPlayAgain = { viewModel.startNewGame() }
            )
        }
    }
}

private fun triggerNightSelectionVibration(context: Context) {
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator?.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0, 220, 120, 260), -1)
            )
        } else {
            @Suppress("DEPRECATION")
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(
                    VibrationEffect.createWaveform(longArrayOf(0, 220, 120, 260), -1)
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(350L)
            }
        }
    }
}

@Composable
private fun WerewolfGameScreen(
    uiState: WerewolfUiState,
    onBackToStart: () -> Unit,
    onBeginDiscussion: () -> Unit,
    onSendMessage: (String) -> Unit,
    onToggleAutoChat: () -> Unit,
    onMoveToVote: () -> Unit,
    onSubmitVote: (String) -> Unit,
    onSubmitSeerInspection: (String) -> Unit,
    onSubmitHunterGuard: (String) -> Unit,
    onSubmitNightAttack: (String) -> Unit,
    onSendNightChat: (String) -> Unit,
    onRequestNightExtension: () -> Unit,
    onSelectNightTarget: (String) -> Unit,
    onPlayAgain: () -> Unit
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    var nightInputText by rememberSaveable { mutableStateOf("") }
    val myPlayerId = uiState.myPlayerId
    val context = LocalContext.current

    // Vibrate device when night secret chat reaches 10 seconds remaining
    LaunchedEffect(uiState.nightVibrateTrigger) {
        if (uiState.nightVibrateTrigger > 0 &&
            uiState.phase == GamePhase.NIGHT_ACTION &&
            uiState.nightSubPhase == NightSubPhase.NIGHT_CHAT
        ) {
            triggerNightSelectionVibration(context)
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxSize()
            .displayCutoutPadding()
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Fullscreen Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackToStart, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "戻る")
                }
                Column(modifier = Modifier.weight(1f)) {
                    val phaseTitle = when (uiState.phase) {
                        GamePhase.ROLE_REVEAL -> "役職発表"
                        GamePhase.DAY_DISCUSSION -> "${uiState.day}日目・自由議論"
                        GamePhase.DAY_VOTE -> "${uiState.day}日目・投票"
                        GamePhase.NIGHT_ACTION -> "${uiState.day}日目・夜"
                        GamePhase.GAME_OVER -> "ゲーム終了"
                        GamePhase.START, GamePhase.ONLINE_OBSERVER -> "AI 人狼"
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = phaseTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        val myRole = uiState.myPlayer?.role
                        if (uiState.isSpectator) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "👁️ 観戦中",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        } else if (myRole != null && uiState.phase != GamePhase.ROLE_REVEAL) {
                            Spacer(modifier = Modifier.width(8.dp))
                            val roleSuffix = if (uiState.isGuest) "(子機)" else if (uiState.isHostMultiplayer) "(親機)" else ""
                            Text(
                                text = "${myRole.displayName}$roleSuffix",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = when (myRole) {
                                    Role.WEREWOLF, Role.MADMAN, Role.LISTENING_MADMAN -> MaterialTheme.colorScheme.error
                                    Role.SEER, Role.LOVER, Role.FOX -> MaterialTheme.colorScheme.tertiary
                                    Role.PSYCHIC, Role.FREEMASON -> MaterialTheme.colorScheme.secondary
                                    Role.HUNTER, Role.BAKER, Role.VILLAGER -> MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }
                }
                if (uiState.phase == GamePhase.DAY_DISCUSSION && !uiState.isGuest) {
                    IconButton(onClick = onToggleAutoChat, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = if (uiState.isAutoChatEnabled) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (uiState.isAutoChatEnabled) "自動議論を一時停止" else "自動議論を再開"
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    FilledTonalButton(
                        onClick = onMoveToVote,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Rounded.HowToVote, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        val voteBtnLabel = if (uiState.config.hostMode == GameHostMode.FIRST_AI) "今すぐ投票" else "投票へ"
                        Text(voteBtnLabel, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            HorizontalDivider()

            when (uiState.phase) {
                GamePhase.ROLE_REVEAL -> {
                    RoleRevealView(
                        isSpectator = uiState.isSpectator,
                        allPlayers = uiState.players,
                        myPlayer = uiState.myPlayer,
                        fellowWerewolves = uiState.fellowWerewolves,
                        fellowLovers = uiState.fellowLovers,
                        fellowFreemasons = uiState.fellowFreemasons,
                        isGuest = uiState.isGuest,
                        hostMode = uiState.config.hostMode,
                        hostName = uiState.gameHostName,
                        startsFromFirstNight = uiState.startsFromFirstNight,
                        onBeginDiscussion = onBeginDiscussion
                    )
                }

                GamePhase.GAME_OVER -> {
                    GameOverView(
                        uiState = uiState,
                        onPlayAgain = onPlayAgain,
                        onBackToStart = onBackToStart
                    )
                }

                else -> {
                    PlayerStatusStrip(
                        players = uiState.players,
                        myPlayerId = myPlayerId,
                        hostPlayerId = uiState.gameHostPlayerId,
                        revealAllRoles = uiState.isSpectator || uiState.phase == GamePhase.GAME_OVER
                    )
                    SecretInfoBanner(uiState = uiState)
                    HorizontalDivider()

                    GameLogList(
                        logs = uiState.logs,
                        myPlayerId = myPlayerId,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )

                    if (uiState.isAiThinking || uiState.sendingAiNames.isNotEmpty() || uiState.activeSpeakerName != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "送信中…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    uiState.errorMessage?.let { err ->
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = err,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    HorizontalDivider()

                    when (uiState.phase) {
                        GamePhase.DAY_DISCUSSION -> {
                            val meAlive = uiState.myPlayer?.isAlive == true
                            if (meAlive) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    if (!uiState.isSpectator && uiState.myPlayer?.role == Role.SEER && uiState.day == 2) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "🔮 2日目の朝です！占い結果のCOを検討しましょう。",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    DiscussionInputBar(
                                        value = inputText,
                                        onValueChange = { inputText = it },
                                        onSend = {
                                            val msg = inputText
                                            inputText = ""
                                            onSendMessage(msg)
                                        }
                                    )
                                }
                            } else if (!uiState.isGuest) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onToggleAutoChat,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(if (uiState.isAutoChatEnabled) "観戦を一時停止" else "観戦を再開")
                                    }
                                    Button(
                                        onClick = onMoveToVote,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("投票へ進む")
                                    }
                                }
                            } else {
                                Text(
                                    text = "脱落しました。観戦中です…",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }

                        GamePhase.DAY_VOTE -> {
                            val me = uiState.myPlayer
                            if (me != null && me.isAlive && !uiState.myHasVoted) {
                                TargetSelectionPanel(
                                    title = "追放するプレイヤーに投票",
                                    candidates = uiState.alivePlayers.filter { it.id != myPlayerId },
                                    actionLabel = "投票",
                                    accentType = SelectionAccent.PRIMARY,
                                    onSelect = onSubmitVote
                                )
                            } else if (uiState.isSpectator) {
                                Text(
                                    text = "👁️ 観戦中：投票を集計しています…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            } else if (uiState.myHasVoted) {
                                Text(
                                    text = "投票済み！他のプレイヤーの投票を待っています…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }

                        GamePhase.NIGHT_ACTION -> {
                            when (uiState.nightSubPhase) {
                                NightSubPhase.HUMAN_SEER -> {
                                    val inspectedIds = uiState.mySeerResults.map { it.targetId }.toSet()
                                    val candidates = uiState.alivePlayers
                                        .filter { it.id != myPlayerId && it.id !in inspectedIds }
                                        .ifEmpty { uiState.alivePlayers.filter { it.id != myPlayerId } }
                                    TargetSelectionPanel(
                                        title = "今夜占う相手を選んでください",
                                        candidates = candidates,
                                        actionLabel = "占う",
                                        accentType = SelectionAccent.SEER,
                                        onSelect = onSubmitSeerInspection
                                    )
                                }

                                NightSubPhase.HUMAN_HUNTER -> {
                                    TargetSelectionPanel(
                                        title = "今夜守る相手を選んでください",
                                        candidates = uiState.alivePlayers.filter { it.id != myPlayerId },
                                        actionLabel = "護衛",
                                        accentType = SelectionAccent.PRIMARY,
                                        onSelect = onSubmitHunterGuard
                                    )
                                }

                                NightSubPhase.HUMAN_WEREWOLF -> {
                                    TargetSelectionPanel(
                                        title = "今夜襲撃する相手を選んでください",
                                        candidates = uiState.alivePlayers.filter { !it.role.countsAsWerewolf },
                                        actionLabel = "襲撃",
                                        accentType = SelectionAccent.DANGER,
                                        onSelect = onSubmitNightAttack
                                    )
                                }

                                NightSubPhase.NIGHT_CHAT -> {
                                    NightSecretChatPanel(
                                        uiState = uiState,
                                        inputText = nightInputText,
                                        onInputChange = { nightInputText = it },
                                        onSend = {
                                            val msg = nightInputText
                                            nightInputText = ""
                                            onSendNightChat(msg)
                                        },
                                        onRequestExtension = onRequestNightExtension,
                                        onSelectTarget = onSelectNightTarget
                                    )
                                }

                                NightSubPhase.WAITING_PARTNER -> {
                                    Text(
                                        text = "夜が更けています…（他の役職が秘密の相談・行動中）",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }

                                else -> Unit
                            }
                        }

                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun SecretInfoBanner(uiState: WerewolfUiState) {
    val fellows = uiState.fellowWerewolves
    val lovers = uiState.fellowLovers
    val seerResults = if (uiState.isSpectator) uiState.allSeerResults else uiState.mySeerResults
    val psychicResults = if (uiState.isSpectator) uiState.allPsychicResults else uiState.myPsychicResults
    val guardResults = if (uiState.isSpectator) uiState.allGuardResults else uiState.myGuardResults
    if (fellows.isEmpty() && lovers.isEmpty() && seerResults.isEmpty() && psychicResults.isEmpty() && guardResults.isEmpty()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (fellows.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "仲間の人狼: ${fellows.joinToString("・") { "${it.name}(${if (it.isAlive) "生存" else "脱落"})" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        if (lovers.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "💘 恋人パートナー: ${lovers.joinToString("・") { "${it.name}(${if (it.isAlive) "生存" else "脱落"})" }}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        if (seerResults.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "占い記録: ${seerResults.joinToString(" / ") { it.formatShort() }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        if (psychicResults.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "霊能記録: ${psychicResults.joinToString(" / ") { it.formatShort() }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        if (guardResults.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "護衛記録: ${guardResults.joinToString(" / ") { it.formatShort() }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun RoleRevealView(
    isSpectator: Boolean,
    allPlayers: List<Player>,
    myPlayer: Player?,
    fellowWerewolves: List<Player>,
    fellowLovers: List<Player>,
    fellowFreemasons: List<Player>,
    isGuest: Boolean,
    hostMode: GameHostMode,
    hostName: String,
    startsFromFirstNight: Boolean,
    onBeginDiscussion: () -> Unit
) {
    if (isSpectator) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "👁️ 観戦モード：配役一覧",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "全員の役職と各陣営の秘密チャットを観戦できます。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        allPlayers.forEach { p ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
                            ) {
                                Text(
                                    text = "${p.name}: ${p.role.displayName}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    if (isGuest) {
                        Text(
                            text = "親機が観戦を開始するのを待っています…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    } else {
                        Button(
                            onClick = onBeginDiscussion,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("👁️ 観戦を開始する")
                        }
                    }
                }
            }
        }
        return
    }
    val role = myPlayer?.role ?: Role.VILLAGER
    val containerColor = when (role) {
        Role.WEREWOLF, Role.MADMAN, Role.LISTENING_MADMAN -> MaterialTheme.colorScheme.errorContainer
        Role.SEER, Role.LOVER, Role.FOX -> MaterialTheme.colorScheme.tertiaryContainer
        Role.PSYCHIC, Role.FREEMASON -> MaterialTheme.colorScheme.secondaryContainer
        Role.HUNTER, Role.BAKER, Role.VILLAGER -> MaterialTheme.colorScheme.primaryContainer
    }
    val badgeColor = when (role) {
        Role.WEREWOLF, Role.MADMAN, Role.LISTENING_MADMAN -> MaterialTheme.colorScheme.error
        Role.SEER, Role.LOVER, Role.FOX -> MaterialTheme.colorScheme.tertiary
        Role.PSYCHIC, Role.FREEMASON -> MaterialTheme.colorScheme.secondary
        Role.HUNTER, Role.BAKER, Role.VILLAGER -> MaterialTheme.colorScheme.primary
    }
    val iconColor = when (role) {
        Role.WEREWOLF, Role.MADMAN, Role.LISTENING_MADMAN -> MaterialTheme.colorScheme.onError
        Role.SEER, Role.LOVER, Role.FOX -> MaterialTheme.colorScheme.onTertiary
        Role.PSYCHIC, Role.FREEMASON -> MaterialTheme.colorScheme.onSecondary
        Role.HUNTER, Role.BAKER, Role.VILLAGER -> MaterialTheme.colorScheme.onPrimary
    }
    val icon = when (role) {
        Role.WEREWOLF -> Icons.Rounded.NightlightRound
        Role.MADMAN, Role.LISTENING_MADMAN -> Icons.Rounded.Warning
        Role.SEER -> Icons.Rounded.Visibility
        Role.PSYCHIC -> Icons.Rounded.Psychology
        Role.HUNTER -> Icons.Rounded.AutoAwesome
        Role.BAKER -> Icons.Rounded.AutoAwesome
        Role.FREEMASON -> Icons.Rounded.Person
        Role.FOX -> Icons.Rounded.AutoAwesome
        Role.LOVER -> Icons.Rounded.Favorite
        Role.VILLAGER -> Icons.Rounded.Person
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.cardColors(containerColor = containerColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = expressiveScallopShape(lobes = 12, depth = 0.08f),
                    color = badgeColor,
                    modifier = Modifier.size(84.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconColor,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "あなたの役職は",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = role.displayName,
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.ExtraBold)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = role.description,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
                if (fellowWerewolves.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
                    ) {
                        Text(
                            text = "仲間の人狼: ${fellowWerewolves.joinToString("・") { it.name }}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
                if (fellowLovers.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = "💘 あなたの恋人: ${fellowLovers.joinToString("・") { it.name }}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
                if (fellowFreemasons.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = "🤝 仲間の共有者（確白）: ${fellowFreemasons.joinToString("・") { it.name }}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(22.dp))
                if (startsFromFirstNight) {
                    Text(
                        text = "※ 1日目の夜から開始します（初日の人狼襲撃はありません）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                if (hostMode == GameHostMode.FIRST_AI) {
                    Text(
                        text = if (startsFromFirstNight) {
                            "ホスト（${hostName}）がまもなく1日目の夜を始めます…"
                        } else {
                            "ホスト（${hostName}）がまもなく議論を始めます…"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }
                if (isGuest) {
                    if (hostMode != GameHostMode.FIRST_AI) {
                        Text(
                            text = if (startsFromFirstNight) {
                                "親機が1日目の夜を開始するのを待っています…"
                            } else {
                                "親機が1日目の議論を開始するのを待っています…"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Button(
                        onClick = onBeginDiscussion,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                    ) {
                        val buttonText = when {
                            startsFromFirstNight && hostMode == GameHostMode.FIRST_AI -> "今すぐ1日目の夜へ進む"
                            startsFromFirstNight -> "1日目の夜へ進む"
                            hostMode == GameHostMode.FIRST_AI -> "今すぐ1日目の議論を始める"
                            else -> "1日目の自由議論を始める"
                        }
                        Text(
                            text = buttonText,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerStatusStrip(
    players: List<Player>,
    myPlayerId: String,
    hostPlayerId: String,
    revealAllRoles: Boolean = false
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(players, key = { it.id }) { player ->
            val isMe = player.id == myPlayerId
            val isHost = player.id == hostPlayerId
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (player.isAlive) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                },
                modifier = Modifier.alpha(if (player.isAlive) 1f else 0.55f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isMe -> MaterialTheme.colorScheme.primary
                                    player.isHuman -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.secondary
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = player.name.take(1),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    val roleText = if (revealAllRoles) "(${player.role.displayName})" else ""
                    Text(
                        text = if (player.isAlive) "${player.name}$roleText" else "${player.name}$roleText(脱落)",
                        style = MaterialTheme.typography.labelMedium
                    )
                    if (isHost) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "★ホスト",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameLogList(
    logs: List<GameLogEntry>,
    myPlayerId: String,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val lastLen = logs.lastOrNull()?.text?.length ?: 0

    LaunchedEffect(logs.size, lastLen) {
        if (logs.isNotEmpty()) {
            listState.animateScrollToItem(logs.lastIndex)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(logs, key = { it.id }) { entry ->
            when (entry.type) {
                LogEntryType.SYSTEM, LogEntryType.VOTE -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = entry.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                LogEntryType.BAKER_NOTICE -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = entry.text,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                LogEntryType.SEER_RESULT -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = entry.text,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }

                LogEntryType.PSYCHIC_RESULT -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Psychology,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = entry.text,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                LogEntryType.GUARD_RESULT -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = entry.text,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                LogEntryType.ELIMINATION -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = entry.text,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                LogEntryType.SPEECH -> {
                    val isMine = entry.speakerId == myPlayerId
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomStart = if (isMine) 18.dp else 4.dp,
                                bottomEnd = if (isMine) 4.dp else 18.dp
                            ),
                            color = if (isMine) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier.fillMaxWidth(0.88f)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text(
                                    text = entry.speakerName ?: "",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isMine) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (entry.isStreaming) "送信中…" else entry.text,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NightSecretChatPanel(
    uiState: WerewolfUiState,
    inputText: String,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onRequestExtension: () -> Unit,
    onSelectTarget: (String) -> Unit
) {
    if (uiState.isSpectator) {
        val wolfMsgs = uiState.nightChatMessages.filter { it.channel == NightChatChannel.WEREWOLF }
        val loverMsgs = uiState.nightChatMessages.filter { it.channel == NightChatChannel.LOVER }
        val hasLovers = uiState.config.safeLoversCount > 0 || loverMsgs.isNotEmpty()
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "👁️ 観戦：各陣営の秘密チャット",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "残り ${uiState.nightTimerSeconds}秒",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "🐺 人狼陣営の秘密チャット",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.error
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (hasLovers) 92.dp else 150.dp)
                ) {
                    if (wolfMsgs.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                            Text("人狼陣営の相談を待機中…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(wolfMsgs, key = { it.id }) { msg ->
                                Text(
                                    text = "${msg.speakerName}: ${msg.text}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
                if (hasLovers) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "💘 恋人陣営の秘密チャット",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(92.dp)
                    ) {
                        if (loverMsgs.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                                Text("恋人陣営の相談を待機中…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(loverMsgs, key = { it.id }) { msg ->
                                    Text(
                                        text = "${msg.speakerName}: ${msg.text}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }
    val channel = uiState.nightChatChannel ?: return
    val isWolfChannel = channel == NightChatChannel.WEREWOLF
    val isUrgent = uiState.nightTimerSeconds <= 10
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.nightChatMessages.size) {
        if (uiState.nightChatMessages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.nightChatMessages.lastIndex)
        }
    }

    val containerColor = if (isWolfChannel) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
    } else {
        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.30f)
    }

    Surface(
        color = containerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isWolfChannel) Icons.Rounded.NightlightRound else Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = if (isWolfChannel) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isWolfChannel) "人狼の秘密チャット" else "恋人の秘密チャット",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isUrgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = if (isUrgent) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "残り ${uiState.nightTimerSeconds}秒",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isUrgent) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    if (!uiState.nightExtensionUsed) {
                        Spacer(modifier = Modifier.width(6.dp))
                        FilledTonalButton(
                            onClick = onRequestExtension,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("+30秒延長", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Private Night Chat Messages
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 90.dp, max = 160.dp)
            ) {
                if (uiState.nightChatMessages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when {
                                uiState.isNightChatReadOnly ->
                                    "👂 聴狂人として人狼の密談を聴いています（人狼の名前は見えません・発言不可）"
                                isWolfChannel ->
                                    if (uiState.isFirstNightNoKill) {
                                        "1日目の夜は人狼の襲撃はありません。明日の作戦や潜伏・騙り方針を相談しよう！"
                                    } else {
                                        "仲間の人狼と襲撃先や作戦を相談しよう！（残り10秒で対象選択が解放されます）"
                                    }
                                else ->
                                    "恋人と明日の立ち回りを相談しよう！（残り10秒で対象選択が解放されます）"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(uiState.nightChatMessages, key = { it.id }) { msg ->
                            Text(
                                text = "${msg.speakerName}: ${msg.text}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (msg.speakerId == "system") {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                }
            }

            // Target selection (unlocked at <=10s with vibration; failing to choose wipes out faction!)
            if (uiState.nightCanSelectTarget) {
                Spacer(modifier = Modifier.height(8.dp))
                val candidates = if (isWolfChannel) {
                    uiState.alivePlayers.filter { !it.role.countsAsWerewolf }
                } else {
                    uiState.alivePlayers.filter { it.role != Role.LOVER }
                }
                val selectedName = uiState.players.firstOrNull { it.id == uiState.nightSelectedTargetId }?.name
                Text(
                    text = when {
                        selectedName != null ->
                            "✅ 選択中: $selectedName（残り3秒以内の変更で+5秒延長）"
                        isWolfChannel ->
                            "⚠️ 残り10秒！選ばないと人狼全滅（仲間AIがいれば3秒時に自動選択・残り3秒以内で+5秒延長）"
                        else ->
                            "💘 残り10秒！警戒・誘導先の選択ができます（選ばなくても恋人は脱落しません）"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (selectedName != null || !isWolfChannel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    candidates.forEach { candidate ->
                        val isSelected = uiState.nightSelectedTargetId == candidate.id
                        Button(
                            onClick = { onSelectTarget(candidate.id) },
                            colors = if (isSelected) {
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            } else if (isWolfChannel) {
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                )
                            } else {
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.tertiary,
                                    contentColor = MaterialTheme.colorScheme.onTertiary
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = if (isSelected) "✓ ${candidate.name}" else candidate.name,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Private chat input (hidden for read-only Listening Madman)
            if (uiState.isNightChatReadOnly) {
                Text(
                    text = "👂 聴狂人は人狼の密談を聴くだけです（指示を覚えて昼に活かそう！）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            } else Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("夜の秘密メッセージを送る...") },
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = { if (inputText.isNotBlank()) onSend() }
                    )
                )
                Spacer(modifier = Modifier.width(6.dp))
                Button(
                    onClick = onSend,
                    enabled = inputText.isNotBlank(),
                    shape = CircleShape,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "送信")
                }
            }
        }
    }
}

@Composable
private fun DiscussionInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            placeholder = { Text("いつでも発言できます（AIの生成は止まりません）...") },
            maxLines = 3,
            shape = RoundedCornerShape(24.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(
                onSend = {
                    if (value.isNotBlank()) onSend()
                }
            )
        )
        Spacer(modifier = Modifier.width(8.dp))
        Button(
            onClick = onSend,
            enabled = value.isNotBlank(),
            shape = CircleShape,
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.size(48.dp)
        ) {
            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "送信")
        }
    }
}

private enum class SelectionAccent { PRIMARY, SEER, DANGER }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TargetSelectionPanel(
    title: String,
    candidates: List<Player>,
    actionLabel: String,
    accentType: SelectionAccent,
    onSelect: (String) -> Unit
) {
    val titleColor = when (accentType) {
        SelectionAccent.DANGER -> MaterialTheme.colorScheme.error
        SelectionAccent.SEER -> MaterialTheme.colorScheme.tertiary
        SelectionAccent.PRIMARY -> MaterialTheme.colorScheme.onSurface
    }
    val btnColors = when (accentType) {
        SelectionAccent.DANGER -> ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError
        )
        SelectionAccent.SEER -> ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.tertiary,
            contentColor = MaterialTheme.colorScheme.onTertiary
        )
        SelectionAccent.PRIMARY -> ButtonDefaults.buttonColors()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = titleColor
        )
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            candidates.forEach { candidate ->
                Button(
                    onClick = { onSelect(candidate.id) },
                    colors = btnColors,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text("${candidate.name}・$actionLabel", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun GameOverView(
    uiState: WerewolfUiState,
    onPlayAgain: () -> Unit,
    onBackToStart: () -> Unit
) {
    val winner = uiState.winner

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Card(
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.cardColors(
                containerColor = when (winner) {
                    Winner.VILLAGERS -> MaterialTheme.colorScheme.primaryContainer
                    Winner.LOVERS, Winner.FOX -> MaterialTheme.colorScheme.tertiaryContainer
                    Winner.WEREWOLF, null -> MaterialTheme.colorScheme.errorContainer
                }
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = winner?.title ?: "ゲーム終了",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = winner?.subtitle ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))

                uiState.players.forEach { player ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${player.name} (${if (player.isAlive) "生存" else "脱落"})",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = player.role.displayName,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = when (player.role) {
                                Role.WEREWOLF, Role.MADMAN, Role.LISTENING_MADMAN -> MaterialTheme.colorScheme.error
                                Role.SEER, Role.LOVER, Role.FOX -> MaterialTheme.colorScheme.tertiary
                                Role.PSYCHIC, Role.FREEMASON -> MaterialTheme.colorScheme.secondary
                                Role.HUNTER, Role.BAKER, Role.VILLAGER -> MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Psychology,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "今回の試合から AI が学んだこと",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        if (uiState.isLearning) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "プレイを振り返って学習中...",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        } else {
                            Text(
                                text = "戦術: ${uiState.latestGameLesson ?: "戦績データを記録しました。"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            uiState.latestGameTone?.let { tone ->
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "口調: $tone",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
                if (!uiState.isGuest) {
                    Button(
                        onClick = onPlayAgain,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Text("同じ設定でもう一度遊ぶ", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                } else {
                    Text(
                        text = "親機が次の試合を開始するのを待てます。",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                OutlinedButton(
                    onClick = onBackToStart,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (uiState.isGuest) "切断してスタート画面へ" else "スタート画面で設定を変える")
                }
            }
        }
    }
}

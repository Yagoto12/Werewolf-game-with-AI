package com.yagoto12.werewolf.ui.werewolf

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
import androidx.compose.material.icons.rounded.HowToVote
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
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
                onSelectTransportMode = { viewModel.selectConnectionTransportMode(it) },
                onConnectWifiDirectPeer = { viewModel.connectToWifiDirectPeer(it) },
                onRefreshWifiDirectPeers = { viewModel.refreshWifiDirectPeers() },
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
                onUpdateHostMode = { viewModel.updateHostMode(it) },
                onUpdateCpuName = { index, name -> viewModel.updateCpuName(index, name) },
                onResetCpuNames = { viewModel.resetCpuNames() },
                onSelectModel = { viewModel.selectModel(it) },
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
                onPlayAgain = { viewModel.startNewGame() }
            )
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
    onPlayAgain: () -> Unit
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    val myPlayerId = uiState.myPlayerId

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
                        if (myRole != null && uiState.phase != GamePhase.ROLE_REVEAL) {
                            Spacer(modifier = Modifier.width(8.dp))
                            val roleSuffix = if (uiState.isGuest) "(子機)" else if (uiState.isHostMultiplayer) "(親機)" else ""
                            Text(
                                text = "${myRole.displayName}$roleSuffix",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = when (myRole) {
                                    Role.WEREWOLF, Role.MADMAN -> MaterialTheme.colorScheme.error
                                    Role.SEER -> MaterialTheme.colorScheme.tertiary
                                    Role.PSYCHIC -> MaterialTheme.colorScheme.secondary
                                    Role.HUNTER, Role.VILLAGER -> MaterialTheme.colorScheme.primary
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
                        myPlayer = uiState.myPlayer,
                        fellowWerewolves = uiState.fellowWerewolves,
                        isGuest = uiState.isGuest,
                        hostMode = uiState.config.hostMode,
                        hostName = uiState.gameHostName,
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
                        hostPlayerId = uiState.gameHostPlayerId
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

                    if (uiState.isAiThinking || uiState.activeSpeakerName != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${uiState.activeSpeakerName ?: "AI"} …（いつでも割り込み送信OK）",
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
                                DiscussionInputBar(
                                    value = inputText,
                                    onValueChange = { inputText = it },
                                    onSend = {
                                        val msg = inputText
                                        inputText = ""
                                        onSendMessage(msg)
                                    }
                                )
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
                            if (me != null && me.isAlive && !uiState.myHasVoted && !uiState.isAiThinking) {
                                TargetSelectionPanel(
                                    title = "追放するプレイヤーに投票",
                                    candidates = uiState.alivePlayers.filter { it.id != myPlayerId },
                                    actionLabel = "投票",
                                    accentType = SelectionAccent.PRIMARY,
                                    onSelect = onSubmitVote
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

                                NightSubPhase.WAITING_PARTNER -> {
                                    Text(
                                        text = "夜が更けています…（もう1人のプレイヤーの行動待ち）",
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
    val seerResults = uiState.mySeerResults
    val psychicResults = uiState.myPsychicResults
    val guardResults = uiState.myGuardResults
    if (fellows.isEmpty() && seerResults.isEmpty() && psychicResults.isEmpty() && guardResults.isEmpty()) return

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
    myPlayer: Player?,
    fellowWerewolves: List<Player>,
    isGuest: Boolean,
    hostMode: GameHostMode,
    hostName: String,
    onBeginDiscussion: () -> Unit
) {
    val role = myPlayer?.role ?: Role.VILLAGER
    val containerColor = when (role) {
        Role.WEREWOLF, Role.MADMAN -> MaterialTheme.colorScheme.errorContainer
        Role.SEER -> MaterialTheme.colorScheme.tertiaryContainer
        Role.PSYCHIC -> MaterialTheme.colorScheme.secondaryContainer
        Role.HUNTER, Role.VILLAGER -> MaterialTheme.colorScheme.primaryContainer
    }
    val badgeColor = when (role) {
        Role.WEREWOLF, Role.MADMAN -> MaterialTheme.colorScheme.error
        Role.SEER -> MaterialTheme.colorScheme.tertiary
        Role.PSYCHIC -> MaterialTheme.colorScheme.secondary
        Role.HUNTER, Role.VILLAGER -> MaterialTheme.colorScheme.primary
    }
    val iconColor = when (role) {
        Role.WEREWOLF, Role.MADMAN -> MaterialTheme.colorScheme.onError
        Role.SEER -> MaterialTheme.colorScheme.onTertiary
        Role.PSYCHIC -> MaterialTheme.colorScheme.onSecondary
        Role.HUNTER, Role.VILLAGER -> MaterialTheme.colorScheme.onPrimary
    }
    val icon = when (role) {
        Role.WEREWOLF -> Icons.Rounded.NightlightRound
        Role.MADMAN -> Icons.Rounded.Warning
        Role.SEER -> Icons.Rounded.Visibility
        Role.PSYCHIC -> Icons.Rounded.Psychology
        Role.HUNTER -> Icons.Rounded.AutoAwesome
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
                Spacer(modifier = Modifier.height(22.dp))
                if (hostMode == GameHostMode.FIRST_AI) {
                    Text(
                        text = "ホスト（${hostName}）がまもなく議論を始めます…",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }
                if (isGuest) {
                    if (hostMode != GameHostMode.FIRST_AI) {
                        Text(
                            text = "親機が1日目の議論を開始するのを待っています…",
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
                        val buttonText = if (hostMode == GameHostMode.FIRST_AI) {
                            "今すぐ1日目の議論を始める"
                        } else {
                            "1日目の自由議論を始める"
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
    hostPlayerId: String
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
                    Text(
                        text = if (player.isAlive) player.name else "${player.name}(脱落)",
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
                                    text = if (entry.text.isEmpty() && entry.isStreaming) "..." else entry.text,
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
            placeholder = { Text("いつでも割り込んで発言できます...") },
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
    val isVillagerWin = winner == Winner.VILLAGERS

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
                containerColor = if (isVillagerWin) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.errorContainer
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
                                Role.WEREWOLF, Role.MADMAN -> MaterialTheme.colorScheme.error
                                Role.SEER -> MaterialTheme.colorScheme.tertiary
                                Role.PSYCHIC -> MaterialTheme.colorScheme.secondary
                                Role.HUNTER, Role.VILLAGER -> MaterialTheme.colorScheme.primary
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

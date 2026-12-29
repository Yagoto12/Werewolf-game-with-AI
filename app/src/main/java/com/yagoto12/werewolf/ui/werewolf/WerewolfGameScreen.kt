package com.yagoto12.werewolf.ui.werewolf

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.HowToVote
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import com.yagoto12.werewolf.game.GameLogEntry
import com.yagoto12.werewolf.game.GamePhase
import com.yagoto12.werewolf.game.LogEntryType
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

    if (uiState.phase == GamePhase.START) {
        WerewolfStartScreen(
            uiState = uiState,
            onStartGame = { viewModel.startNewGame() },
            onDownloadModel = { viewModel.startDownload() },
            onCancelDownload = { viewModel.cancelDownload() },
            onRecheckModel = { viewModel.checkAndLoadModel() },
            onSwitchBackend = { viewModel.switchBackend(it) }
        )
    } else {
        WerewolfGameScreen(
            uiState = uiState,
            onBackToStart = { viewModel.returnToStart() },
            onBeginDiscussion = { viewModel.beginDayDiscussion() },
            onSendMessage = { viewModel.sendHumanMessage(it) },
            onAiDiscussMore = { viewModel.triggerAiDiscussionRound() },
            onMoveToVote = { viewModel.moveToVoting() },
            onSubmitVote = { viewModel.submitVote(it) },
            onSubmitNightAttack = { viewModel.submitNightAttack(it) },
            onPlayAgain = { viewModel.startNewGame() }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WerewolfGameScreen(
    uiState: WerewolfUiState,
    onBackToStart: () -> Unit,
    onBeginDiscussion: () -> Unit,
    onSendMessage: (String) -> Unit,
    onAiDiscussMore: () -> Unit,
    onMoveToVote: () -> Unit,
    onSubmitVote: (String) -> Unit,
    onSubmitNightAttack: (String) -> Unit,
    onPlayAgain: () -> Unit
) {
    var inputText by rememberSaveable { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBackToStart) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "戻る")
                    }
                },
                title = {
                    Column {
                        val phaseTitle = when (uiState.phase) {
                            GamePhase.ROLE_REVEAL -> "役職発表"
                            GamePhase.DAY_DISCUSSION -> "${uiState.day}日目・昼の議論"
                            GamePhase.DAY_VOTE -> "${uiState.day}日目・投票"
                            GamePhase.NIGHT_ACTION -> "${uiState.day}日目・夜"
                            GamePhase.GAME_OVER -> "ゲーム終了"
                            GamePhase.START -> "AI 人狼"
                        }
                        Text(phaseTitle, style = MaterialTheme.typography.titleMedium)
                        val humanRole = uiState.humanPlayer?.role?.displayName
                        if (humanRole != null && uiState.phase != GamePhase.ROLE_REVEAL) {
                            Text(
                                text = "あなたの役職: $humanRole",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (uiState.humanPlayer?.role == Role.WEREWOLF) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }
                },
                actions = {
                    if (uiState.phase == GamePhase.DAY_DISCUSSION) {
                        FilledTonalButton(
                            onClick = onMoveToVote,
                            enabled = !uiState.isAiThinking,
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Icon(Icons.Rounded.HowToVote, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("投票へ")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .navigationBarsPadding()
        ) {
            when (uiState.phase) {
                GamePhase.ROLE_REVEAL -> {
                    RoleRevealView(
                        humanPlayer = uiState.humanPlayer,
                        onBeginDiscussion = onBeginDiscussion
                    )
                }

                GamePhase.GAME_OVER -> {
                    GameOverView(
                        winner = uiState.winner,
                        players = uiState.players,
                        onPlayAgain = onPlayAgain,
                        onBackToStart = onBackToStart
                    )
                }

                else -> {
                    // Player status strip
                    PlayerStatusStrip(players = uiState.players)
                    HorizontalDivider()

                    // Discussion / Game log
                    GameLogList(
                        logs = uiState.logs,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )

                    // Active AI thinking indicator
                    if (uiState.isAiThinking) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${uiState.activeSpeakerName ?: "AI"} が考えています...",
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

                    // Bottom action area depending on phase
                    when (uiState.phase) {
                        GamePhase.DAY_DISCUSSION -> {
                            val humanAlive = uiState.humanPlayer?.isAlive == true
                            if (humanAlive) {
                                DiscussionInputBar(
                                    value = inputText,
                                    onValueChange = { inputText = it },
                                    enabled = !uiState.isAiThinking,
                                    onSend = {
                                        val msg = inputText
                                        inputText = ""
                                        onSendMessage(msg)
                                    },
                                    onAiDiscussMore = onAiDiscussMore
                                )
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onAiDiscussMore,
                                        enabled = !uiState.isAiThinking,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("AIの議論を聞く")
                                    }
                                    Button(
                                        onClick = onMoveToVote,
                                        enabled = !uiState.isAiThinking,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("投票へ進む")
                                    }
                                }
                            }
                        }

                        GamePhase.DAY_VOTE -> {
                            val human = uiState.humanPlayer
                            if (human != null && human.isAlive && !uiState.isAiThinking) {
                                TargetSelectionPanel(
                                    title = "追放するプレイヤーに投票",
                                    candidates = uiState.alivePlayers.filter { !it.isHuman },
                                    actionLabel = "投票",
                                    isDanger = false,
                                    onSelect = onSubmitVote
                                )
                            }
                        }

                        GamePhase.NIGHT_ACTION -> {
                            val human = uiState.humanPlayer
                            if (human != null && human.isAlive && human.role == Role.WEREWOLF && !uiState.isAiThinking) {
                                TargetSelectionPanel(
                                    title = "今夜襲撃する村人を選んでください",
                                    candidates = uiState.alivePlayers.filter { it.role == Role.VILLAGER },
                                    actionLabel = "襲撃",
                                    isDanger = true,
                                    onSelect = onSubmitNightAttack
                                )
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
private fun RoleRevealView(
    humanPlayer: Player?,
    onBeginDiscussion: () -> Unit
) {
    val role = humanPlayer?.role ?: Role.VILLAGER
    val isWerewolf = role == Role.WEREWOLF

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isWerewolf) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                }
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = expressiveScallopShape(lobes = 12, depth = 0.08f),
                    color = if (isWerewolf) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(84.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isWerewolf) Icons.Rounded.NightlightRound else Icons.Rounded.Person,
                            contentDescription = null,
                            tint = if (isWerewolf) {
                                MaterialTheme.colorScheme.onError
                            } else {
                                MaterialTheme.colorScheme.onPrimary
                            },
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
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = if (isWerewolf) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    }
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = role.description,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(28.dp))
                Button(
                    onClick = onBeginDiscussion,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                ) {
                    Text(
                        text = "1日目の議論を始める",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerStatusStrip(players: List<Player>) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(players, key = { it.id }) { player ->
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
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(
                                if (player.isHuman) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.secondary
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
                        text = if (player.isAlive) player.name else "${player.name} (脱落)",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun GameLogList(
    logs: List<GameLogEntry>,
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
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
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
                    val isHuman = entry.speakerId == "human"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isHuman) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomStart = if (isHuman) 18.dp else 4.dp,
                                bottomEnd = if (isHuman) 4.dp else 18.dp
                            ),
                            color = if (isHuman) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier.widthIn(max = 310.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text(
                                    text = entry.speakerName ?: "",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isHuman) {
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
    enabled: Boolean,
    onSend: () -> Unit,
    onAiDiscussMore: () -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("発言を入力...") },
                maxLines = 3,
                enabled = enabled,
                shape = RoundedCornerShape(24.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (enabled && value.isNotBlank()) onSend()
                    }
                )
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onSend,
                enabled = enabled && value.isNotBlank(),
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "送信")
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            OutlinedButton(
                onClick = onAiDiscussMore,
                enabled = enabled,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text("AIにもう1周発言させる", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun TargetSelectionPanel(
    title: String,
    candidates: List<Player>,
    actionLabel: String,
    isDanger: Boolean,
    onSelect: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = if (isDanger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            candidates.forEach { candidate ->
                Button(
                    onClick = { onSelect(candidate.id) },
                    colors = if (isDanger) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(candidate.name, style = MaterialTheme.typography.labelLarge)
                        Text(actionLabel, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun GameOverView(
    winner: Winner?,
    players: List<Player>,
    onPlayAgain: () -> Unit,
    onBackToStart: () -> Unit
) {
    val isVillagerWin = winner == Winner.VILLAGERS

    Column(
        modifier = Modifier
            .fillMaxSize()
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

                players.forEach { player ->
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
                            color = if (player.role == Role.WEREWOLF) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))
                Button(
                    onClick = onPlayAgain,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text("もう一度遊ぶ", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onBackToStart,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("スタート画面へ")
                }
            }
        }
    }
}

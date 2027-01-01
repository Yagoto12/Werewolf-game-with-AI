package com.yagoto12.werewolf.ui.werewolf

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yagoto12.werewolf.game.AiLearningSnapshot
import com.yagoto12.werewolf.game.ConnectionTransportMode
import com.yagoto12.werewolf.game.GameConfig
import com.yagoto12.werewolf.game.GameHostMode
import com.yagoto12.werewolf.game.MultiplayerMode
import com.yagoto12.werewolf.game.WerewolfRoster
import com.yagoto12.werewolf.game.WerewolfUiState
import com.yagoto12.werewolf.llm.DeviceRamTier
import com.yagoto12.werewolf.llm.GemmaModelConfig
import com.yagoto12.werewolf.llm.GemmaModelVariant
import com.yagoto12.werewolf.net.NearbyPeer
import com.yagoto12.werewolf.ui.chat.LlmBackendType
import com.yagoto12.werewolf.ui.chat.ModelStatus
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// Material 3 Expressive scalloped cookie shape
internal fun expressiveScallopShape(lobes: Int = 9, depth: Float = 0.09f): Shape =
    GenericShape { size, _ ->
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseRadius = min(cx, cy) * (1f - depth)
        val amp = min(cx, cy) * depth
        val steps = 180
        for (i in 0..steps) {
            val theta = (2.0 * PI * i / steps)
            val r = baseRadius + amp * cos(lobes * theta).toFloat()
            val x = cx + r * cos(theta).toFloat()
            val y = cy + r * sin(theta).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WerewolfStartScreen(
    uiState: WerewolfUiState,
    onStartGame: () -> Unit,
    onSelectSoloMode: () -> Unit,
    onStartHostMode: () -> Unit,
    onStartGuestMode: () -> Unit,
    onStartOnlineMatchmaking: () -> Unit,
    onCancelOnlineMatchmaking: () -> Unit,
    onToggleSpectatorMode: (Boolean) -> Unit,
    onSelectTransportMode: (ConnectionTransportMode) -> Unit,
    onConnectNearbyPeer: (NearbyPeer) -> Unit,
    onRefreshNearbyPeers: () -> Unit,
    onConnectHostManual: (String) -> Unit,
    onDisconnectMultiplayer: () -> Unit,
    onOpenOnlineObserver: () -> Unit,
    onUpdateMyPlayerName: (String) -> Unit,
    onUpdateTotalPlayers: (Int) -> Unit,
    onUpdateWerewolfCount: (Int) -> Unit,
    onUpdateSeerCount: (Int) -> Unit,
    onUpdatePsychicCount: (Int) -> Unit,
    onUpdateHunterCount: (Int) -> Unit,
    onUpdateMadmanCount: (Int) -> Unit,
    onUpdateListeningMadmanCount: (Int) -> Unit,
    onUpdateFreemasonCount: (Int) -> Unit,
    onUpdateFoxCount: (Int) -> Unit,
    onApply12CPreset: () -> Unit,
    onUpdateBakerCount: (Int) -> Unit,
    onUpdateLoversCount: (Int) -> Unit,
    onUpdateHostMode: (GameHostMode) -> Unit,
    onUpdateCpuName: (Int, String) -> Unit,
    onResetCpuNames: () -> Unit,
    onSelectModel: (GemmaModelVariant) -> Unit,
    onToggleGuestGemma31b: (Boolean) -> Unit,
    onResetLearning: () -> Unit,
    onDownloadModel: () -> Unit,
    onCancelDownload: () -> Unit,
    onRecheckModel: () -> Unit,
    onSwitchBackend: (LlmBackendType) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val config = uiState.config
    var editingCpuIndex by remember { mutableStateOf<Int?>(null) }
    var editingCpuText by remember { mutableStateOf("") }
    var editingMyName by remember { mutableStateOf(false) }
    var myNameDraft by remember { mutableStateOf(uiState.myPlayerName) }
    var manualAddress by remember { mutableStateOf("") }

    editingCpuIndex?.let { idx ->
        val defaultName = WerewolfRoster.DEFAULT_AI_NAMES.getOrElse(idx) { "CPU ${idx + 1}" }
        AlertDialog(
            onDismissRequest = { editingCpuIndex = null },
            title = { Text("CPU ${idx + 1} の名前を変更") },
            text = {
                OutlinedTextField(
                    value = editingCpuText,
                    onValueChange = { editingCpuText = it.take(12) },
                    singleLine = true,
                    label = { Text("名前（最大12文字）") },
                    placeholder = { Text(defaultName) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateCpuName(idx, editingCpuText)
                        editingCpuIndex = null
                    }
                ) { Text("決定") }
            },
            dismissButton = {
                TextButton(onClick = { editingCpuIndex = null }) { Text("キャンセル") }
            }
        )
    }

    if (editingMyName) {
        AlertDialog(
            onDismissRequest = { editingMyName = false },
            title = { Text("あなたの名前を変更") },
            text = {
                OutlinedTextField(
                    value = myNameDraft,
                    onValueChange = { myNameDraft = it.take(12) },
                    singleLine = true,
                    label = { Text("プレイヤー名（最大12文字）") },
                    placeholder = { Text("あなた") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateMyPlayerName(myNameDraft)
                    editingMyName = false
                }) { Text("決定") }
            },
            dismissButton = {
                TextButton(onClick = { editingMyName = false }) { Text("キャンセル") }
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.surface
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            // M3E Expressive Hero Emblem
            Surface(
                shape = expressiveScallopShape(lobes = 9, depth = 0.08f),
                color = MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 4.dp,
                modifier = Modifier.size(92.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.NightlightRound,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "AI 人狼ゲーム",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            val modelTag = if (uiState.ramTier == DeviceRamTier.GUEST_ONLY) {
                when {
                    uiState.supportsGuestCoCompute && uiState.isGuestGemma31bEnabled ->
                        "Ver x.8.0(Beta) ・ 子機専用（Gemma 3 1B ON・2〜4人並列思考）"
                    uiState.supportsGuestCoCompute ->
                        "Ver x.8.0(Beta) ・ 子機専用（Gemma 3 1B OFF・親機AIで動作）"
                    else ->
                        "Ver x.8.0(Beta) ・ 子機専用モード（親機AIで動作）"
                }
            } else {
                "Ver x.8.0(Beta) ・ Powered by ${uiState.selectedModel.displayName}"
            }
            Text(
                text = modelTag,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Mode Selection & NFC NameDrop Pairing Card
            ModeAndNfcCard(
                uiState = uiState,
                manualAddress = manualAddress,
                onManualAddressChange = { manualAddress = it },
                onSelectSoloMode = onSelectSoloMode,
                onStartHostMode = onStartHostMode,
                onStartGuestMode = onStartGuestMode,
                onStartOnlineMatchmaking = onStartOnlineMatchmaking,
                onCancelOnlineMatchmaking = onCancelOnlineMatchmaking,
                onToggleSpectatorMode = onToggleSpectatorMode,
                onSelectTransportMode = onSelectTransportMode,
                onConnectNearbyPeer = onConnectNearbyPeer,
                onRefreshNearbyPeers = onRefreshNearbyPeers,
                onConnectHostManual = onConnectHostManual,
                onDisconnectMultiplayer = onDisconnectMultiplayer,
                onUpdateMyPlayerName = onUpdateMyPlayerName,
                onEditMyName = {
                    myNameDraft = uiState.myPlayerName
                    editingMyName = true
                }
            )

            uiState.errorMessage?.let { err ->
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Solo & Host configuration panels (hidden for Guest)
            if (!uiState.isGuest) {
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val humanCount = uiState.connectedHumanCount
                    RulePillCard(
                        icon = Icons.Rounded.Groups,
                        title = "${config.safeTotalPlayers}人村",
                        subtitle = if (uiState.isHostMultiplayer) {
                            "${humanCount}人 + CPU ${config.safeTotalPlayers - humanCount}人"
                        } else {
                            "${uiState.myPlayerName} + CPU ${config.safeTotalPlayers - 1}人"
                        },
                        modifier = Modifier.weight(1f)
                    )
                    RulePillCard(
                        icon = Icons.Rounded.Shuffle,
                        title = "ランダム配役",
                        subtitle = config.roleSummary(),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                GameSettingsCard(
                    config = config,
                    onUpdateTotalPlayers = onUpdateTotalPlayers,
                    onUpdateWerewolfCount = onUpdateWerewolfCount,
                    onUpdateSeerCount = onUpdateSeerCount,
                    onUpdatePsychicCount = onUpdatePsychicCount,
                    onUpdateHunterCount = onUpdateHunterCount,
                    onUpdateMadmanCount = onUpdateMadmanCount,
                    onUpdateListeningMadmanCount = onUpdateListeningMadmanCount,
                    onUpdateFreemasonCount = onUpdateFreemasonCount,
                    onUpdateFoxCount = onUpdateFoxCount,
                    onApply12CPreset = onApply12CPreset,
                    onUpdateBakerCount = onUpdateBakerCount,
                    onUpdateLoversCount = onUpdateLoversCount,
                    onUpdateHostMode = onUpdateHostMode
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Editable AI Cast Card
                Card(
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "CPU メンバー（タップで名前変更）",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            if (uiState.customCpuNames != WerewolfRoster.DEFAULT_AI_NAMES) {
                                TextButton(
                                    onClick = onResetCpuNames,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) { Text("戻す", style = MaterialTheme.typography.labelSmall) }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        val aiNames = WerewolfRoster.previewAiNames(
                            totalPlayers = config.safeTotalPlayers,
                            customNames = uiState.customCpuNames,
                            guestCount = (uiState.connectedHumanCount - 1).coerceAtLeast(0)
                        )
                        val badgeColors = listOf(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.secondaryContainer,
                            MaterialTheme.colorScheme.tertiaryContainer,
                            MaterialTheme.colorScheme.surfaceVariant
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            aiNames.forEachIndexed { idx, name ->
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable {
                                            editingCpuIndex = idx
                                            editingCpuText = name
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(badgeColors[idx % badgeColors.size]),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = name.take(1),
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium)
                                        )
                                        if (idx == 0 && config.hostMode == GameHostMode.FIRST_AI) {
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = "ホスト",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "名前変更",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // AI Learning Memory Card + Online Werewolf Observer button
            AiLearningCard(
                learning = uiState.effectiveLearning,
                isMerged = uiState.mergedMatchLearning != null,
                canObserveOnline = uiState.canHostOrSolo && !uiState.isGuest,
                onOpenOnlineObserver = onOpenOnlineObserver,
                onResetLearning = onResetLearning
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Model Status Card
            ModelStatusCard(
                modelStatus = uiState.modelStatus,
                ramTier = uiState.ramTier,
                supportsGuestCoCompute = uiState.supportsGuestCoCompute,
                isGuestGemma31bEnabled = uiState.isGuestGemma31bEnabled,
                activeCoComputeWorkers = uiState.activeCoComputeWorkers,
                selectedModel = uiState.selectedModel,
                totalRamBytes = uiState.totalRamBytes,
                isE4BSupported = uiState.isE4BSupported,
                selectedBackend = uiState.selectedBackend,
                onSelectModel = onSelectModel,
                onToggleGuestGemma31b = onToggleGuestGemma31b,
                onDownloadModel = onDownloadModel,
                onCancelDownload = onCancelDownload,
                onRecheckModel = onRecheckModel,
                onSwitchBackend = onSwitchBackend
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Start CTA (hidden/disabled for Guest waiting for Host)
            if (!uiState.isGuest) {
                val isModelReady = uiState.modelStatus is ModelStatus.Ready
                val canStart = uiState.canHostOrSolo && isModelReady &&
                    (!uiState.isHostMultiplayer || uiState.isGuestConnected)
                Button(
                    onClick = onStartGame,
                    enabled = canStart,
                    shape = RoundedCornerShape(32.dp),
                    contentPadding = PaddingValues(horizontal = 32.dp, vertical = 18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    val ctaText = when {
                        !isModelReady -> "AIモデルの準備が必要です"
                        uiState.isHostMultiplayer && !uiState.isGuestConnected -> "子機の参加を待っています"
                        uiState.isSpectatorMode && uiState.isHostMultiplayer -> "👁️ マルチを観戦開始する"
                        uiState.isSpectatorMode -> "👁️ ${config.safeTotalPlayers}人AI対戦を観戦する"
                        uiState.isHostMultiplayer -> "${uiState.connectedHumanCount}人＋AIで人狼を始める"
                        else -> "${config.safeTotalPlayers}人で人狼を始める"
                    }
                    Text(
                        text = ctaText,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ModeAndNfcCard(
    uiState: WerewolfUiState,
    manualAddress: String,
    onManualAddressChange: (String) -> Unit,
    onSelectSoloMode: () -> Unit,
    onStartHostMode: () -> Unit,
    onStartGuestMode: () -> Unit,
    onStartOnlineMatchmaking: () -> Unit,
    onCancelOnlineMatchmaking: () -> Unit,
    onToggleSpectatorMode: (Boolean) -> Unit,
    onSelectTransportMode: (ConnectionTransportMode) -> Unit,
    onConnectNearbyPeer: (NearbyPeer) -> Unit,
    onRefreshNearbyPeers: () -> Unit,
    onConnectHostManual: (String) -> Unit,
    onDisconnectMultiplayer: () -> Unit,
    onUpdateMyPlayerName: (String) -> Unit,
    onEditMyName: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Nfc,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "プレイモード・名前",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
                TextButton(
                    onClick = onEditMyName,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ポップアップ編集", style = MaterialTheme.typography.labelSmall)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Prominent inline player name field so every player can distinguish themselves from "あなた"
            OutlinedTextField(
                value = uiState.myPlayerName,
                onValueChange = { onUpdateMyPlayerName(it.take(12)) },
                singleLine = true,
                label = { Text("あなたの名前（最大12文字）") },
                placeholder = { Text("あなた") },
                leadingIcon = {
                    Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                supportingText = {
                    Text(
                        "※初期値は「あなた」です。同じ名前でも自動で「あなた2」等に区別されますが、ここで変更できます。",
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )

            if (!uiState.canHostOrSolo) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "この端末はメモリ不足（${GemmaModelConfig.formatRamGb(uiState.totalRamBytes)}）のため、子機専用です。親機に接続して参加してね！",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = uiState.multiplayerMode == MultiplayerMode.SOLO,
                    onClick = onSelectSoloMode,
                    enabled = uiState.canHostOrSolo,
                    label = { Text("1人") },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = uiState.multiplayerMode == MultiplayerMode.HOST,
                    onClick = onStartHostMode,
                    enabled = uiState.canHostOrSolo,
                    leadingIcon = {
                        Icon(Icons.Rounded.WifiTethering, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("親機(最大4人)") },
                    modifier = Modifier.weight(1.1f)
                )
                FilterChip(
                    selected = uiState.multiplayerMode == MultiplayerMode.GUEST,
                    onClick = onStartGuestMode,
                    leadingIcon = {
                        Icon(Icons.Rounded.Smartphone, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("子機") },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (uiState.isSpectatorMode) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "👁️ 観戦モード（全役職＆各陣営の秘密チャット表示）",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "AI同士の対戦やマルチ/野良マッチを観戦できます（人狼・恋人の夜チャットも両方閲覧可）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.isSpectatorMode,
                        onCheckedChange = onToggleSpectatorMode
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            FilledTonalButton(
                onClick = {
                    if (uiState.isOnlineMatchmaking) {
                        onCancelOnlineMatchmaking()
                    } else {
                        onStartOnlineMatchmaking()
                    }
                },
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (uiState.isOnlineMatchmaking) {
                        "5G/LTE 野良マッチングをキャンセル"
                    } else {
                        "🌐 5G/LTE オンライン野良マッチ（12C聴狂・最大8人）"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }

            if (uiState.isOnlineMatchmaking) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "12C聴狂 野良マッチ待機中（${uiState.onlineLobbyCount}/8人）",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        val min = uiState.onlineLobbyRemainingSeconds / 60
                        val sec = uiState.onlineLobbyRemainingSeconds % 60
                        Text(
                            text = if (uiState.onlineLobbyHasHost) {
                                "親機(6GB以上): 確保済み ・ 強制開始まで ${min}:${"%02d".format(sec)}（8人集まれば即開始）"
                            } else {
                                "6GB以上の親機端末が1人以上入るのを待っています..."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        if (uiState.onlineLobbyMemberNames.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "参加中: ${uiState.onlineLobbyMemberNames.joinToString(" / ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "※固定配役: 12C聴狂（村3/狼2/占1/霊1/聴狂1/狩1/共2/狐1）・不足分はAIが参加",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            // Host / Guest Transport Selection & Pairing Panel
            if (uiState.multiplayerMode == MultiplayerMode.HOST || uiState.multiplayerMode == MultiplayerMode.GUEST) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "接続方式",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.connectionTransportMode == ConnectionTransportMode.WIFI_LAN,
                        onClick = { onSelectTransportMode(ConnectionTransportMode.WIFI_LAN) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Wi-Fi") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = uiState.connectionTransportMode == ConnectionTransportMode.NEARBY_CONNECTIONS,
                        onClick = { onSelectTransportMode(ConnectionTransportMode.NEARBY_CONNECTIONS) },
                        leadingIcon = {
                            Icon(Icons.Rounded.WifiTethering, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Nearby") },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = if (uiState.isGuestConnected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = expressiveScallopShape(lobes = 10, depth = 0.08f),
                            color = if (uiState.isGuestConnected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (uiState.connectionTransportMode == ConnectionTransportMode.NEARBY_CONNECTIONS) {
                                        Icons.Rounded.WifiTethering
                                    } else {
                                        Icons.Rounded.Nfc
                                    },
                                    contentDescription = null,
                                    tint = if (uiState.isGuestConnected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = uiState.connectionStatusMessage ?: if (uiState.isHostMultiplayer) {
                                "子機を背面にタッチしてね！（最大4人）"
                            } else {
                                "親機を背面にタッチしてね！"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )

                        // Connected human roster summary (Host shows 1..4 players)
                        if (uiState.isHostMultiplayer) {
                            Spacer(modifier = Modifier.height(10.dp))
                            val hostLabel = uiState.myPlayerName.ifBlank { "あなた" }
                            val guestLabels = uiState.connectedGuestNames
                            val rosterText = buildString {
                                append("参加中 (${1 + guestLabels.size}/${WerewolfRoster.MAX_HUMAN_PLAYERS}人): ")
                                append(hostLabel)
                                if (guestLabels.isNotEmpty()) {
                                    append(", ")
                                    append(guestLabels.joinToString(", "))
                                }
                            }
                            Text(
                                text = rosterText,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                textAlign = TextAlign.Center
                            )
                        }

                        if (uiState.isHostMultiplayer && uiState.hostAddressText != null &&
                            uiState.connectedGuestNames.size < WerewolfRoster.MAX_HUMAN_PLAYERS - 1
                        ) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "手動接続用: ${uiState.hostAddressText}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        // Nearby Connections peer list on Guest
                        if (uiState.isGuest && !uiState.isGuestConnected &&
                            uiState.connectionTransportMode == ConnectionTransportMode.NEARBY_CONNECTIONS
                        ) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "近くの親機 (${uiState.nearbyPeers.size}台)",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                TextButton(
                                    onClick = onRefreshNearbyPeers,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("再検索", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            if (uiState.nearbyPeers.isEmpty()) {
                                Text(
                                    text = "親機が見つかりません。親機側で「Nearby」を選んでいるか確認してね。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            } else {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    uiState.nearbyPeers.forEach { peer ->
                                        FilledTonalButton(
                                            onClick = { onConnectNearbyPeer(peer) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("${peer.endpointName} に接続")
                                        }
                                    }
                                }
                            }
                        }

                        if (uiState.isGuest && !uiState.isGuestConnected) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = manualAddress,
                                    onValueChange = onManualAddressChange,
                                    singleLine = true,
                                    placeholder = { Text("例: 192.168.1.10:45777") },
                                    label = { Text("手動接続 (IP:ポート)") },
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                FilledTonalButton(onClick = { onConnectHostManual(manualAddress) }) {
                                    Text("接続")
                                }
                            }
                        }

                        if (uiState.isGuestConnected || uiState.isHostWaiting) {
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(onClick = onDisconnectMultiplayer) {
                                Text(if (uiState.isGuestConnected) "接続を切る" else "待機をやめる")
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
private fun GameSettingsCard(
    config: GameConfig,
    onUpdateTotalPlayers: (Int) -> Unit,
    onUpdateWerewolfCount: (Int) -> Unit,
    onUpdateSeerCount: (Int) -> Unit,
    onUpdatePsychicCount: (Int) -> Unit,
    onUpdateHunterCount: (Int) -> Unit,
    onUpdateMadmanCount: (Int) -> Unit,
    onUpdateListeningMadmanCount: (Int) -> Unit,
    onUpdateFreemasonCount: (Int) -> Unit,
    onUpdateFoxCount: (Int) -> Unit,
    onApply12CPreset: () -> Unit,
    onUpdateBakerCount: (Int) -> Unit,
    onUpdateLoversCount: (Int) -> Unit,
    onUpdateHostMode: (GameHostMode) -> Unit
) {
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "ルール設定",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            FilterChip(
                selected = config.is12CListeningMadman,
                onClick = onApply12CPreset,
                label = { Text("⭐ 12C聴狂プリセット（村3/狼2/占1/霊1/聴狂1/狩1/共2/狐1）") }
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "人数（人間含む・最大12人）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                (5..12).forEach { count ->
                    FilterChip(
                        selected = config.safeTotalPlayers == count,
                        onClick = { onUpdateTotalPlayers(count) },
                        label = { Text("${count}人") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "人狼",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..config.maxWerewolfCount).forEach { count ->
                            FilterChip(
                                selected = config.safeWerewolfCount == count,
                                onClick = { onUpdateWerewolfCount(count) },
                                label = { Text("${count}人") }
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "占い師",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 1).forEach { count ->
                            FilterChip(
                                selected = config.safeSeerCount == count,
                                onClick = { onUpdateSeerCount(count) },
                                label = { Text("${count}人") }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "霊能者",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 1).forEach { count ->
                            FilterChip(
                                selected = config.safePsychicCount == count,
                                onClick = { onUpdatePsychicCount(count) },
                                label = { Text("${count}人") }
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "狩人",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 1).forEach { count ->
                            FilterChip(
                                selected = config.safeHunterCount == count,
                                onClick = { onUpdateHunterCount(count) },
                                label = { Text("${count}人") }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "狂人",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 1).forEach { count ->
                            FilterChip(
                                selected = config.safeMadmanCount == count,
                                onClick = { onUpdateMadmanCount(count) },
                                label = { Text("${count}人") }
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "パン屋",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 1).forEach { count ->
                            FilterChip(
                                selected = config.safeBakerCount == count,
                                onClick = { onUpdateBakerCount(count) },
                                label = { Text("${count}人") }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "聴狂人（狼密談を聴ける）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 1).forEach { count ->
                            FilterChip(
                                selected = config.safeListeningMadmanCount == count,
                                onClick = { onUpdateListeningMadmanCount(count) },
                                label = { Text("${count}人") }
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "妖狐（第3陣営・6人以上）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 1).forEach { count ->
                            FilterChip(
                                selected = config.safeFoxCount == count,
                                enabled = count == 0 || config.safeTotalPlayers >= 6,
                                onClick = { onUpdateFoxCount(count) },
                                label = { Text("${count}人") }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "共有者（7人以上）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 2).forEach { count ->
                            FilterChip(
                                selected = config.safeFreemasonCount == count,
                                enabled = count == 0 || config.safeTotalPlayers >= 7,
                                onClick = { onUpdateFreemasonCount(count) },
                                label = { Text("${count}人") }
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "恋人（第3陣営・6人以上）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 2).forEach { count ->
                            FilterChip(
                                selected = config.safeLoversCount == count,
                                enabled = count == 0 || config.safeTotalPlayers >= 6,
                                onClick = { onUpdateLoversCount(count) },
                                label = { Text("${count}人") }
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ホスト（進行役）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GameHostMode.entries.forEach { mode ->
                            FilterChip(
                                selected = config.hostMode == mode,
                                onClick = { onUpdateHostMode(mode) },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = config.hostMode.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AiLearningCard(
    learning: AiLearningSnapshot,
    isMerged: Boolean,
    canObserveOnline: Boolean,
    onOpenOnlineObserver: () -> Unit,
    onResetLearning: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Psychology,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isMerged) {
                            "AI 学習メモリ（2人統合: ${learning.totalGames}戦）"
                        } else {
                            "AI 学習メモリ（${learning.totalGames}戦）"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
                if (learning.totalGames > 0 || learning.lessons.isNotEmpty() || learning.toneStyles.isNotEmpty()) {
                    IconButton(onClick = onResetLearning, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "学習リセット",
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "初期知識：人狼道（初心者心得・占い師・霊能者・狩人・狂人・人狼）データセット習得済み。雑談・霊界発言を除き、戦術と口調を学習します。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
            )

            if (learning.totalGames > 0 || learning.lessons.isNotEmpty() || learning.toneStyles.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "村人陣営 ${learning.villagerWins}勝 / 人狼陣営 ${learning.werewolfWins}勝",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                if (learning.lessons.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "学んだ戦術",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    learning.lessons.take(2).forEach { lesson ->
                        Text(
                            text = "・$lesson",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                        )
                    }
                }
                if (learning.toneStyles.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "学んだ口調",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    learning.toneStyles.take(2).forEach { tone ->
                        Text(
                            text = "・$tone",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            if (canObserveOnline) {
                Spacer(modifier = Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = onOpenOnlineObserver,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("人狼オンラインを観察して学習")
                }
            }
        }
    }
}

@Composable
private fun RulePillCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        ),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun ModelStatusCard(
    modelStatus: ModelStatus,
    ramTier: DeviceRamTier,
    supportsGuestCoCompute: Boolean,
    isGuestGemma31bEnabled: Boolean,
    activeCoComputeWorkers: Int,
    selectedModel: GemmaModelVariant,
    totalRamBytes: Long,
    isE4BSupported: Boolean,
    selectedBackend: LlmBackendType,
    onSelectModel: (GemmaModelVariant) -> Unit,
    onToggleGuestGemma31b: (Boolean) -> Unit,
    onDownloadModel: () -> Unit,
    onCancelDownload: () -> Unit,
    onRecheckModel: () -> Unit,
    onSwitchBackend: (LlmBackendType) -> Unit
) {
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "AI モデル",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
                Text(
                    text = "RAM(+1GB補正): ${GemmaModelConfig.formatRamGb(totalRamBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (activeCoComputeWorkers > 0) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "⚡ 子機 ${activeCoComputeWorkers}台がAI並列思考（2〜4人同時担当）に参加中！",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            if (ramTier == DeviceRamTier.GUEST_ONLY) {
                Spacer(modifier = Modifier.height(8.dp))
                if (supportsGuestCoCompute) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Gemma 3 1B を子機AIで使う",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "子機としてのみ2〜4プレイヤーの思考を担当し、親機と同時にチャットします（ON/OFF切替可）。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isGuestGemma31bEnabled,
                            onCheckedChange = onToggleGuestGemma31b
                        )
                    }
                    if (!isGuestGemma31bEnabled) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "現在OFF: 親機のAIのみで遊びます。必要なときにいつでもONにできます。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        return@Column
                    }
                } else {
                    Text(
                        text = "メモリが 3GB 未満のため、この端末ではAIモデルを実行できません。子機として親機に接続すれば一緒に遊べます！",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    return@Column
                }
            }

            if (isE4BSupported) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GemmaModelVariant.hostSelectableEntries.forEach { variant ->
                        FilterChip(
                            selected = selectedModel == variant,
                            onClick = { onSelectModel(variant) },
                            label = { Text(variant.shortName) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (modelStatus) {
                ModelStatus.Checking -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("${selectedModel.displayName} を確認中...", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                ModelStatus.NotDownloaded -> {
                    Text(
                        text = "${selectedModel.displayName} が未ダウンロードです",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "端末内で AI を動かすため、モデル（${selectedModel.approxSizeLabel}）をダウンロードしてください。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onDownloadModel,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ダウンロード (${selectedModel.approxSizeLabel})")
                        }
                        OutlinedButton(onClick = onRecheckModel) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                is ModelStatus.Downloading -> {
                    val downloadedMb = modelStatus.downloadedBytes / (1024.0 * 1024.0)
                    val totalMb = if (modelStatus.totalBytes > 0) modelStatus.totalBytes / (1024.0 * 1024.0) else -1.0
                    val progress = if (modelStatus.totalBytes > 0) {
                        (modelStatus.downloadedBytes.toFloat() / modelStatus.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else null

                    Text(
                        text = "${selectedModel.displayName} をダウンロード中...",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (progress != null) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = String.format("%.1f MB / %.1f MB (%.0f%%)", downloadedMb, totalMb, progress * 100f),
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = String.format("%.1f MB ダウンロード済み", downloadedMb),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(onClick = onCancelDownload, modifier = Modifier.fillMaxWidth()) {
                        Text("キャンセル")
                    }
                }

                is ModelStatus.Loading -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "${selectedModel.displayName} を読み込み中 (${modelStatus.backend.label})...",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "初回は数秒〜十数秒かかります",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                is ModelStatus.Ready -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${selectedModel.displayName} 準備完了",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "推論バックエンド: ${modelStatus.backend.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LlmBackendType.entries.forEach { backend ->
                                FilterChip(
                                    selected = selectedBackend == backend,
                                    onClick = { onSwitchBackend(backend) },
                                    label = { Text(backend.label) }
                                )
                            }
                        }
                    }
                }

                is ModelStatus.Error -> {
                    Text(
                        text = "モデルエラー",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = modelStatus.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = onRecheckModel) {
                            Text("再試行")
                        }
                        if (selectedBackend == LlmBackendType.GPU) {
                            OutlinedButton(onClick = { onSwitchBackend(LlmBackendType.CPU) }) {
                                Text("CPUで試す")
                            }
                        }
                    }
                }
            }
        }
    }
}

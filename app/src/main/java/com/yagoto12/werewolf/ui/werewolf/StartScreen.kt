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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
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
import com.yagoto12.werewolf.game.GameConfig
import com.yagoto12.werewolf.game.WerewolfRoster
import com.yagoto12.werewolf.game.WerewolfUiState
import com.yagoto12.werewolf.llm.GemmaModelConfig
import com.yagoto12.werewolf.llm.GemmaModelVariant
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
    onUpdateTotalPlayers: (Int) -> Unit,
    onUpdateWerewolfCount: (Int) -> Unit,
    onUpdateSeerCount: (Int) -> Unit,
    onUpdateCpuName: (Int, String) -> Unit,
    onResetCpuNames: () -> Unit,
    onSelectModel: (GemmaModelVariant) -> Unit,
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
                ) {
                    Text("決定")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingCpuIndex = null }) {
                    Text("キャンセル")
                }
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
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // M3E Expressive Hero Emblem
            Surface(
                shape = expressiveScallopShape(lobes = 9, depth = 0.08f),
                color = MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 4.dp,
                modifier = Modifier.size(96.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.NightlightRound,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "AI 人狼ゲーム",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Powered by ${uiState.selectedModel.displayName} (On-Device)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Summary Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RulePillCard(
                    icon = Icons.Rounded.Groups,
                    title = "${config.safeTotalPlayers}人村",
                    subtitle = "あなた + CPU ${config.safeTotalPlayers - 1}人",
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

            // Game Setup Card (5-8 players, 0-1 Seer, 1-2 Werewolves)
            GameSettingsCard(
                config = config,
                onUpdateTotalPlayers = onUpdateTotalPlayers,
                onUpdateWerewolfCount = onUpdateWerewolfCount,
                onUpdateSeerCount = onUpdateSeerCount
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
                            ) {
                                Text("戻す", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    val aiNames = WerewolfRoster.previewAiNames(
                        totalPlayers = config.safeTotalPlayers,
                        customNames = uiState.customCpuNames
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

            Spacer(modifier = Modifier.height(14.dp))

            // AI Learning Memory Card
            AiLearningCard(
                learning = uiState.learning,
                onResetLearning = onResetLearning
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Model Status, 12GB+ E4B Selector & Backend Card
            ModelStatusCard(
                modelStatus = uiState.modelStatus,
                selectedModel = uiState.selectedModel,
                totalRamBytes = uiState.totalRamBytes,
                isE4BSupported = uiState.isE4BSupported,
                selectedBackend = uiState.selectedBackend,
                onSelectModel = onSelectModel,
                onDownloadModel = onDownloadModel,
                onCancelDownload = onCancelDownload,
                onRecheckModel = onRecheckModel,
                onSwitchBackend = onSwitchBackend
            )

            Spacer(modifier = Modifier.height(20.dp))

            // M3E Expressive Large Pill CTA Button
            val isReady = uiState.modelStatus is ModelStatus.Ready
            Button(
                onClick = onStartGame,
                enabled = isReady,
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
                Text(
                    text = if (isReady) "${config.safeTotalPlayers}人で人狼を始める" else "AIモデルの準備が必要です",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameSettingsCard(
    config: GameConfig,
    onUpdateTotalPlayers: (Int) -> Unit,
    onUpdateWerewolfCount: (Int) -> Unit,
    onUpdateSeerCount: (Int) -> Unit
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

            Text(
                text = "人数（あなた含む）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(5, 6, 7, 8).forEach { count ->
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
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "人狼",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2).forEach { count ->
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        }
    }
}

@Composable
private fun AiLearningCard(
    learning: AiLearningSnapshot,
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
                        text = "AI 学習メモリ（${learning.totalGames}戦）",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
                if (learning.totalGames > 0) {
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

            if (learning.totalGames == 0) {
                Text(
                    text = "初期知識：占い師の2日目朝CO・人狼の稀な占い師騙りを習得済み。対戦を重ねるとさらに学習します。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                )
            } else {
                Text(
                    text = "村人陣営 ${learning.villagerWins}勝 / 人狼陣営 ${learning.werewolfWins}勝",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                if (learning.lessons.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    learning.lessons.take(2).forEach { lesson ->
                        Text(
                            text = "・$lesson",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                        )
                    }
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
    selectedModel: GemmaModelVariant,
    totalRamBytes: Long,
    isE4BSupported: Boolean,
    selectedBackend: LlmBackendType,
    onSelectModel: (GemmaModelVariant) -> Unit,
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
            // Model Variant Selector (E4B unlocked on 12GB+ RAM devices)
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
                    text = "RAM: ${GemmaModelConfig.formatRamGb(totalRamBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isE4BSupported) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GemmaModelVariant.entries.forEach { variant ->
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

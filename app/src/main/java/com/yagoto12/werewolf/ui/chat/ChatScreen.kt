package com.yagoto12.werewolf.ui.chat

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yagoto12.werewolf.llm.GemmaModelConfig

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    modifier: Modifier = Modifier,
    viewModel: ChatViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var inputText by rememberSaveable { mutableStateOf("") }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = GemmaModelConfig.MODEL_NAME,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = when (val status = uiState.modelStatus) {
                                is ModelStatus.Ready -> "準備完了 (${status.backend.label})"
                                is ModelStatus.Loading -> "読み込み中 (${status.backend.label})..."
                                is ModelStatus.Downloading -> "ダウンロード中..."
                                ModelStatus.NotDownloaded -> "モデル未ダウンロード"
                                ModelStatus.Checking -> "確認中..."
                                is ModelStatus.Error -> "エラー"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (uiState.modelStatus is ModelStatus.Ready) {
                        LlmBackendType.entries.forEach { backend ->
                            FilterChip(
                                selected = uiState.selectedBackend == backend,
                                onClick = { viewModel.switchBackend(backend) },
                                label = { Text(backend.label) },
                                enabled = !uiState.isGenerating,
                                modifier = Modifier.padding(end = 4.dp)
                            )
                        }
                        TextButton(
                            onClick = { viewModel.resetConversation() },
                            enabled = !uiState.isGenerating && uiState.messages.isNotEmpty()
                        ) {
                            Text("クリア")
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
            when (val status = uiState.modelStatus) {
                ModelStatus.Checking -> {
                    CenteredStatusCard(
                        title = "モデルを確認中...",
                        body = "端末内の Gemma 4 E2B モデルを確認しています。",
                        showSpinner = true
                    )
                }

                ModelStatus.NotDownloaded -> {
                    ModelSetupCard(
                        onDownloadClick = { viewModel.startDownload() },
                        onRecheckClick = { viewModel.checkAndLoadModel() }
                    )
                }

                is ModelStatus.Downloading -> {
                    DownloadProgressCard(
                        downloadedBytes = status.downloadedBytes,
                        totalBytes = status.totalBytes,
                        onCancelClick = { viewModel.cancelDownload() }
                    )
                }

                is ModelStatus.Loading -> {
                    CenteredStatusCard(
                        title = "${GemmaModelConfig.MODEL_NAME} を読み込み中...",
                        body = "バックエンド: ${status.backend.label}\n初回ロードには数秒〜十数秒かかることがあります。",
                        showSpinner = true
                    )
                }

                is ModelStatus.Error -> {
                    ErrorCard(
                        message = status.message,
                        onRetryClick = { viewModel.checkAndLoadModel() },
                        onTryCpuClick = { viewModel.switchBackend(LlmBackendType.CPU) },
                        showCpuOption = uiState.selectedBackend == LlmBackendType.GPU
                    )
                }

                is ModelStatus.Ready -> {
                    MessageList(
                        messages = uiState.messages,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )

                    uiState.errorMessage?.let { err ->
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = err,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    HorizontalDivider()

                    ChatInputBar(
                        value = inputText,
                        onValueChange = { inputText = it },
                        isGenerating = uiState.isGenerating,
                        onSend = {
                            val toSend = inputText
                            inputText = ""
                            viewModel.sendMessage(toSend)
                        },
                        onStop = { viewModel.stopGeneration() }
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageList(
    messages: List<ChatMessage>,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val lastTextLength = messages.lastOrNull()?.text?.length ?: 0

    LaunchedEffect(messages.size, lastTextLength) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    if (messages.isEmpty()) {
        Box(
            modifier = modifier.padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Gemma 4 E2B とオフラインで会話できます。\n下の入力欄からメッセージを送ってみてください。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(
            state = listState,
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { message ->
                ChatBubble(message = message)
            }
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessage) {
    val isUser = message.role == MessageRole.USER
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            color = if (isUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                val displayText = if (message.text.isEmpty() && message.isStreaming) {
                    "考え中..."
                } else {
                    message.text
                }
                Text(
                    text = displayText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUser) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@Composable
private fun ChatInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    isGenerating: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit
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
            placeholder = { Text("メッセージを入力...") },
            maxLines = 4,
            enabled = !isGenerating,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(
                onSend = {
                    if (!isGenerating && value.isNotBlank()) {
                        onSend()
                    }
                }
            )
        )
        Spacer(modifier = Modifier.width(8.dp))
        if (isGenerating) {
            FilledTonalButton(onClick = onStop) {
                Text("停止")
            }
        } else {
            Button(
                onClick = onSend,
                enabled = value.isNotBlank()
            ) {
                Text("送信")
            }
        }
    }
}

@Composable
private fun ModelSetupCard(
    onDownloadClick: () -> Unit,
    onRecheckClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "${GemmaModelConfig.MODEL_NAME} の準備",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "オンデバイスで会話するため、${GemmaModelConfig.MODEL_FILENAME}（約 2.58 GB）を端末にダウンロードします。Wi-Fi 環境での実行を推奨します。",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onDownloadClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("モデルをダウンロード (約 2.6 GB)")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onRecheckClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("配置済みファイルを再確認")
                }
            }
        }
    }
}

@Composable
private fun DownloadProgressCard(
    downloadedBytes: Long,
    totalBytes: Long,
    onCancelClick: () -> Unit
) {
    val downloadedMb = downloadedBytes / (1024.0 * 1024.0)
    val totalMb = if (totalBytes > 0) totalBytes / (1024.0 * 1024.0) else -1.0
    val progress = if (totalBytes > 0) {
        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "${GemmaModelConfig.MODEL_NAME} をダウンロード中...",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = String.format("%.1f MB / %.1f MB (%.0f%%)", downloadedMb, totalMb, progress * 100f),
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = String.format("%.1f MB ダウンロード済み", downloadedMb),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(
                    onClick = onCancelClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("キャンセル")
                }
            }
        }
    }
}

@Composable
private fun CenteredStatusCard(
    title: String,
    body: String,
    showSpinner: Boolean
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (showSpinner) {
                CircularProgressIndicator(modifier = Modifier.size(40.dp))
                Spacer(modifier = Modifier.height(16.dp))
            }
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ErrorCard(
    message: String,
    onRetryClick: () -> Unit,
    onTryCpuClick: () -> Unit,
    showCpuOption: Boolean
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "エラーが発生しました",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onRetryClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("再試行")
                }
                if (showCpuOption) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onTryCpuClick,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("CPU バックエンドで試す")
                    }
                }
            }
        }
    }
}

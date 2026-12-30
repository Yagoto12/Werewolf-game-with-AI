package com.yagoto12.werewolf.ui.werewolf

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.yagoto12.werewolf.game.WerewolfUiState
import com.yagoto12.werewolf.ui.chat.ModelStatus
import org.json.JSONTokener

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnlineObserverScreen(
    uiState: WerewolfUiState,
    onBack: () -> Unit,
    onAnalyzeLog: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Web観戦, 1 = ログ貼り付け
    var urlInput by remember { mutableStateOf("https://zinro.net/") }
    var currentUrl by remember { mutableStateOf("https://zinro.net/") }
    var showUrlBar by remember { mutableStateOf(false) }
    var isPageLoading by remember { mutableStateOf(true) }
    var webErrorText by remember { mutableStateOf<String?>(null) }
    var pastedLog by remember { mutableStateOf("") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val isModelReady = uiState.modelStatus is ModelStatus.Ready

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxSize()
            .displayCutoutPadding()
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Fullscreen Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "戻る")
                }
                Text(
                    text = "人狼Online 観察",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    leadingIcon = { Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    label = { Text("Web", style = MaterialTheme.typography.labelSmall) }
                )
                Spacer(modifier = Modifier.width(4.dp))
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    leadingIcon = { Icon(Icons.Rounded.Psychology, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    label = { Text("貼付", style = MaterialTheme.typography.labelSmall) }
                )
                if (selectedTab == 0) {
                    IconButton(onClick = { webViewRef?.reload() }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "更新", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { showUrlBar = !showUrlBar }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = if (showUrlBar) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "URL設定",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (selectedTab == 0 && isPageLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
                HorizontalDivider()
            }

            // Learned Result Banner
            uiState.onlineLearnResult?.let { learned ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "学習完了: $learned",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            val combinedError = webErrorText ?: uiState.errorMessage
            combinedError?.let { err ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                webErrorText = null
                                webViewRef?.reload()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("再読込", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            if (selectedTab == 0) {
                AnimatedVisibility(visible = showUrlBar) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it },
                                singleLine = true,
                                label = { Text("URL") },
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            OutlinedButton(onClick = {
                                val trimmed = urlInput.trim()
                                val target = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                                    trimmed
                                } else {
                                    "https://$trimmed"
                                }
                                webErrorText = null
                                currentUrl = target
                                webViewRef?.loadUrl(target)
                            }) {
                                Text("開く")
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val presets = listOf(
                                "人狼Online" to "https://zinro.net/",
                                "モバイル版" to "https://zinro.net/m/",
                                "Google検索" to "https://www.google.com/search?q=%E4%BA%BA%E7%8B%BCOnline+%E3%83%AD%E3%82%B0"
                            )
                            presets.forEach { (label, url) ->
                                FilterChip(
                                    selected = currentUrl == url,
                                    onClick = {
                                        webErrorText = null
                                        urlInput = url
                                        currentUrl = url
                                        webViewRef?.loadUrl(url)
                                    },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }

                // Full-width, full-height WebView
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                settings.setSupportZoom(true)
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        isPageLoading = true
                                        webErrorText = null
                                        if (!url.isNullOrBlank()) {
                                            urlInput = url
                                            currentUrl = url
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        isPageLoading = false
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        if (request?.isForMainFrame == true) {
                                            isPageLoading = false
                                            webErrorText = "ページを開けませんでした (${error?.description ?: "接続エラー"})"
                                        }
                                    }
                                }
                                loadUrl(currentUrl)
                                webViewRef = this
                            }
                        },
                        update = { view -> webViewRef = view },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Bottom Observe CTA
                Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            webViewRef?.evaluateJavascript(
                                "(function(){ return (document.body && document.body.innerText) ? document.body.innerText.slice(0, 3000) : ''; })()"
                            ) { rawJsString ->
                                val decoded = try {
                                    JSONTokener(rawJsString).nextValue()?.toString().orEmpty()
                                } catch (_: Exception) {
                                    rawJsString.orEmpty().trim('"')
                                }
                                onAnalyzeLog(decoded)
                            }
                        },
                        enabled = isModelReady && !uiState.isAnalyzingOnline,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .height(48.dp)
                    ) {
                        if (uiState.isAnalyzingOnline) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Gemmaがプレイを観察・学習中...")
                        } else {
                            Text(if (isModelReady) "この画面のプレイを観察して学習" else "AIモデルを読み込んでください")
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "人狼Online（zinro.net）などの観戦ログや会話を貼り付けると、霊界での発言や雑談を自動で除外し、戦術と口調（言い回し）を抽出して次回に活かします。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = pastedLog,
                        onValueChange = { pastedLog = it },
                        label = { Text("対戦ログ・会話テキスト") },
                        placeholder = { Text("例：\nA: 占いCO、Bは人間だったよ\nC: いや、自分も占い師でAが人狼だよ\n...") },
                        minLines = 10,
                        maxLines = 16,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { onAnalyzeLog(pastedLog) },
                        enabled = isModelReady && !uiState.isAnalyzingOnline && pastedLog.trim().length >= 20,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        if (uiState.isAnalyzingOnline) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Gemmaが観察・分析中...")
                        } else {
                            Text(if (isModelReady) "ログを観察して特徴を学習" else "AIモデルを読み込んでください")
                        }
                    }
                }
            }
        }
    }
}

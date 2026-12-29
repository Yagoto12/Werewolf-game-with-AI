package com.yagoto12.werewolf

import android.nfc.NfcAdapter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.yagoto12.werewolf.game.MultiplayerMode
import com.yagoto12.werewolf.game.WerewolfViewModel
import com.yagoto12.werewolf.net.NfcReaderHelper
import com.yagoto12.werewolf.ui.theme.WerewolfGameWithAITheme
import com.yagoto12.werewolf.ui.werewolf.WerewolfApp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val werewolfViewModel: WerewolfViewModel by viewModels()
    private var nfcAdapter: NfcAdapter? = null
    private var readerModeActive = false

    private val nfcReaderCallback = NfcAdapter.ReaderCallback { tag ->
        val payload = NfcReaderHelper.readHostPayload(tag)
        if (payload != null) {
            runOnUiThread {
                werewolfViewModel.onNfcPayloadScanned(payload)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                werewolfViewModel.uiState
                    .map { it.multiplayerMode == MultiplayerMode.GUEST && !it.isGuestConnected }
                    .distinctUntilChanged()
                    .collect { shouldRead ->
                        updateNfcReaderMode(shouldRead)
                    }
            }
        }

        setContent {
            WerewolfGameWithAITheme {
                WerewolfApp(viewModel = werewolfViewModel)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        updateNfcReaderMode(false)
    }

    private fun updateNfcReaderMode(enable: Boolean) {
        val adapter = nfcAdapter ?: return
        if (!adapter.isEnabled) return
        if (enable && !readerModeActive) {
            runCatching {
                adapter.enableReaderMode(
                    this,
                    nfcReaderCallback,
                    NfcAdapter.FLAG_READER_NFC_A or
                        NfcAdapter.FLAG_READER_NFC_B or
                        NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
                    null
                )
                readerModeActive = true
            }
        } else if (!enable && readerModeActive) {
            runCatching {
                adapter.disableReaderMode(this)
            }
            readerModeActive = false
        }
    }
}

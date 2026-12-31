package com.yagoto12.werewolf

import android.Manifest
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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

    private val nearbyPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.isNotEmpty() && results.values.all { it }
        werewolfViewModel.onNearbyPermissionResult(granted)
    }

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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        hideSystemBars()

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                launch {
                    werewolfViewModel.uiState
                        .map { it.multiplayerMode == MultiplayerMode.GUEST && !it.isGuestConnected }
                        .distinctUntilChanged()
                        .collect { shouldRead ->
                            updateNfcReaderMode(shouldRead)
                        }
                }
                launch {
                    werewolfViewModel.uiState
                        .map { it.nearbyNeedsPermission }
                        .distinctUntilChanged()
                        .collect { needsPermission ->
                            if (needsPermission) {
                                werewolfViewModel.clearNearbyPermissionFlag()
                                val perms = when {
                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                                        Manifest.permission.BLUETOOTH_SCAN,
                                        Manifest.permission.BLUETOOTH_ADVERTISE,
                                        Manifest.permission.BLUETOOTH_CONNECT,
                                        Manifest.permission.NEARBY_WIFI_DEVICES
                                    )

                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> arrayOf(
                                        Manifest.permission.BLUETOOTH_SCAN,
                                        Manifest.permission.BLUETOOTH_ADVERTISE,
                                        Manifest.permission.BLUETOOTH_CONNECT,
                                        Manifest.permission.ACCESS_FINE_LOCATION
                                    )

                                    else -> arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION
                                    )
                                }
                                nearbyPermissionLauncher.launch(perms)
                            }
                        }
                }
            }
        }

        setContent {
            WerewolfGameWithAITheme {
                WerewolfApp(viewModel = werewolfViewModel)
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        }
    }

    override fun onPause() {
        super.onPause()
        updateNfcReaderMode(false)
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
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

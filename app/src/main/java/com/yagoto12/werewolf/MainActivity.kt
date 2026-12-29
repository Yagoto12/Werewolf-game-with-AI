package com.yagoto12.werewolf

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.yagoto12.werewolf.ui.theme.WerewolfGameWithAITheme
import com.yagoto12.werewolf.ui.werewolf.WerewolfApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WerewolfGameWithAITheme {
                WerewolfApp()
            }
        }
    }
}

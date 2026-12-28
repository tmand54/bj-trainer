package com.bjtrainer.app

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    internal val vm: TrainerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        setContent { App(vm) }
    }

    override fun onStart() {
        super.onStart()
        vm.visible = true
    }

    override fun onStop() {
        vm.visible = false
        super.onStop()
    }
}

object Felt {
    val base = Color(0xFF0E352D)
    val raised = Color(0xFF17483D)
    val line = Color(0xFF3B6F62)
    val text = Color(0xFFF8F2E4)
    val muted = Color(0xFFB3CBC2)
    val brass = Color(0xFFE2B64B)
    val ink = Color(0xFF17201D)
    val red = Color(0xFFBF2B27)
    val alert = Color(0xFFFFB4A3)
}

@Composable
fun App(vm: TrainerViewModel) {
    val colors = darkColorScheme(
        primary = Felt.brass,
        onPrimary = Felt.ink,
        background = Felt.base,
        surface = Felt.base,
        onSurface = Felt.text,
        onSurfaceVariant = Felt.muted,
        surfaceContainerHighest = Felt.raised,
        outline = Felt.line,
        secondaryContainer = Felt.brass,
        onSecondaryContainer = Felt.ink,
    )
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalContentColor provides Felt.text) {
            Box(
                Modifier.fillMaxSize().background(Felt.base).safeDrawingPadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
                    BackHandler(enabled = vm.screens.size > 1) { vm.back() }
                    when (vm.screens.last()) {
                        Screen.HOME -> HomeScreen(vm)
                        Screen.TABLE -> TableScreen(vm)
                        Screen.FLASH -> FlashScreen(vm)
                        Screen.BOOK -> BookScreen(vm)
                    }
                }
            }
        }
    }
}

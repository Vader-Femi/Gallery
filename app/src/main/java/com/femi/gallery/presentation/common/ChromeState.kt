package com.femi.gallery.presentation.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** App-level UI state that screens can change, e.g. hiding the tab bar during selection. */
@Stable
class ChromeState {
    var bottomBarHidden by mutableStateOf(false)

    /**
     * The tone of the top bar on screen, so the app can paint the status bar area in the same tone and the two read as
     * one band (the screens start below the status bar, which would otherwise show the plain page colour). Null: no
     * tonal top bar, the status bar area stays the page colour.
     */
    var statusBarTone by mutableStateOf<Color?>(null)
        private set

    private var statusBarToneOwner: Any? = null

    fun setStatusBarTone(owner: Any, tone: Color) {
        statusBarToneOwner = owner
        statusBarTone = tone
    }

    /** Only the bar that set the tone may clear it: a screen that leaves after the next one arrived must not wipe its tone. */
    fun clearStatusBarTone(owner: Any) {
        if (statusBarToneOwner === owner) {
            statusBarToneOwner = null
            statusBarTone = null
        }
    }
}

val LocalChromeState = staticCompositionLocalOf { ChromeState() }

/** Hides the bottom tab bar for as long as [hidden] is true and this composable is on screen. */
@Composable
fun HideBottomBarWhile(hidden: Boolean) {
    val chrome = LocalChromeState.current
    DisposableEffect(hidden) {
        chrome.bottomBarHidden = hidden
        onDispose { chrome.bottomBarHidden = false }
    }
}

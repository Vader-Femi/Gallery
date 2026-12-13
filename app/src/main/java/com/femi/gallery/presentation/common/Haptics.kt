package com.femi.gallery.presentation.common

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.layout.ColumnScope
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.femi.gallery.core.haptics.HapticThrottle
import com.femi.gallery.core.haptics.HapticWeight
import com.femi.gallery.core.haptics.HapticsGate
import com.femi.gallery.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** Haptics that are only a light tick; the rest are felt as taps or clicks. */
private val LightHaptics = setOf(
    HapticFeedbackType.TextHandleMove,
    HapticFeedbackType.SegmentTick,
    HapticFeedbackType.SegmentFrequentTick,
    HapticFeedbackType.ContextClick,
    HapticFeedbackType.KeyboardTap,
    HapticFeedbackType.VirtualKey,
)

/**
 * The haptic feedback of the whole app: the system's, but silent when the person turned expressive haptics off in
 * Settings, and with the light ticks spaced so that they are not a buzz. Put in `LocalHapticFeedback` once, at the
 * top, so that everything that asks for a haptic follows the setting, with no code of its own for it.
 */
class GatedHapticFeedback(
    private val delegate: HapticFeedback,
    private val throttle: HapticThrottle = HapticThrottle(),
    private val clock: () -> Long = { SystemClock.uptimeMillis() },
) : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        if (!HapticsGate.enabled) return
        val weight = if (hapticFeedbackType in LightHaptics) HapticWeight.Light else HapticWeight.Strong
        if (!throttle.shouldPlay(weight, clock())) return
        delegate.performHapticFeedback(hapticFeedbackType)
    }
}

@HiltViewModel
class HapticsViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
) : ViewModel() {
    /** Starts from the saved value, so the first screen already follows it. */
    val enabled: StateFlow<Boolean> = settingsRepository.expressiveHaptics
        .stateIn(viewModelScope, SharingStarted.Eagerly, settingsRepository.getExpressiveHapticsSync())
}

/** Makes every haptic below follow the "Expressive haptics" setting. Goes inside the theme, around the app. */
@Composable
fun ProvideExpressiveHaptics(content: @Composable () -> Unit) {
    val viewModel: HapticsViewModel = hiltViewModel()
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    SideEffect { HapticsGate.enabled = enabled }
    FollowHapticsGate()
    val system = LocalHapticFeedback.current
    val gated = remember(system) { GatedHapticFeedback(system) }
    CompositionLocalProvider(LocalHapticFeedback provides gated, content = content)
}

/**
 * The same, inside a window of its own. A dialog, a bottom sheet and a menu are separate Android windows with their own
 * root, and a root can hand its content the system's haptics instead of the gated ones that [ProvideExpressiveHaptics]
 * put in at the top (which Compose versions do is not something to depend on). So every window the app opens puts the
 * gate in again around its content ([ExpressiveAlertDialog], [ExpressiveBottomSheet], [GatedDropdownMenu]), and turns
 * Android's haptic switch of the window's view with the setting too.
 */
@Composable
fun GatedHapticsInWindow(content: @Composable () -> Unit) {
    FollowHapticsGate()
    val current = LocalHapticFeedback.current
    if (current is GatedHapticFeedback) {
        content()
    } else {
        val gated = remember(current) { GatedHapticFeedback(current) }
        CompositionLocalProvider(LocalHapticFeedback provides gated, content = content)
    }
}

/**
 * Android's own haptic switch of the window's view follows the gate, now and whenever the setting changes: the second
 * layer, which stops anything that reaches the view without going through LocalHapticFeedback (components that call
 * the view themselves). Listens to [HapticsGate] directly, so it does not wait for a recomposition.
 */
@Composable
private fun FollowHapticsGate() {
    val view = LocalView.current
    DisposableEffect(view) {
        val apply: (Boolean) -> Unit = { enabled -> view.post { view.isHapticFeedbackEnabled = enabled } }
        view.isHapticFeedbackEnabled = HapticsGate.enabled
        HapticsGate.addListener(apply)
        onDispose { HapticsGate.removeListener(apply) }
    }
}

/** A drop-down menu (its own window) whose content follows the "Expressive haptics" setting. Use it instead of `DropdownMenu`. */
@Composable
fun GatedDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = MenuDefaults.shape,
    containerColor: Color = MenuDefaults.containerColor,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = shape,
        containerColor = containerColor,
    ) {
        GatedHapticsInWindow { content() }
    }
}

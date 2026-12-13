package com.femi.gallery.core.haptics

/** How much a haptic matters: a light tick can be dropped when ticks follow each other too fast, a strong one never is. */
enum class HapticWeight { Light, Strong }

/**
 * Spaces the light ticks (a finger running over a scroller or a strip of photos asks for dozens a second, and the
 * phone's motor cannot play them apart: they blur into a buzz and waste battery). Strong haptics (a switch, a
 * confirmation, a threshold) always play, and restart the spacing so that a tick right after them is dropped too.
 * One instance for the whole app, as there is one motor.
 */
class HapticThrottle(private val minIntervalMillis: Long = DEFAULT_MIN_INTERVAL_MILLIS) {
    private var lastMillis: Long? = null

    /** Whether a haptic of [weight] asked for at [nowMillis] should be played; remembers it when it is. */
    fun shouldPlay(weight: HapticWeight, nowMillis: Long): Boolean {
        val last = lastMillis
        if (weight == HapticWeight.Light && last != null) {
            val elapsed = nowMillis - last
            // A clock that went back is not a reason to stay quiet.
            if (elapsed in 0 until minIntervalMillis) return false
        }
        lastMillis = nowMillis
        return true
    }

    companion object {
        const val DEFAULT_MIN_INTERVAL_MILLIS = 40L
    }
}

/**
 * Whether the person wants the app's expressive haptics (Settings). Read where there is no Compose to ask, such as the
 * video time bar, which is an Android view. The Compose side sets it from the saved setting.
 */
object HapticsGate {
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<(Boolean) -> Unit>()

    /**
     * Set the moment the setting changes (by whoever saves it, not by a screen that notices), and read by every haptic.
     * Whoever listens (see [addListener]) is told when it changes, from whatever thread changed it.
     */
    @Volatile
    var enabled: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            listeners.forEach { it(value) }
        }

    /** Calls [listener] each time [enabled] changes (not now). */
    fun addListener(listener: (Boolean) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (Boolean) -> Unit) {
        listeners.remove(listener)
    }
}

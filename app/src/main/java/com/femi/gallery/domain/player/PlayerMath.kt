package com.femi.gallery.domain.player

import java.util.Locale

/** How a time in the player is written: 00:05, 12:34 or 1:02:03. */
object PlayerTime {
    fun format(ms: Long): String {
        val totalSeconds = (ms / 1000).coerceAtLeast(0)
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val hours = minutes / 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes % 60, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}

/** The small texts of the swipe-to-seek display. */
object SwipeText {
    /** How far a swipe has moved the position, in whole seconds: "+12s", "-5s", "0s". */
    fun delta(deltaMs: Long): String {
        val seconds = deltaMs / 1000
        return if (seconds > 0) "+${seconds}s" else "${seconds}s"
    }
}

/** The volume as the swipe-to-change-volume display shows it. */
object VolumeMath {
    enum class Level { Off, Low, High }

    /** The volume in percent, 0 to 100 (0 while the maximum is not known). */
    fun percent(volume: Int, maxVolume: Int): Int =
        if (maxVolume <= 0) 0 else (volume * 100 / maxVolume).coerceIn(0, 100)

    /** How far the volume bar is filled, 0 to 1. */
    fun fraction(volume: Int, maxVolume: Int): Float = percent(volume, maxVolume) / 100f

    /** Which loudspeaker icon goes with the volume. */
    fun level(volume: Int, maxVolume: Int): Level = when {
        volume <= 0 -> Level.Off
        volume < maxVolume / 2 -> Level.Low
        else -> Level.High
    }
}

/** The maths of the seek bar and the rewind and forward buttons. */
object SeekMath {
    /** What the rewind and forward buttons move by. */
    const val STEP_MS = 10_000L

    /** How far through the video [positionMs] is, 0 to 1 (0 while the length is not known). */
    fun fraction(positionMs: Long, durationMs: Long): Float =
        if (durationMs <= 0L) 0f else (positionMs.toDouble() / durationMs).toFloat().coerceIn(0f, 1f)

    /** The position a [fraction] of the way along the bar stands for. */
    fun positionAt(fraction: Float, durationMs: Long): Long =
        if (durationMs <= 0L) 0L else (fraction.coerceIn(0f, 1f).toDouble() * durationMs).toLong()

    /** How far along a bar [widthPx] wide a touch at [x] is, 0 to 1. */
    fun fractionAt(x: Float, widthPx: Float): Float =
        if (widthPx <= 0f) 0f else (x / widthPx).coerceIn(0f, 1f)

    /** [positionMs] moved by [deltaMs], kept inside the video (only from 0 while the length is not known). */
    fun step(positionMs: Long, deltaMs: Long, durationMs: Long): Long {
        val moved = positionMs + deltaMs
        return if (durationMs <= 0L) moved.coerceAtLeast(0L) else moved.coerceIn(0L, durationMs)
    }
}

/** When the controls fade away on their own. */
object ControlsPolicy {
    const val AUTO_HIDE_MS = 3_000L

    /**
     * Whether the controls should hide after [AUTO_HIDE_MS] without a touch: only while the video plays, and never
     * while a finger is on the seek bar or a sheet is open (hiding then would pull the control from under the person).
     */
    fun shouldAutoHide(isPlaying: Boolean, scrubbing: Boolean, sheetOpen: Boolean): Boolean =
        isPlaying && !scrubbing && !sheetOpen
}

/** The playback speeds on offer. */
object PlaybackSpeeds {
    val options = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

    /** A speed as it is written on its chip: "0.25x", "1x", "2x". */
    fun label(speed: Float): String =
        if (speed == speed.toLong().toFloat()) "${speed.toLong()}x" else "${speed}x"

    /** The index of the option nearest to [speed] (the player may be at a speed that is not on the list). */
    fun nearestIndex(speed: Float): Int =
        options.indices.minByOrNull { kotlin.math.abs(options[it] - speed) } ?: 0
}

/** The repeat button: a video on its own either plays once or goes round again. */
object RepeatToggle {
    // The values of Player.REPEAT_MODE_OFF and REPEAT_MODE_ONE.
    const val OFF = 0
    const val ONE = 1

    fun isRepeating(mode: Int): Boolean = mode != OFF

    fun next(mode: Int): Int = if (isRepeating(mode)) OFF else ONE
}

/** The name of an audio or subtitle track in the list. */
object TrackLabel {
    /**
     * The name the file gives the track, else the language written out in [displayLocale], else [fallback]. A track
     * whose language is "und" (undetermined) has no language to show.
     */
    fun name(label: String?, languageTag: String?, displayLocale: Locale, fallback: String): String {
        label?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val tag = languageTag?.trim()
        if (!tag.isNullOrEmpty() && tag != "und") {
            val language = Locale.forLanguageTag(tag).getDisplayLanguage(displayLocale)
            if (language.isNotBlank()) return language.replaceFirstChar { it.titlecase(displayLocale) }
        }
        return fallback
    }
}

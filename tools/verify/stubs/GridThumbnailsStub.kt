package com.femi.gallery.presentation.common

/**
 * Stand-in for `GridThumbnails.kt`, which the verification scripts leave out: it holds Coil memory-cache keys, and Coil
 * is not available here. It keeps the signature the editor's view model uses (`forget`), so that call is still
 * type-checked; it does nothing.
 */
object GridThumbnails {
    fun forget(mediaId: Long) = Unit
}

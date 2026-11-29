package com.femi.gallery.domain.model

object ShareLimits {
    /**
     * Maximum number of URIs to send in a single Android share sheet intent before offering
     * a ZIP bundle or batched sharing so Android's IntentResolver does not ANR.
     */
    const val BATCH_SIZE = 100
}

object ShareZipNames {
    /**
     * Produces a unique, path-safe ZIP entry name from [rawName] (or a fallback based on
     * [index] and [extension]), deduplicating against [usedNames] (case-insensitively).
     */
    fun uniqueEntryName(
        rawName: String?,
        index: Int,
        extension: String,
        usedNames: MutableSet<String>,
    ): String {
        val safeExtension = extension.trim().let { ext ->
            when {
                ext.isEmpty() -> ""
                ext.startsWith('.') -> ext
                else -> ".$ext"
            }
        }
        val cleaned = rawName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it != "." && it != ".." }
            ?: "item_${index + 1}$safeExtension"

        val dot = cleaned.lastIndexOf('.')
        val (base, ext) = if (dot > 0) {
            cleaned.substring(0, dot) to cleaned.substring(dot)
        } else {
            cleaned to safeExtension
        }

        var candidate = "$base$ext"
        var suffix = 2
        while (!usedNames.add(candidate.lowercase())) {
            candidate = "$base ($suffix)$ext"
            suffix++
        }
        return candidate
    }
}

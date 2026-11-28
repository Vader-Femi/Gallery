package com.femi.gallery.presentation.common

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A guard on the source text: every dialog goes through [ExpressiveAlertDialog] and its buttons through
 * `ExpressiveDialogButton`, so that all dialogs share one look (and the confirm and dismiss roles, the pressed shapes
 * and the haptics). A plain `AlertDialog(` or a `TextButton(` inside a dialog would quietly be the old look again.
 */
class ExpressiveDialogGuardTest {

    private fun sourceRoot(): File {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            for (root in listOf("src/main/java", "app/src/main/java")) {
                val file = File(dir, "$root/com/femi/gallery/presentation")
                if (file.isDirectory) return file
            }
            dir = dir.parentFile
        }
        error("Source root not found")
    }

    private fun kotlinFiles() = sourceRoot().walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    /** The text between the parenthesis that opens at [open] and its match. */
    private fun balanced(text: String, open: Int): String {
        var depth = 0
        for (i in open until text.length) {
            when (text[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) return text.substring(open + 1, i)
                }
            }
        }
        return text.substring(open + 1)
    }

    @Test
    fun noPlainAlertDialogIsLeft() {
        val plain = Regex("""(^|[^A-Za-z])AlertDialog\(""")
        val offenders = kotlinFiles()
            .filter { it.name != "ExpressiveDialog.kt" }
            .filter { plain.containsMatchIn(it.readText()) }
            .map { it.name }
        assertEquals("these files still use a plain AlertDialog: $offenders", emptyList<String>(), offenders)
    }

    @Test
    fun noPlainTextButtonIsInsideAnExpressiveDialog() {
        val offenders = mutableListOf<String>()
        for (file in kotlinFiles()) {
            if (file.name == "ExpressiveDialog.kt") continue
            val text = file.readText()
            var from = 0
            while (true) {
                val at = text.indexOf("ExpressiveAlertDialog(", from)
                if (at < 0) break
                val block = balanced(text, at + "ExpressiveAlertDialog".length)
                if (Regex("""(^|[^A-Za-z])TextButton\(""").containsMatchIn(block)) offenders += file.name
                from = at + 1
            }
        }
        assertEquals("a TextButton sits inside an ExpressiveAlertDialog in: $offenders", emptyList<String>(), offenders)
    }

    @Test
    fun theDialogsAreFound() {
        // The checks above mean nothing if the sources were not found.
        val dialogs = kotlinFiles().sumOf { Regex("""ExpressiveAlertDialog\(""").findAll(it.readText()).count() }
        assertTrue("expected the app's dialogs, found $dialogs", dialogs >= 15)
    }
}

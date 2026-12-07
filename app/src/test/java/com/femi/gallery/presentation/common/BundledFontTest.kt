package com.femi.gallery.presentation.common

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The app bundles a font under the SIL Open Font License, which asks that the licence travels with it. A guard on the
 * files, so that the font cannot be added or changed without the text, and a size limit, so that the 3.9 MB original is
 * not shipped by mistake (the bundled one is trimmed to the axes and the characters the app uses).
 */
class BundledFontTest {

    private fun appDir(): File {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            for (root in listOf("src/main", "app/src/main")) {
                val file = File(dir, root)
                if (File(file, "res").isDirectory) return file
            }
            dir = dir.parentFile
        }
        error("app/src/main not found")
    }

    private fun fonts(): List<File> =
        File(appDir(), "res/font").listFiles { file -> file.extension in setOf("ttf", "otf") }?.toList().orEmpty()

    @Test
    fun theAppBundlesTheFont() {
        assertTrue("expected the bundled font in res/font", fonts().any { it.name == "google_sans_flex.ttf" })
    }

    @Test
    fun theLicenceIsBundledWithTheFont() {
        val licence = File(appDir(), "assets/licenses/GoogleSansFlex-OFL.txt")
        assertTrue("the OFL text must be bundled with the font", licence.isFile)
        val text = licence.readText()
        assertTrue(text.contains("SIL OPEN FONT LICENSE", ignoreCase = true))
        assertTrue(text.contains("Google Sans Flex"))
    }

    @Test
    fun theFontIsTheTrimmedOne() {
        for (font in fonts()) {
            assertTrue("${font.name} is ${font.length()} bytes: trim it to the axes and characters used", font.length() < 1_500_000)
        }
    }
}

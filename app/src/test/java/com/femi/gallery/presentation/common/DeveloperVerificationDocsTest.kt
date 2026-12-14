package com.femi.gallery.presentation.common

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A guard that the guide to Google's developer verification stays true to the build: it names the package name that the
 * app really has, the secrets that the release workflow really uses, and the README points to it. (What Google
 * requires is not something a test can check: the guide lists its sources and its date.)
 */
class DeveloperVerificationDocsTest {

    private fun repoFile(relative: String): File {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            val file = File(dir, relative)
            if (file.exists()) return file
            dir = dir.parentFile
        }
        error("File not found: $relative")
    }

    private val guide get() = repoFile("docs/DEVELOPER_VERIFICATION.md").readText()

    @Test
    fun theGuideNamesThePackageThatTheAppHas() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        val applicationId = Regex("""applicationId\s*=\s*"([^"]+)"""").find(gradle)!!.groupValues[1]
        assertTrue("the guide must name $applicationId", guide.contains(applicationId))
        assertTrue("and no debug suffix may hide a different package", !gradle.contains("applicationIdSuffix"))
    }

    @Test
    fun theGuideNamesTheSecretsOfTheReleaseWorkflow() {
        val workflow = repoFile(".github/workflows/release.yml").readText()
        for (secret in listOf("RELEASE_KEYSTORE_BASE64", "RELEASE_KEY_ALIAS")) {
            assertTrue("the workflow uses $secret", workflow.contains(secret))
            assertTrue("the guide mentions $secret", guide.contains(secret))
        }
    }

    @Test
    fun theReadmePointsToTheGuideAndTheGuideSaysWhenItWasWritten() {
        assertTrue(repoFile("README.md").readText().contains("docs/DEVELOPER_VERIFICATION.md"))
        assertTrue("it must say when it was written, the rules are changing", guide.contains("December 2026") && guide.contains("Sources"))
    }
}

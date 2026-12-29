package us.nineworlds.serenity.structure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Fixture proof for the promotion-bucket absence gate (B4): a simulated created
 * bucket under a fixture ui root is detected by the same
 * [promotionBucketsUnder] scan that enforces R-008/R-009 on the live tree.
 */
class PromotionBucketFixtureTest {

    @Test
    fun `simulated created bucket is detected as a promotion violation`() {
        val fixtureRoot = fixtureUiRoot()
        val created = File(fixtureRoot, "androidtv")

        assertTrue("fixture missing: $created", created.isDirectory)

        val detected = promotionBucketsUnder(fixtureRoot)
        assertEquals(
            "A created promotion bucket must be detected as a violation of the absence gate",
            listOf("androidtv"),
            detected.map { File(it.substringBefore(' ')).name }  // bucket name, evidence suffix stripped
        )
    }

    @Test
    fun `fixture root without any created bucket scans clean`() {
        val emptyRoot = tempDir("empty-ui-root")
        try {
            val detected = promotionBucketsUnder(emptyRoot)
            assertTrue(
                "an empty fixture ui root must not be reported as a violation",
                detected.isEmpty()
            )
        } finally {
            emptyRoot.deleteRecursively()
        }
    }

    private fun fixtureUiRoot(): File = testFixtureRoot("ui")

    private fun tempDir(name: String): File =
        Files.createTempDirectory(name).toFile()
}


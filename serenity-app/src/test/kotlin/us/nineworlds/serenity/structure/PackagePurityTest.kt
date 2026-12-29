package us.nineworlds.serenity.structure

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Structure test: domain purity gate (ADR-20261228-01, R-005 / R-006).
 *
 * The dependency rule is executable, not a convention: every source file under
 * `us.nineworlds.serenity.domain` must have zero imports matching `android.`
 * or `androidx.`. A violation fails the suite — it is never a review comment.
 */
class PackagePurityTest {

    @Test
    fun `domain package root has zero android or androidx imports`() {
        val domainRoot = File(
            moduleRoot(),
            "src/main/kotlin/us/nineworlds/serenity/domain"
        )

        assertTrue(
            "us.nineworlds.serenity.domain package root does not exist at $domainRoot. " +
                "Create the domain/ package root (with package-info.md) before adding domain sources (R-004).",
            domainRoot.isDirectory
        )

        val violations = androidImportsUnder(domainRoot)
        assertTrue(
            "Domain purity violation (R-005): domain/ is pure Kotlin — zero android.* and " +
                "zero androidx.* imports allowed anywhere under us.nineworlds.serenity.domain.\n" +
                violations.joinToString(separator = "\n") { "  - $it" },
            violations.isEmpty()
        )
    }
}

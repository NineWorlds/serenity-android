package us.nineworlds.serenity.structure

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Structure test: promotion-bucket absence gate (ADR-20261228-01, R-008 / R-009).
 *
 * The promotion-only shared buckets must be *absent* — not empty, absent — until
 * a second real consumer exists. Creating `ui/androidtv/`, `ui/common/`, or
 * `ui/navigation/` without the promotion procedure fails CI; it is never a
 * review comment.
 */
class PromotionBucketTest {

    @Test
    fun `promotion buckets do not exist under the ui package`() {
        val uiRoot = File(
            mainSourceRoot(),
            "us/nineworlds/serenity/ui"
        )

        assertTrue(
            "us.nineworlds.serenity.ui package root does not exist at $uiRoot.",
            uiRoot.isDirectory
        )

        val created = promotionBucketsUnder(uiRoot)
        assertTrue(
            "Promotion bucket created without promotion (R-008/R-009): " +
                "ui/androidtv/, ui/common/, ui/navigation/ stay ABSENT until a second " +
                "real consumer exists. Promotion procedure: shared by 2+ Activities on " +
                "one platform -> create ui/androidtv/; shared by 2+ platforms -> first " +
                "ask whether it is a domain model (then domain/); business logic never " +
                "promotes into ui/. One adapter is a hypothetical seam; two adapters " +
                "are a real one.\n" +
                created.joinToString(separator = "\n") { "  - $it" },
            created.isEmpty()
        )
    }
}

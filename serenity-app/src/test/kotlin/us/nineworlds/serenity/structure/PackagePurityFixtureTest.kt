package us.nineworlds.serenity.structure

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Fixture proof for the domain purity gate (B2): a synthetic source importing
 * `android.app.Activity` under a simulated domain root is detected by the same
 * scan logic that enforces R-005/R-006 on the live tree.
 */
class PackagePurityFixtureTest {

    @Test
    fun `violation fixture is detected as impure`() {
        val violating = File(fixtureDomainRoot(), "violating/AndroidCoupledRepository.kt")

        assertTrue("fixture missing: $violating", violating.isFile)
        assertFalse(
            "A source importing android.app.Activity must be detected as a domain purity violation",
            androidImportsUnder(violating).isEmpty()
        )
    }

    @Test
    fun `compliant fixture is reported clean`() {
        val compliant = File(fixtureDomainRoot(), "compliant/SomeRepository.kt")

        assertTrue("fixture missing: $compliant", compliant.isFile)
        assertTrue(
            "A source with no android/androidx imports must be reported clean",
            androidImportsUnder(compliant).isEmpty()
        )
    }

    private fun fixtureDomainRoot(): File = testFixtureRoot("domain")
}

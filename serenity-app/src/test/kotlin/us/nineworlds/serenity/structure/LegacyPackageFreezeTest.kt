package us.nineworlds.serenity.structure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Structure test: legacy freeze gate (ADR-20261228-01, R-007).
 *
 * The legacy package roots (`ui/activity`, `ui/leanback`, `ui/video`,
 * `fragments`, `widgets`) are frozen: the live inventory must equal the
 * committed snapshot byte-for-byte, in both directions — no additions, no
 * removals. Legacy code is deleted in Phase 5, never relocated; an inventory
 * change fails CI, it is never a review comment.
 */
class LegacyPackageFreezeTest {

    @Test
    fun `legacy package roots match the frozen inventory snapshot`() {
        val snapshot = legacyInventorySnapshot()
        assertTrue(
            "Frozen inventory snapshot missing at ${SNAPSHOT.relativePath}; " +
                "it is the baseline for the freeze gate (R-007).",
            snapshot.isNotEmpty()
        )

        val serenityPackageRoot = File(mainSourceRoot(), "us/nineworlds/serenity")
        val live = legacyRoots()
            .flatMap { relativeSourcePathsUnder(it, anchor = serenityPackageRoot) }
            .sorted()

        assertEquals(
            "Legacy freeze violation (R-007): the legacy roots are frozen — code is " +
                "deleted in Phase 5, never relocated, and nothing new may appear " +
                "under them. If this is a sanctioned change, regenerate " +
                "legacy_inventory.txt via the SPEC-002 process, never by hand-editing to green.\n" +
                "snapshot-only (deleted from tree):\n" +
                (snapshot - live.toSet()).joinToString(separator = "\n") { "  - $it" } +
                "\nlive-only (added to tree):\n" +
                (live - snapshot.toSet()).joinToString(separator = "\n") { "  - $it" },
            snapshot.sorted(),
            live
        )
    }

    private companion object {
        val SNAPSHOT = LegacyInventorySnapshot(
            relativePath = "prompts/plans/adr-01-activity-first-packages/memory/legacy_inventory.txt",
            file = moduleRoot().resolve("../prompts/plans/adr-01-activity-first-packages/memory/legacy_inventory.txt").normalize()
        )

        fun legacyInventorySnapshot(): List<String> =
            SNAPSHOT.file.readLines().filter { it.isNotBlank() }

        fun legacyRoots(): List<File> =
            listOf("ui/activity", "ui/leanback", "ui/video", "fragments", "widgets")
                .map { File(mainSourceRoot(), "us/nineworlds/serenity/$it") }
                .filter { it.isDirectory }
    }
}

private data class LegacyInventorySnapshot(val relativePath: String, val file: File)

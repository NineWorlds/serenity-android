package us.nineworlds.serenity.structure

import java.io.File

/**
 * Shared source-tree scanning for structure tests (SPEC-002 Phases 2-4).
 *
 * Pure JVM: walks a directory tree and returns every `android.*`/`androidx.*`
 * import with file:line evidence. One implementation serves both the live-tree
 * gate and fixture-based detection tests.
 */
internal const val ANDROID_IMPORT_REGEX_PATTERN = "^\\s*import\\s+(android|androidx)\\."

internal fun androidImportsUnder(target: File): List<String> {
    val importRegex = Regex(ANDROID_IMPORT_REGEX_PATTERN)
    val violations = mutableListOf<String>()
    target
        .walkTopDown()
        .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
        .forEach { file ->
            file.useLines { lines ->
                lines.forEachIndexed { index, line ->
                    if (importRegex.containsMatchIn(line)) {
                        violations += "${file.path}:${index + 1}: ${line.trim()}"
                    }
                }
            }
        }
    return violations
}

internal inline fun File.useLines(block: (Sequence<String>) -> Unit) {
    bufferedReader().use { reader -> block(reader.lineSequence()) }
}

/** Walks up from the JVM working directory to the serenity-app module root. */
internal fun moduleRoot(): File {
    var dir: File? = File(System.getProperty("user.dir")).absoluteFile
    while (dir != null) {
        if (dir.name == "serenity-app") return dir
        dir = dir.parentFile
    }
    error("Cannot locate serenity-app module from ${System.getProperty("user.dir")}")
}

/** The consolidated main source root (`serenity-app/src/main/kotlin`). */
internal fun mainSourceRoot(): File = File(moduleRoot(), "src/main/kotlin")

/**
 * Every `kt`/`java` source file under [root] as a path relative to [anchor],
 * sorted, one per line — the format of `memory/legacy_inventory.txt`
 * (e.g. anchor = `us/nineworlds/serenity` → `ui/activity/login/LoginUserActivity.kt`).
 */
internal fun relativeSourcePathsUnder(root: File, anchor: File): List<String> =
    root
        .walkTopDown()
        .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
        .map { it.relativeTo(anchor).path }
        .sorted()
        .toList()

/**
 * Fixture roots under `src/test/resources/structure/<subpath>`, resolved from
 * the module directory rather than the classpath: AGP unit-test resource
 * extraction does not reliably surface them at runtime, and fixtures here are
 * directories/source files to scan, not classpath resources.
 */
internal fun testFixtureRoot(subpath: String): File =
    File(moduleRoot(), "src/test/resources/structure/$subpath")

/**
 * Returns the promotion buckets (`ui/androidtv`, `ui/common`, `ui/navigation`)
 * that exist as directories under the given ui root, with path evidence. Absence
 * is the gate: bucket creation without the promotion procedure fails CI (R-008/R-009).
 */
internal fun promotionBucketsUnder(uiRoot: File): List<String> =
    listOf("androidtv", "common", "navigation")
        .filter { File(uiRoot, it).isDirectory }
        .map { "${uiRoot.path}/$it (created without promotion)" }

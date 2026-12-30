/**
 * Git Hooks Script Plugin
 *
 * Distributes the vendored multihooks.py (Apache-2.0, Carlos Jenkins) into the
 * repository's git hooks directory and symlinks the standard hook names to it.
 * multihooks then delegates each hook invocation to every executable found in
 * a "<hook>.d/" directory, in alphabetical order, aborting on first failure.
 *
 * Install happens during Gradle *configuration* so hooks are ready before any
 * task runs, and is strictly idempotent: nothing is rewritten when the hooks
 * are already in place.
 *
 * Configuration-cache compatible: the external `git rev-parse` call and CI
 * detection run inside a ValueSource, so the process is spawned at most once
 * and the result is reused from the configuration cache afterwards.
 *
 * Skipped (with a single log line) when:
 *   - running on CI (GITLAB_CI, CI, GITHUB_ACTIONS, JENKINS_URL, CIRCLECI,
 *     TRAVIS, TEAMCITY_VERSION, BUILDKITE, DRONE, CODEBUILD_BUILD_ID)
 *   - the build is not inside a git work tree
 *   - -PskipGitHooks=true is passed
 *
 * Apply via (root build.gradle.kts):
 *   apply(from = rootProject.file("gradle/plugins/git-hooks.gradle.kts"))
 */

import org.gradle.api.Project
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import java.io.File
import java.io.Serializable

// Hook names that get symlinked to multihooks.py. Each will delegate to a
// "<hook>.d/" directory of executable sub-hooks; add names here as needed.
val multihookNames = listOf("pre-commit", "commit-msg", "pre-push")

// Vendored, byte-exact copy of
// https://gist.githubusercontent.com/carlos-jenkins/89da9dcf9e0d528ac978311938aade43/raw/8aa6d6f2c7d4846c55af9e1c188ea1162a29cc56/multihooks.py
val multihooksSource: File = rootProject.file("config/hooks/multihooks.py")

/**
 * Sub-hooks to distribute into "<hook>.d/" directories next to the multihook
 * symlinks. Each entry runs when git fires that hook (alphabetically, among
 * any other executable sub-hooks present).
 *
 * DISABLED (SPEC-06 Phase 4 deviation, 2026-12-30): 010-ktlint-format.sh is
 * NOT mapped. No ktlint Gradle plugin is applied in this build — formatting
 * is Spotless's (com.diffplug.spotless), which formats fixed target sets and
 * has no staged-file-subset mode, so the hook's
 * `:$module:ktlintFormat -PinternalKtlintGitFilter=...` invocation has no
 * task to call and its core:* / jvm:* / features:* module list is stale.
 * Mapping it would refuse every commit on task-not-found. The script is kept
 * at config/hooks/precommit/010-ktlint-format.sh untouched; re-enable here
 * when the ktlint plugin lands. Until then lint (020) analyzes the content as
 * staged, unformatted.
 */
val subHooks: Map<String, File> = mapOf(
    "pre-commit.d/020-lint-violations.py" to rootProject.file("config/hooks/precommit/020-lint-violations.py")
)

/**
 * Probe result for the host git environment. Computed at most once per
 * configuration (and reused from the configuration cache thereafter).
 */
data class GitEnvironment(
    val ciMarker: String?,
    /** Absolute hooks dir path, or null when not inside a git work tree. */
    val hooksDir: String?
) : Serializable

interface GitEnvironmentParameters : ValueSourceParameters {
    /** Absolute path of the root project directory to run git in. */
    val rootDir: org.gradle.api.provider.Property<String>
}

/**
 * The configuration-cache-sanctioned home for external processes and
 * environment reads at configuration time.
 */
abstract class GitEnvironmentValueSource : ValueSource<GitEnvironment, GitEnvironmentParameters> {
    override fun obtain(): GitEnvironment {
        val ciMarker = sequenceOf(
            "GITLAB_CI",
            "CI",
            "GITHUB_ACTIONS",
            "JENKINS_URL",
            "CIRCLECI",
            "TRAVIS",
            "TEAMCITY_VERSION",
            "BUILDKITE",
            "DRONE",
            "CODEBUILD_BUILD_ID"
        ).firstOrNull { System.getenv(it) != null }
        if (ciMarker != null) {
            return GitEnvironment(ciMarker, null)
        }

        val rootDir = File(parameters.rootDir.get())
        val process = ProcessBuilder("git", "rev-parse", "--git-path", "hooks")
            .directory(rootDir)
            .start()
        process.outputStream.close() // git never reads stdin
        val path = process.inputStream.use { stream ->
            stream.readBytes().toString(Charsets.UTF_8).trim()
        }
        val exitedCleanly = process.waitFor() == 0

        val hooksDir = when {
            !exitedCleanly || path.isEmpty() -> null
            else -> {
                val candidate = File(path)
                (if (candidate.isAbsolute) candidate else File(rootDir, path)).absolutePath
            }
        }
        return GitEnvironment(null, hooksDir)
    }
}

/** True when [link] already points at [target] (or matches content when copied) — the "do nothing" fast path. */
fun isInstalled(link: File, target: File): Boolean {
    if (java.nio.file.Files.isSymbolicLink(link.toPath())) {
        return java.nio.file.Files.readSymbolicLink(link.toPath()).toFile().absolutePath ==
            target.absolutePath
    }
    return link.isFile && java.nio.file.Files.readString(link.toPath()) == java.nio.file.Files.readString(target.toPath())
}

/** True when an existing entry may be replaced because it is not user-owned. */
fun safeReplacement(existing: File): Boolean = when {
    !existing.exists() -> true
    java.nio.file.Files.isSymbolicLink(existing.toPath()) -> true
    existing.name.endsWith(".sample") -> true
    existing.name == "multihooks.py" -> true
    subHooks.keys.any { existing.absolutePath.endsWith(it) || existing.name == File(it).name } -> true
    else -> false
}

fun installMultihooks(project: Project, environment: GitEnvironment): Boolean {
    if (environment.ciMarker != null) {
        project.logger.lifecycle("Git hooks: skipping multihooks install (CI detected: ${environment.ciMarker})")
        return false
    }
    val skipHooks = project.providers.gradleProperty("skipGitHooks").orElse("false").get() == "true"
    if (skipHooks) {
        project.logger.lifecycle("Git hooks: skipping multihooks install (-PskipGitHooks=true)")
        return false
    }
    if (!multihooksSource.isFile) {
        project.logger.warn("Git hooks: ${multihooksSource.path} missing; skipping install")
        return false
    }
    val hooksDir = environment.hooksDir?.let(::File)
    if (hooksDir == null || !hooksDir.isDirectory) {
        project.logger.lifecycle("Git hooks: not a git work tree; skipping multihooks install")
        return false
    }

    val installed = File(hooksDir, "multihooks.py")

    // 1. Distribute the script itself — symlink to multihooksSource, falling back to copy if link creation fails.
    if (!isInstalled(installed, multihooksSource)) {
        if (installed.exists() && !safeReplacement(installed)) {
            project.logger.warn(
                "Git hooks: ${installed.path} exists and is not ours; leaving it untouched"
            )
            return false
        }
        if (installed.exists() || java.nio.file.Files.isSymbolicLink(installed.toPath())) {
            installed.delete()
        }
        try {
            java.nio.file.Files.createSymbolicLink(installed.toPath(), multihooksSource.toPath())
        } catch (e: Exception) {
            project.logger.warn("Git hooks: symbolic link creation failed (${e.message}), falling back to copy")
            java.nio.file.Files.copy(
                multihooksSource.toPath(),
                installed.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING
            )
        }
    }
    if (!installed.canExecute()) {
        installed.setExecutable(true)
    }

    // 2. Wire the hook names to multihooks — symlink only when not already there.
    var wired = 0
    for (name in multihookNames) {
        val link = File(hooksDir, name)
        if (isInstalled(link, installed)) continue
        if (link.exists() && !safeReplacement(link)) {
            project.logger.warn(
                "Git hooks: existing $name is not ours; not replacing — " +
                    "sub-hooks under ${name}.d/ will not run"
            )
            continue
        }
        if (link.exists() || java.nio.file.Files.isSymbolicLink(link.toPath())) {
            link.delete()
        }
        java.nio.file.Files.createSymbolicLink(link.toPath(), installed.toPath())
        wired++
    }
    if (wired > 0) {
        project.logger.lifecycle(
            "Git hooks: installed multihooks (wired $wired hook(s): " +
                multihookNames.joinToString(", ")
        )
    }

    // 3. Distribute sub-hooks into respective .d directories — copy only when absent or changed.
    var wiredSubHooks = 0
    for ((relPath, sourceFile) in subHooks) {
        if (!sourceFile.isFile) {
            project.logger.warn("Git hooks: sub-hook source ${sourceFile.path} missing; skipping")
            continue
        }
        val subHookTarget = File(hooksDir, relPath)
        subHookTarget.parentFile?.mkdirs()
        if (!subHookTarget.isFile || subHookTarget.readText() != sourceFile.readText()) {
            if (subHookTarget.exists() && !safeReplacement(subHookTarget)) {
                project.logger.warn(
                    "Git hooks: ${subHookTarget.path} exists and is not ours; leaving it untouched"
                )
                continue
            }
            sourceFile.copyTo(subHookTarget, overwrite = true)
        }
        if (!subHookTarget.canExecute()) {
            subHookTarget.setExecutable(true)
        }
        wiredSubHooks++
    }
    if (wiredSubHooks > 0) {
        project.logger.lifecycle(
            "Git hooks: distributed $wiredSubHooks sub-hook(s)"
        )
    }
    return true
}

val gitEnvironment = providers.of(GitEnvironmentValueSource::class) {
    parameters.rootDir.set(rootDir.absolutePath)
}.get()

installMultihooks(project, gitEnvironment)

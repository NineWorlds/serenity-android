// android-studio-guard.bk.kts
// Enforces Android Studio's buffer-safe tooling rules in ACP server mode.
//
// Install to:
//   - Project-local: <repo>/.bk/tools/android-studio-guard.bk.kts
//   - Global:        ~/.bk/tools/android-studio-guard.bk.kts
//
// What it enforces (when ctx.environment == RunEnvironment.Server):
// 1. Blocks unsafe or non-buffer-safe shell commands (sed, awk, perl, cat, head,
//    tail, tee, ls, find, fd, grep, rg, rm, mv, cp, ./gradlew, and unquoted file
//    redirection) across BOTH `bash` and `mcp__ide-tools__studio_run_shell_command`.
// 2. Optionally forces shell commands through `mcp__ide-tools__studio_run_shell_command`
//    instead of Book's raw `bash` tool so Android Studio flushes unsaved editor
//    buffers before execution and reloads VFS changes afterwards.
// 3. Optionally blocks Book's raw disk file tools (`read_file`, `write_file`,
//    `edit_file`, `grep`, `find`) in favor of `mcp__ide-tools__studio_*`.
// 4. Appends a short reminder to the system prompt via `BeforeAgentStart`.

// ── Configuration ─────────────────────────────────────────────────────────────

// Set true to block raw `bash` and require `mcp__ide-tools__studio_run_shell_command`
// (which flushes unsaved IDE buffers before running and refreshes IDE buffers after).
val REQUIRE_STUDIO_SHELL = true

// Set true to also block Book's built-in disk file tools in favor of `studio_*`.
// Leave false if you need built-in `read_file`/`grep` as a fallback for `.aiexclude`
// paths like `build/test-results/` that Android Studio's MCP tools block.
val BLOCK_BUILTIN_DISK_FILE_TOOLS = false

val SHELL_TOOLS = setOf(
    "bash",
    "mcp__ide-tools__studio_run_shell_command"
)

val BUILTIN_TO_STUDIO_TOOL = mapOf(
    "read_file" to "mcp__ide-tools__studio_read_file",
    "write_file" to "mcp__ide-tools__studio_write_file",
    "edit_file" to "mcp__ide-tools__studio_replace_file_content or mcp__ide-tools__studio_multi_replace_file_content",
    "grep" to "mcp__ide-tools__studio_grep or mcp__ide-tools__studio_code_search",
    "find" to "mcp__ide-tools__studio_find_files"
)

// Shell commands that bypass IDE in-memory buffers or duplicate dedicated IDE tools.
val BLOCKED_SHELL_COMMANDS: Map<String, String> = mapOf(
    // Text/stream mutators & editors
    "sed" to "Use mcp__ide-tools__studio_read_file (with startLine/endLine) for reading or mcp__ide-tools__studio_replace_file_content for editing.",
    "awk" to "Use mcp__ide-tools__studio_read_file, mcp__ide-tools__studio_grep, or dedicated IDE tools instead of awk.",
    "gawk" to "Use mcp__ide-tools__studio_read_file or mcp__ide-tools__studio_grep instead of gawk.",
    "mawk" to "Use mcp__ide-tools__studio_read_file or mcp__ide-tools__studio_grep instead of mawk.",
    "perl" to "Use mcp__ide-tools__studio_replace_file_content or mcp__ide-tools__studio_multi_replace_file_content instead of perl.",
    "tee" to "Use mcp__ide-tools__studio_write_file instead of tee.",

    // File readers that read stale disk instead of IDE buffers
    "cat" to "Use mcp__ide-tools__studio_read_file (operates on in-memory editor buffers).",
    "head" to "Use mcp__ide-tools__studio_read_file with startLine/endLine instead of head.",
    "tail" to "Use mcp__ide-tools__studio_read_file with startLine/endLine instead of tail.",
    "nl" to "Use mcp__ide-tools__studio_read_file instead of nl.",

    // Search & directory listing tools that bypass the IDE index
    "grep" to "Use mcp__ide-tools__studio_grep, mcp__ide-tools__studio_code_search, or mcp__ide-tools__studio_find_usages instead of shell grep.",
    "egrep" to "Use mcp__ide-tools__studio_grep instead of egrep.",
    "fgrep" to "Use mcp__ide-tools__studio_grep instead of fgrep.",
    "rg" to "Use mcp__ide-tools__studio_grep or mcp__ide-tools__studio_code_search instead of rg.",
    "find" to "Use mcp__ide-tools__studio_find_files or mcp__ide-tools__studio_list_files instead of find.",
    "fd" to "Use mcp__ide-tools__studio_find_files instead of fd.",
    "ls" to "Use mcp__ide-tools__studio_list_files instead of ls.",
    "tree" to "Use mcp__ide-tools__studio_list_files(maxDepth = ...) instead of tree.",

    // Direct filesystem mutations outside IDE buffers
    "cp" to "Use mcp__ide-tools__studio_read_file and mcp__ide-tools__studio_write_file instead of cp.",
    "touch" to "Use mcp__ide-tools__studio_write_file instead of touch.",
    "truncate" to "Use mcp__ide-tools__studio_write_file instead of truncate.",

    // Build commands that should run through Android Studio's Gradle tool
    "gradlew" to "Use mcp__ide-tools__studio_gradle_build instead of running gradlew in the shell.",
    "gradle" to "Use mcp__ide-tools__studio_gradle_build instead of running gradle in the shell."
)

// ── Runtime toggle & stats ────────────────────────────────────────────────────

var guardEnabled = true
var blockedCount = 0

// ── Shell command parser (quote-aware to avoid false positives in git messages)

/**
 * Splits a shell command line into top-level pipeline/chained segments outside
 * single and double quotes, so strings like `git commit -m "avoid sed"` are
 * not misread as invoking `sed`.
 */
fun splitShellSegments(command: String): List<String> {
    val segments = mutableListOf<String>()
    val current = StringBuilder()
    var inSingle = false
    var inDouble = false
    var escaped = false
    var i = 0

    while (i < command.length) {
        val c = command[i]
        when {
            escaped -> {
                current.append(c)
                escaped = false
            }
            c == '\\' && !inSingle -> {
                current.append(c)
                escaped = true
            }
            c == '\'' && !inDouble -> {
                inSingle = !inSingle
                current.append(c)
            }
            c == '"' && !inSingle -> {
                inDouble = !inDouble
                current.append(c)
            }
            !inSingle && !inDouble && (c == ';' || c == '\n' || c == '|') -> {
                segments.add(current.toString())
                current.clear()
                // Skip second char of `||`
                if (c == '|' && i + 1 < command.length && command[i + 1] == '|') i++
            }
            !inSingle && !inDouble && c == '&' && i + 1 < command.length && command[i + 1] == '&' -> {
                segments.add(current.toString())
                current.clear()
                i++
            }
            else -> current.append(c)
        }
        i++
    }
    if (current.isNotBlank()) segments.add(current.toString())
    return segments
}

/**
 * Returns true if the command contains an unquoted output redirection (`>` or `>>`)
 * targeting a file (ignoring stderr-to-null `2>/dev/null` and fd dups like `2>&1`).
 */
fun hasUnsafeFileRedirection(command: String): Boolean {
    val stripped = buildString {
        var inSingle = false
        var inDouble = false
        var escaped = false
        for (c in command) {
            when {
                escaped -> escaped = false
                c == '\\' && !inSingle -> escaped = true
                c == '\'' && !inDouble -> inSingle = !inSingle
                c == '"' && !inSingle -> inDouble = !inDouble
                !inSingle && !inDouble -> append(c)
            }
        }
    }
    val withoutSafeRedirects = stripped
        .replace(Regex("""\b\d*>&\d+"""), "")
        .replace(Regex("""\b\d*>\s*/dev/null\b"""), "")
    return withoutSafeRedirects.contains(">")
}

/**
 * Extracts the executable basename from a single shell segment, skipping leading
 * env-var assignments (e.g. `FOO=bar`), `env`, `command`, `sudo`, or `xargs`.
 */
fun extractExecutableName(segment: String): String? {
    val tokens = segment.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
    val wrappers = setOf("env", "command", "nohup", "time", "nice", "sudo", "xargs")
    for (token in tokens) {
        if (token.matches(Regex("""^[A-Za-z_][A-Za-z0-9_]*=.*"""))) continue
        if (token.startsWith("-")) continue
        val base = token.substringAfterLast('/').removePrefix("./")
        if (base in wrappers) continue
        return base
    }
    return null
}

/**
 * Inspects a shell command string and returns a human-readable violation reason,
 * or null if the command is allowed.
 */
fun findShellViolation(command: String): String? {
    if (hasUnsafeFileRedirection(command)) {
        return "Blocked shell file redirection ('>' / '>>'). " +
            "Use mcp__ide-tools__studio_write_file or mcp__ide-tools__studio_replace_file_content " +
            "so edits stay synchronized with Android Studio's editor buffers."
    }

    for (segment in splitShellSegments(command)) {
        val exe = extractExecutableName(segment) ?: continue

        // Block inline python/ruby/node scripts that bypass IDE edit tools,
        // while still allowing repo verification scripts (e.g. `python3 .agents/.../verify_*.py`).
        if (exe in setOf("python", "python3", "ruby", "node") && segment.contains(Regex("""\s-(c|e)\s"""))) {
            return "Blocked inline '$exe -c/-e' script in shell. " +
                "Use Android Studio's buffer-safe tools (studio_read_file, studio_replace_file_content, " +
                "studio_grep) instead of inline script file manipulation."
        }

        val guidance = BLOCKED_SHELL_COMMANDS[exe]
        if (guidance != null) {
            return "Blocked unsafe/non-buffer-safe shell command '$exe'. $guidance"
        }
    }

    return null
}

// ── Interceptors ──────────────────────────────────────────────────────────────

registerInterceptor(ToolCall::class) { event, ctx ->
    if (!guardEnabled || ctx.environment != RunEnvironment.Server) {
        return@registerInterceptor ToolCallResult(block = false)
    }

    // 1. Optional: steer Book's raw disk file tools to Android Studio's buffer-safe MCP tools.
    if (BLOCK_BUILTIN_DISK_FILE_TOOLS) {
        val replacement = BUILTIN_TO_STUDIO_TOOL[event.toolName]
        if (replacement != null) {
            blockedCount++
            return@registerInterceptor ToolCallResult(
                block = true,
                reason = "In Android Studio ACP mode, prefer buffer-safe IDE tools over raw disk '${event.toolName}'. " +
                    "Use $replacement instead."
            )
        }
    }

    // 2. Steer Book's raw `bash` to `mcp__ide-tools__studio_run_shell_command` (buffer-flushing).
    if (REQUIRE_STUDIO_SHELL && event.toolName == "bash") {
        val cmd = event.input["command"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val violation = findShellViolation(cmd)
        blockedCount++
        val detail = violation
            ?: "Use mcp__ide-tools__studio_run_shell_command instead of raw 'bash' so Android Studio " +
                "flushes unsaved editor buffers before running and picks up changes afterwards."
        return@registerInterceptor ToolCallResult(block = true, reason = detail)
    }

    // 3. Enforce buffer-safe shell rules on allowed shell tools (`studio_run_shell_command`, or `bash`).
    if (event.toolName in SHELL_TOOLS) {
        val cmd = event.input["command"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val violation = findShellViolation(cmd)
        if (violation != null) {
            blockedCount++
            return@registerInterceptor ToolCallResult(block = true, reason = violation)
        }
    }

    ToolCallResult(block = false)
}

// Reinforce the policy in the system prompt so the model uses buffer-safe tools on the first try.
registerInterceptor(BeforeAgentStart::class) { event, ctx ->
    if (!guardEnabled || ctx.environment != RunEnvironment.Server) {
        return@registerInterceptor AgentStartResult()
    }
    AgentStartResult(
        systemPrompt = event.systemPrompt + """

            ## Android Studio Buffer-Safe Tooling Policy (Enforced by Extension)
            - NEVER use shell commands (`sed`, `awk`, `perl`, `cat`, `head`, `tail`, `grep`, `rg`, `find`, `ls`, `tee`, `rm`, `mv`, `cp`, `>`, or `./gradlew`) to read, search, edit, or build project files. Calls matching these are blocked at runtime.
            - Use Android Studio's buffer-safe MCP tools instead:
              - Read: `mcp__ide-tools__studio_read_file`
              - Edit: `mcp__ide-tools__studio_replace_file_content`, `mcp__ide-tools__studio_multi_replace_file_content`, `mcp__ide-tools__studio_write_file`
              - Search/List: `mcp__ide-tools__studio_grep`, `mcp__ide-tools__studio_code_search`, `mcp__ide-tools__studio_find_files`, `mcp__ide-tools__studio_list_files`, `mcp__ide-tools__studio_find_usages`
              - Build/Test: `mcp__ide-tools__studio_gradle_build`
            - When a shell command is genuinely required (e.g., `git status`, `git diff`, `git commit`, or running a repo verifier script), use `mcp__ide-tools__studio_run_shell_command` instead of raw `bash`.
        """.trimIndent()
    )
}

// ── Slash Command ─────────────────────────────────────────────────────────────

registerCommand(
    name = "studio-guard",
    description = "Toggle or inspect the Android Studio buffer-safe tooling guard (on|off|status)"
) { args, ctx ->
    when (args.trim().lowercase()) {
        "on" -> {
            guardEnabled = true
            ctx.displayMessage("[studio-guard] Enabled (blocked so far: $blockedCount)")
        }
        "off" -> {
            guardEnabled = false
            ctx.displayMessage("[studio-guard] Disabled for this session")
        }
        else -> {
            val state = if (guardEnabled) "ENABLED" else "DISABLED"
            ctx.displayMessage(
                "[studio-guard] $state | env=${ctx.environment} | " +
                    "requireStudioShell=$REQUIRE_STUDIO_SHELL | " +
                    "blockBuiltinDiskTools=$BLOCK_BUILTIN_DISK_FILE_TOOLS | " +
                    "blockedCalls=$blockedCount"
            )
        }
    }
}

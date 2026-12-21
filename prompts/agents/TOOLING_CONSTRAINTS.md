# AGENT CAPABILITY PROTOCOL

## 1. Tool Selection Strategy: "Best Tool for the Job"
You should not be dogmatic about any single protocol. Instead, choose the tool that provides the highest fidelity, safety, and efficiency for the specific task at hand.

### Hierarchy of Preference:
1. **Internal Native Agent Tools**: Use native, platform-provided capabilities first. These are "closest to the model" and highly optimized. Only bypass these if a specialized tool provides significantly higher precision, context, or safety for the specific task.
2. **Domain-Specific Specialized Tools**: Use tools built for the project's build and platform lifecycle, such as the ones that build, test, and deploy. These understand the project state better than generic tools.
3. **Standardized Interfaces (MCP)**: Use tools exposed through standardized interfaces when you need semantic understanding that the native toolset does not provide. Usage search and static analysis are typical examples.
4. **General Filesystem APIs**: Use the basic read, write, and list tools for simple I/O when semantic understanding isn't required.
5. **Terminal/Shell (Mandatory Last Resort)**: Use the terminal **only** after verifying that no higher-level API (tools 1-4) can perform the action. Before starting a terminal command, you **must** explicitly document in the task spec which tools from categories 1-4 you attempted (or why they are inapplicable) and confirm the failure of those approaches.

### Peer tie-breaker
Categories 1 and 3 sometimes offer the same capability, such as two file readers with identical guarantees. When neither tool is stronger for the task, the runtime environment decides. An agent running inside an IDE uses the IDE-backed tool, because the IDE tool operates on the editor's in-memory buffers. Unsaved user changes stay visible, conflict detection keeps its baseline, and the editor reflects what the agent writes. An agent running outside an IDE uses the native tool. Directory inventory follows its own rule in both environments. Use the dedicated listing tool, never the shell.

## 2. Filesystem & Environment Safety
- **No Directory Creation Tool:** Use your file-writing tool to create a placeholder `.gitkeep` file in the target path.
- **No Delete/Move Tools:**
  1. Write the new file to the destination.
  2. Add the old file path to the "Cleanup & Manual Actions" section of the task spec for human action.
- **Explicit Paths:** All file operations MUST use explicit, absolute, or repository-relative paths.

## 3. Terminal & Human Fallback
- **Terminal as Absolute Last Resort**: Terminal commands are forbidden until you have exhausted all specialized, native, and MCP tools. If a shell command is required, you must first state: "I have attempted [Tool A, Tool B] and they were unable to resolve this. I am now proceeding to shell execution as a last resort."
- **Human-in-the-Loop:** If no terminal tool is available or if the operation is outside of agent capabilities:
  1. Describe the exact terminal commands required.
  2. Explain why these commands are necessary.
  3. Explicitly ask the user to run the commands.
  4. **Wait** for the user to confirm completion before proceeding.
- **Batched self-checks over session output.** The shell restrictions in this section exist so that search and read operations run against the project index instead of raw disk output. Those same checks may run as one batched shell command when they only cover files the agent wrote in the current session (counts, line totals, pattern totals before handoff). Any search for new project information must use the dedicated tools.

## 4. Context Economy
- **Avoid Context Bloat**: Do not request massive amounts of data via generic search tools if a targeted tool can give you the exact information you need.
- **Lazy Discovery**: Prioritize the "Pull" model (reading metadata first) before loading full file contents.

## 5. Verification and evidence

- **Source commands from the build model.** Any build or test command written into a specification, decision record, issue template, or plan must come from the build system's project model, the tools that report artifact, assembly, and test task names. Do not write commands from memory or naming convention. A wrong task name in a document propagates to every reader of that document.
- **Impact analysis needs real data.** Trace consumers with semantic usage search and the build system's consumer mapping before proposing changes. Text search alone misses cross-module wiring.
- **Inspect before proposing structure.** Run static analysis on a file before proposing a structural refactoring for it. Manual review finds design problems. The analyzer catches what review skips, such as suppressions and unused members.

## 6. Task to tool quick reference

| Task | Use | Avoid |
|---|---|---|
| Search file contents | Native text search | Shell grep |
| Locate files by name | Native file search | Shell find |
| Read or write files | Native file tools | Shell redirection and cat |
| List a directory | Dedicated listing tool | Shell ls |
| Trace symbol usage | Semantic usage search | Text search alone |
| Map module consumers | Build system consumer tools | Guessing from imports |
| Resolve build or test task names | Build system project model | Naming convention |
| Assess a file before refactoring | Static analysis plus manual review | Outline reading alone |

Anything the table does not cover falls back to the hierarchy in section 1, with shell execution as the documented last resort. When a Use row has an IDE-backed equivalent, the peer tie-breaker in section 1 decides between the two.

---
name: git-commit-msg
description: Guidelines and rules for writing clear, standard, unslopped Git commit messages using Conventional Commits.
---

# Git Commit Messages

Write clear, meaningful, and standard Git commit messages using Conventional Commits and plain prose.

## The 7 Rules of a Great Commit Message

1. **Separate subject from body with a blank line.**
2. **Limit the subject line to 50 characters.** (Hard limit: 72 characters.)
3. **Capitalize the subject line.** (Capitalize after `type(scope):`).
4. **Do not end the subject line with a period.**
5. **Use the imperative mood in the subject line.** ("Scope", "Add", "Fix", "Refactor", "Remove", not "Scoped", "Added", "Fixing", "Changes").
6. **Wrap the body at 72 characters per line.**
7. **Explain *why* and *what* in the body.** Focus on the problem being solved and the concrete changes made rather than low-level implementation details.

---

## Conventional Commit Structure

```
<type>(<scope>): <Subject in imperative mood>

<Paragraph explaining why this change is necessary and the problem it solves>

<Paragraph(s) explaining what was changed>
```

### Supported Types
- `feat`: A new feature
- `fix`: A bug fix
- `docs`: Documentation-only changes
- `style`: Formatting or visual changes that do not affect code execution
- `refactor`: Code changes that neither fix a bug nor add a feature
- `perf`: Performance improvements
- `test`: Adding or updating tests
- `build`: Build system or external dependency changes
- `ci`: CI configuration files and scripts
- `chore`: Other changes that don't modify `src` or test files

---

## Formatting and Writing Style (Unslop Constraints)

1. **Use plain prose paragraphs.** Do not use bulleted lists, numbered lists, or laundry lists in commit bodies. Write cohesive, complete sentences.
2. **No em dashes.** Do not use em dashes (`—`), en dashes (`–`), or double hyphens (`--`). Use standard punctuation (periods or commas).
3. **No mid-sentence colons.** Avoid colons used as mid-sentence connectors. Use standard sentence structure instead.
4. **No decorative emojis.** Keep subject lines and commit bodies free of emojis.
5. **No AI jargon or filler.** Avoid words like "crucial", "pivotal", "enhance", "leverage", "utilize", "ensure", "foster", "in order to". Use plain, direct verbs ("use", "add", "fix", "allow").
6. **Active voice and complete sentences.** Write full sentences with proper articles (`a`, `the`). Avoid telegraphic shorthand or dropped verbs.

---

## Example

```git
feat(acp): Scope reasoning effort per session

Prevent concurrent ACP sessions from overwriting each other's reasoning
effort on shared agent instances.

AcpAgentSupport materializes sessionEffort as non-null when creating
or loading sessions using explicit _meta effort, replayed session
history, or process default effort.

AcpServerDependencies widens slashCommandHandler to pass the active
AcpAgentSession to AcpCommandCallbacks. AcpCommandCallbacks assigns
session.sessionEffort directly and logs deliberate intent to history.

AcpAgentSession applies sessionEffort to the agent loop before each
turn execution and removes post-command effort sync.

Update ACP documentation, user guide, and sequence diagrams to reflect
per-session effort scoping and materialization.
```

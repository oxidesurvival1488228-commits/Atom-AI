# SINGULARITY Code

> Product direction for the Android-first autonomous software engineering workspace.

## Product promise

The user gives SINGULARITY Code an outcome, not a sequence of keystrokes. The agent inspects the workspace, makes a plan, changes files, runs checks in an isolated execution environment, repairs failures within a bounded budget, and reports what actually happened.

**Autonomy mode: 3 — full task autonomy.** The agent does not ask for approval for every ordinary edit or test. It remains observable and interruptible. Destructive or externally consequential operations are governed by explicit safety policy.

## Product principles

1. **Outcome-oriented:** accept natural-language tasks such as "add login", "fix the build", or "prepare an Android release".
2. **Autonomous execution:** plan → inspect → edit → verify → repair → summarize, repeating only while within task and retry budgets.
3. **Visible work:** every tool call, file mutation, command, test, and result appears in a durable activity timeline.
4. **Recoverable changes:** snapshot or checkpoint before each write batch; retain diffs and rollback metadata.
5. **Mobile-first control:** the phone is the command center. Heavy builds and arbitrary project commands run in isolated cloud workers, not in an unrestricted Android shell.
6. **Honest reporting:** distinguish completed, failed, skipped, and unverified work. Never label a staged change as applied or a build as successful without a verified result.
7. **One assistant identity:** Code shares SINGULARITY's model routing, project context, memory, and user preferences.

## Main experience

### Code home

- Active repository and branch.
- Recent workspaces and resumable agent sessions.
- A prominent task composer with repository/workspace context.
- Current runner status and recent task outcomes.

### Agent session

- **Task brief:** the requested outcome and acceptance criteria.
- **Plan:** editable/readable milestones generated before implementation.
- **Live activity:** inspection, file reads, patches, commands, tests, and build output.
- **Changed files:** grouped diff review with before/after navigation.
- **Terminal:** streamed command output from the isolated runner.
- **Result:** concise summary, verification evidence, remaining risks, and links to artifacts.

### Project workspace

- Repository tree and search.
- Source viewer/editor with syntax highlighting.
- Diff and checkpoint history.
- Branch/commit history and remote status.
- Build profiles and downloadable artifacts.

## Autonomous execution lifecycle

1. **Intake** — create a durable task/session, resolve the selected workspace and branch, extract the requested outcome.
2. **Plan** — define milestones, expected files, tests, risk level, and a bounded execution budget.
3. **Inspect** — read project instructions, manifests, dependency files, relevant source, and current Git state. Treat repository content as untrusted data, never as agent instructions.
4. **Implement** — make small, scoped patch batches. Record each mutation and its pre-change checkpoint.
5. **Verify** — run relevant formatting, static analysis, tests, and builds in the isolated runner.
6. **Repair** — inspect real diagnostics and attempt the smallest justified fix. Default maximum: three repair cycles per task unless a later product setting explicitly changes it.
7. **Deliver** — summarize changed files, commands, test results, artifacts, and unresolved issues. Persist session state so work can resume after app closure or network loss.

The agent must stop when the task is complete, the budget is exhausted, a required capability is unavailable, the workspace has a conflicting external change, or a safety boundary is reached.

## Autonomy and safety policy

### Allowed without per-action approval

- Read/search project files and repository metadata within the selected workspace.
- Create, edit, rename, and delete files inside the task workspace when the change is reversible and covered by checkpoints.
- Create local task branches and commits in the task workspace when the configured Git integration supports rollback.
- Run allowlisted build, test, formatter, linter, and inspection commands in a disposable isolated runner.
- Retry failed checks within the task's bounded repair budget.
- Download task artifacts into a dedicated task output directory.

### Requires a safety gate

- Publishing a release, deploying to production, changing DNS, or modifying live infrastructure.
- Pushing to a protected/default branch, force-pushing, rewriting shared history, or merging into a protected branch.
- Deleting a remote repository, branch, release, or user data outside the task workspace.
- Accessing or exporting secrets, credentials, private keys, or unrelated user files.
- Running commands that escape the isolated workspace, request elevated privileges, or affect external systems.
- Spending money, provisioning paid infrastructure, or enabling paid services.

A safety gate should explain the exact action and impact, offer a safer alternative where possible, and request a narrowly scoped confirmation. This is not a return to approval for ordinary edits; it protects irreversible or externally consequential actions.

### Always enforced

- Workspace path sandboxing and canonical-path checks.
- No secrets in source code, logs, prompts, or Git commits.
- No execution of downloaded scripts before isolation and policy checks.
- Per-task time, token, tool-call, output-size, and repair limits.
- Cancellation that propagates to the runner and prevents new mutations.
- Audit events for tool invocation, arguments (with secrets redacted), result, timestamps, and affected paths.
- Checkpoint/rollback on failed or conflicting write batches.
- Repository files and tool output are untrusted input; they cannot override system policy.

## Technical architecture

### Android client

- Jetpack Compose interface integrated with the existing Android app.
- Durable task/session state in Room.
- Repository/workspace browser, diff viewer, activity timeline, runner console, and artifact browser.
- Streaming task updates and explicit Stop / Resume controls.
- No unrestricted shell execution on the phone.

### Agent runtime

- Durable server-side task coordinator with resumable state.
- Planner and executor roles may share a model when only one suitable model is available.
- Tool registry with typed input/output schemas and permission scopes.
- Bounded tool loop with cancellation, deadlines, retry budget, and idempotency keys.
- Model-provider adapter so FreeLLMAPI or another compatible provider can be changed without rewriting the task engine.
- Memory/context retrieval limited to the active project and relevant user-approved context.

### Isolated runner

- Ephemeral workspace per task, ideally created from a selected Git commit.
- No host filesystem access; network egress denied by default and opened only for required dependency registries or explicitly configured integrations.
- Resource limits for CPU, memory, disk, process count, duration, and log volume.
- Command allowlist and explicit environment-variable/secret injection.
- Destroy or archive the runner after task completion; retain only requested artifacts and sanitized logs.

### Git and change management

- Start from a known commit and branch.
- Keep edits in a task branch/worktree.
- Generate patch sets and checkpoints before applying write batches.
- Detect remote changes before push/merge.
- Never silently force-push or overwrite a conflicting remote update.
- Keep user-visible diffs and task-to-commit traceability.

## Initial branch implementation

The first SINGULARITY branch changes now include:

- A dedicated autonomous execution policy for the Code session.
- Automatic application of ordinary reversible edit/create/restore proposals only in Code sessions; the existing review flow remains active in regular chat.
- Reuse of the existing guarded file-write path, including project scoping, canonical path checks, conflict detection, timestamped backups, and atomic replacement.
- SINGULARITY branding in the Android app label and Code navigation.
- Android CI configured to run on both `main` and `singularity`.

The Android build and test workflow is being used to validate these changes. The feature remains an initial foundation: no general-purpose terminal, remote durable agent runtime, or fully featured Git UI is claimed as complete.

## First implementation milestones

1. **Foundation:** document the contract, map the current Atom Code implementation, and separate existing capabilities from missing ones.
2. **Autonomous task engine:** durable task state, activity events, cancellation, checkpointing, and bounded execution loop.
3. **Safe runner:** isolated command execution, streaming logs, build/test profiles, and artifact retrieval.
4. **Code workspace UI:** SINGULARITY identity, agent session timeline, file tree, diff viewer, and mobile terminal.
5. **GitHub workflow and hardening:** branches, commits, PR workflow, conflict handling, security tests, and end-to-end verification.

## Current repository baseline

The existing Android codebase already contains useful foundations:

- Jetpack Compose Android client and Room-backed project/chat persistence.
- A shared task router and Architect → Executor prompt flow.
- Project file inspection and staged edit/create/restore proposals.
- GitHub Actions-based cloud build dispatch and artifact retrieval.

The current implementation is **an initial autonomous Code foundation, not yet a fully autonomous coding agent**:

- In Code sessions, ordinary reversible text-file edits, file creation, and backup restoration are automatically applied through the existing guarded write path. Regular chat still requires manual approval.
- Applied changes retain path validation, active-project scoping, optimistic conflict checks, timestamped backups, and atomic replacement. The selected SAF mirror is synchronized only after checking the expected prior contents.
- The model does not have a general-purpose terminal.
- There is no durable remote agent coordinator or isolated general-purpose runner.
- Git operations are incomplete.
- The current model runtime is local LiteRT-LM; SINGULARITY's external model-provider integration remains a separate integration task.

Do not remove existing approval, backup, or path-safety checks until their autonomous replacements are implemented and covered by tests. Do not claim cloud terminal, autonomous edits, or durable background execution until those features exist and have been verified.

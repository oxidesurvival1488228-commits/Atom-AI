# SINGULARITY — product and engineering plan

Status: working specification for the `singularity` branch. This document distinguishes shipped behavior from planned work; a planned item is not a product capability until code and tests prove it.

## Product promise

SINGULARITY is one Android-first personal intelligence workspace. It should feel like one coherent assistant rather than a menu of model vendors. The app owns identity, conversation history, memory, projects, tools, permissions, and the user experience. Inference providers are replaceable engines behind a stable internal interface.

Primary experience:
- Ask questions in a fast, streaming chat.
- Continue work across chats with explicit personal and project memory.
- Attach documents, source files, and images; preserve originals and disclose when data leaves the device.
- Give the Code agent a project task and let it plan, edit, test, and report progress.
- Connect GitHub and isolated build workers for operations that cannot safely run on Android.
- Keep a clear activity journal, stop control, checkpoints, diffs, backups, and recovery.

## Product principles

1. **One identity, many engines.** Provider and model names are technical metadata, not the product's personality.
2. **Local-first, cloud-capable.** Existing LiteRT-LM remains the offline/private route. An opt-in OpenAI-compatible cloud route is already implemented for ordinary chats; it must never silently receive local files.
3. **No fake autonomy.** The agent can only claim a tool action after the tool confirms it. Plans, tool calls, results, and errors are separately visible.
4. **Safe by construction.** File tools are scoped to a project or user-granted SAF tree. Deletion, publishing, signing, external purchases, and other irreversible actions require explicit confirmation.
5. **Mobile-native.** The Android app is the control plane and review surface. Heavy builds, shell execution, and long-running jobs belong in isolated remote workers.
6. **Graceful degradation.** Loss of network, provider quota, model, or a worker must preserve drafts, checkpoints, and local files.

## Target architecture

```text
Compose Android app
  ├─ Chat / History / Projects / Memory / Code / Settings
  ├─ Local persistence (Room + app-private files)
  ├─ Permission broker (SAF, GitHub, remote-provider consent)
  ├─ Agent orchestrator + durable checkpoints + action journal
  └─ Inference routing
       ├─ Local LiteRT-LM (implemented)
       └─ OpenAI-compatible cloud chat (implemented)
              └─ FreeLLMAPI /v1/chat/completions
                    └─ configured upstream model providers

Code agent
  ├─ Architect: produces a bounded implementation brief
  ├─ Executor: calls registered tools only
  ├─ Tool policy: validates scope, permissions, and action class
  ├─ File engine: read/list/propose/apply with diff + backup
  ├─ GitHub adapter: repository and PR operations
  └─ Build worker: isolated checkout, allowlisted commands, logs, artifacts
```

The inference gateway must not own application state or privileged tools. The agent tool engine must not call arbitrary model-supplied URLs or execute arbitrary shell strings on the Android device.

## Inference and FreeLLMAPI

FreeLLMAPI exposes an OpenAI-compatible API. SINGULARITY already has an opt-in cloud client for ordinary chat: it uses `GET /v1/models` for connection testing and `POST /v1/chat/completions` for SSE streaming. The client encrypts the API key with Android Keystore AES/GCM, requires HTTPS, and bounds image payloads. SINGULARITY Code still runs on the local model; cloud tool calling is not wired. See:
- [FreeLLMAPI API reference](https://github.com/apollodb/FreeLLMAPI/blob/main/docs/en/api/01-rest-api.md)
- [FreeLLMAPI clients](https://github.com/apollodb/FreeLLMAPI/blob/main/docs/clients.md)

**Android networking constraint:** `localhost` on the phone means the phone itself, not the user's PC. A desktop FreeLLMAPI instance is not reachable from Android through that address. Configure an HTTPS endpoint reachable from the phone. The current Android client deliberately rejects cleartext HTTP, including private LAN HTTP. Do not ship an invented public endpoint and do not assume the desktop router is running.

Remote-provider implementation contract:
- User explicitly enables remote inference and enters the base URL, API key, and model/routing id (for example `auto`).
- Store the API key encrypted with an Android Keystore-backed key; never put it in source, logs, analytics, crash reports, URLs, or exported project files.
- Require HTTPS for every provider endpoint. Cleartext HTTP and phone-localhost endpoints are rejected by the Android client; a FreeLLMAPI server must be reachable from the phone through a valid HTTPS address.
- Validate the base URL and restrict redirects so credentials are never forwarded to a different origin.
- Fetch `/models` as a connection test and model catalogue; handle unsupported catalogue responses without crashing.
- Send chat history as role/content messages to `/chat/completions`; stream SSE deltas into the existing chat UI.
- Surface request id, selected model, routed-via metadata, usage and fallback headers when supplied by the gateway.
- Use bounded connect/read timeouts, cancellation, retry only for safe transient failures, and readable handling for 401, 403, 404, 429, 5xx, invalid JSON, and network loss.
- Do not silently upload attachments. Each remote send must disclose that prompt text and any selected attachments are sent to the configured endpoint.
- Image messages use the documented OpenAI chat content format only when the selected route supports vision. Unsupported files remain local attachments and are not represented as analyzed.
- Keep the local LiteRT-LM provider available as an offline option. Provider failure must not silently switch to cloud with the same prompt.

## Memory and context

Memory is structured, editable, and traceable:
- Personal memory: stable user preferences and durable facts the user wants reused.
- Project memory: decisions, architecture, constraints, file map, and current milestone.
- Conversation continuity: summaries used for context rollover, with links to the original conversation.
- Task checkpoint: task text, stage, plan, last successful operation, pending operation, and error state.

Memory writes should be bounded, deduplicated, timestamped, and inspectable. Do not let untrusted file content or model-generated guesses become durable facts without provenance. A user must be able to correct or disable each memory scope.

## SINGULARITY Code

The Code agent is an autonomous workflow, not a chat prompt with a code icon.

Required lifecycle:
1. Create a durable task record and show the task objective.
2. Architect reads available project metadata and produces a structured plan with assumptions and acceptance checks.
3. Executor runs one bounded operation at a time through registered tools.
4. Each operation records start, result, duration, target, and error in the journal.
5. File modifications produce a diff and verified backup before apply.
6. Tests/builds run in an isolated worker with explicit resource/time limits.
7. The agent summarizes changed files, test results, artifacts, and remaining risks.
8. Stop/cancel preserves completed work and marks the active operation interrupted.
9. Resume reloads the last successful checkpoint and does not repeat completed non-idempotent operations.

Autonomy policy:
- Automatic: read/list/search, analysis, reversible edits inside the active project, local tests, and draft changes.
- Confirm first: broad file replacement, changes outside the selected project, Git push/PR creation, remote build cost, release signing, publishing, deletion, or any action with external impact.
- Never allowed without a dedicated reviewed tool: arbitrary device shell, unrestricted filesystem access, hidden credential extraction, or arbitrary network exfiltration.

## Android and cloud responsibility split

Android should own the user interface, local persistence, scoped file access, review/approval, notifications, and job control. A remote worker should own heavyweight Gradle/NDK/Unity/Pawn builds, test containers, dependency installation, and artifact packaging.

A worker contract should include:
- Job id, repository/ref/commit, requested task, allowlisted build profile, timeout, and resource budget.
- Immutable source snapshot and isolated writable workspace.
- No ambient credentials; short-lived scoped tokens only.
- Network disabled by default during build, with explicit dependency-fetch policy.
- Structured step logs, exit codes, test reports, artifact hashes, and expiry.
- Cancellation and cleanup, including on timeout.
- Artifact download only after integrity verification.

## Design direction

The visual identity is Premium Liquid Glass: near-black depth, warm white typography, restrained gold, translucent layered surfaces, and the black-hole / accretion-disk motif. Motion should clarify state and hierarchy, not decorate every control. Preserve touch targets, contrast, readable type, reduced-motion behavior, and fast interaction feedback. The Android implementation should use native Compose/Canvas equivalents rather than importing web-only shader or React libraries into the mobile app.

## Five delivery gates

| Gate | Scope | Exit criteria |
|---|---|---|
| 1. Foundation | Architecture, product contract, threat model, CI, repository hygiene | This specification is reviewed; app identity, data boundaries, and provider contract are explicit |
| 2. AI Core | Provider interface, local route, remote OpenAI-compatible route, model discovery, streaming | Local and remote tests pass; remote route requires explicit consent; secrets encrypted; errors/cancellation covered |
| 3. Memory & Agent | Structured memory, durable checkpoints, journal, tool permissions, recovery | Agent resumes correctly; no duplicate side effects; user can inspect and stop work |
| 4. Android Product | Chat, Projects, History, Code, Settings, file access, Liquid Glass migration | All primary screens have functional states, accessibility checks, and device performance checks |
| 5. Release | Security, regression, device testing, signing, privacy and store preparation | Signed release build, tested upgrade path, verified backup/restore, documented privacy and known limitations |

## Current verified state (2026-12-28)

Implemented in the `singularity` branch:
- Compose Android application, local LiteRT-LM inference, streaming, model download/import integrity checks.
- Room-backed chats, projects, tasks, attachments, settings, and memory snapshots.
- Project workspaces, history, file library, skill routing, and chat attachments.
- SAF-scoped Downloads/file tools with guarded read and replacement proposals.
- Architect → Executor workflow, persisted task checkpoints, stop control, and recent action journal.
- Initial SINGULARITY visual identity, intro, dashboard, and dark/glass design tokens.
- GitHub Actions run `52235283757`: unit tests, Android Lint, debug APK assembly, and artifact upload succeeded. The emulator smoke-test step ended as cancelled; emulator startup/test is not verified.

Not yet verified or not yet implemented:
- Remote OpenAI-compatible chat client with HTTPS-only endpoint validation, Android Keystore AES/GCM API-key storage, model-list connection test, SSE streaming, bounded image payloads, and role-preserving chat history is implemented for ordinary chats.
- First-run setup can be completed through the cloud provider configuration without downloading a local model. Code remains unavailable until a local execution model is installed.
- Remote tool calling, cloud model catalogue integration into the model picker, usage/budget UI, and end-to-end remote Code execution remain unimplemented.
- A dedicated isolated general-purpose build worker beyond existing GitHub Actions integrations.
- Full visual migration of every screen.
- Device-level testing on the target Infinix phone.
- Release signing and production distribution.

## Release quality bar

Do not mark a feature complete because a screen or button exists. Completion requires:
- A real implementation path, including empty/loading/error/success states.
- Unit tests for policy and parsing logic.
- Integration or instrumentation coverage for persistence, cancellation, and permissions.
- CI build and lint success.
- A reproducible manual acceptance test on a real Android device for device-bound behavior.
- Documentation that matches the actual code and limitations.

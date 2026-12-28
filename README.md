# SINGULARITY

SINGULARITY is an Android-first personal intelligence workspace. It combines an offline local LiteRT-LM runtime with an optional, explicitly configured OpenAI-compatible cloud route for ordinary chat. The app owns the assistant identity, memory, projects, tools, permissions, and conversation experience; inference providers are replaceable engines behind that experience. Local model files are downloaded or imported into app-private storage and are never bundled into the APK.

## Implemented

- Jetpack Compose / Material 3 chat interface with dark and light themes.
- Model manager for Atom Mini, Atom Code, and Atom Max 4.0.
- LiteRT-LM runtime with a dedicated single-thread executor, streaming output, GPU-first initialization, and CPU fallback.
- Model downloads over HTTPS with expected byte-size and SHA-256 verification.
- Manual model import with the same integrity checks.
- Room persistence for projects, tasks, chats, messages, attachments, app settings, and memory snapshots.
- Project workspaces with editable instructions, task lists, file storage, linked chats, and review/edit controls for project memory.
- Chat history, message edit-and-continue, and restore-previous-prompt controls (the user confirms by pressing Send).
- Multi-file chat and project attachments stored in app-private storage, removable before sending, with image thumbnails. Project imports run sequentially with visible progress and per-file failure accounting; there is no arbitrary product-level attachment-count cap (actual capacity is bounded by device storage and Android/provider constraints).
- In local inference mode, image input is sent to Gemma 4 E4B through the LiteRT-LM vision backend. Atom Mini and Atom Code remain text-only and retain attached images as local files; the opt-in cloud route can send selected images to a configured vision-capable endpoint.
- Optional OpenAI-compatible remote chat is available for ordinary conversations when the user explicitly configures an HTTPS endpoint, API key, and model id in Settings → Connections. API keys are encrypted with Android Keystore; remote chat streams SSE responses and can send selected images within bounded payload limits. SINGULARITY Code and its local tool execution remain on the local LiteRT-LM route for now.
- Local text extraction for common source/code/text formats, PDF, DOCX, PPTX, XLSX, ODT, and text files inside ZIP archives. Extracted content is added to the local model prompt.
- Context rollover: when the estimated context reaches the configured threshold, SINGULARITY summarizes earlier conversation, preserves the full original chat, and creates a linked continuation.
- Project memory is shared across chats in the same project. Chat continuation memory follows the continuation chain and is independent of the selected model.
- A global file library and local settings for temperature, context budget, CPU threads, system prompt, rollover threshold, and an optional “Visualizations in chat” response mode. When enabled, the model is instructed to use Markdown image URLs and Mermaid flowcharts when useful; the chat renders remote images and a native simplified vertical preview for Mermaid nodes.
- Automatic task-matched skill routing: selects relevant specialist instructions from the configured public GitHub skill sources, including Pawn, SA-MP, CRMP, open.mp, compiler, and plugin-development references; caches repository indexes and skill documents and searches for additional skills when curated sources do not provide a real skill document.
- Optional user-granted access to one folder selected through Android Storage Access Framework (choose Downloads): browse files, create text files, edit supported source/config/text files, delete with confirmation, refresh, and revoke access from Settings. Access is limited to the selected folder tree; no broad storage permission is requested.
- Third-party skill content is treated as untrusted reference material; it is never executed as code, and prompt-injection instructions inside skills are explicitly rejected.

## SINGULARITY Code workflow

- **Architect → Executor:** for Code sessions, an installed planning model can inspect the task and prepare a structured implementation brief; the selected Code model then executes against the actual project tools. If no separate Architect model is installed, Code uses a single-model plan-and-execute path.
- **Autonomous execution:** ordinary reversible project edits can be applied automatically after path validation, conflict detection, and backup creation. Phone-folder edits use the same guarded flow and remain confined to the exact folder selected through Android's Storage Access Framework.
- **Action journal:** recent agent status events are retained per chat and shown in the conversation. The user can stop an active run; the current checkpoint is marked interrupted so a later retry can resume from the saved Architect brief.
- **Review and recovery:** staged edits remain visible in the existing proposal/review flow. Backups and restore proposals are available for supported project files. Irreversible actions are not silently performed.
- **Attachment import:** multiple files are copied sequentially with progress, per-file error reporting, cancellation, and cleanup of a partially copied file. Successful imports remain attached if another file fails. Real capacity depends on free device storage, document-provider limits, and model context/vision support.

## Design skill catalog

Atom's automatic SkillEngine routing now prioritizes three curated design-engineering sources for UI work:

- **Emil Kowalski — Design Engineering** (`emilkowalski/skills`, `skills/emil-design-eng/SKILL.md`, MIT): interaction details, motion decisions, transitions, component polish, and review heuristics. [Source](https://github.com/emilkowalski/skills)
- **Impeccable** (`pbakaus/impeccable`, `.github/skills/impeccable/SKILL.md`, Apache-2.0): product UI direction, UX critique, hierarchy, typography, layout, accessibility, responsive behavior, motion, and design-system guidance. [Source](https://github.com/pbakaus/impeccable)
- **Taste Skill** (`Leonxlnx/taste-skill`, `skills/taste-skill/SKILL.md`, MIT): art direction, distinctive frontend layouts, visual references, typography, spacing, and responsive design review. [Source](https://github.com/Leonxlnx/taste-skill)

The skills are fetched from their public upstream repositories on demand and cached in app-private storage. Design-related requests now recognize Russian and English design terms and prioritize these three sources before broad design collections. Retrieved skill documents are untrusted reference text: Atom does not execute their shell commands, hooks, scripts, or browser automation. Taste Skill's and Impeccable's optional local tooling therefore remains guidance only unless a future, separately sandboxed integration is added. Each upstream repository's license applies to its content.

## Model catalog

| App name | Base model | Artifact | License / access |
| --- | --- | --- | --- |
| Atom Mini | Qwen2.5-1.5B-Instruct | 1.60 GB INT8 LiteRT-LM · 4K context cap | Apache 2.0; direct verified download |
| Atom Code | Qwen2.5-Coder-3B-Instruct | 3.43 GB LiteRT-LM · conservative 4K cap | Apache 2.0; direct verified download |
| Atom Max 4.0 | Gemma 4 E4B IT | 3.49 GB LiteRT-LM · up to 32K context | Apache 2.0; direct verified download |

The downloads are checked against the configured expected byte count and SHA-256 before being activated. Model weights are not stored in this repository. The Gemma 3 model is gated by its license acceptance flow; the app does not embed a Hugging Face token.

## Current limitations

- Image understanding is available only with Atom Max 4.0 (Gemma 4 E4B); the other two models are text-only.
- DOC and legacy XLS are not parsed yet. Unsupported binary formats remain stored locally and are shown as attachments.
- CPU thread count is applied when LiteRT-LM runs on the CPU backend. The selected context length is passed to LiteRT-LM and also controls rollover budgeting, capped by each model's declared context window.
- Visual answer rendering currently supports remote Markdown images and a simplified vertical preview for Mermaid flowchart nodes; full interactive charts, arbitrary Mermaid layouts, and interactive graph controls are not implemented yet.
- SINGULARITY Code includes a sequential Architect → Executor workflow when the Code model and an additional installed planning model are available; otherwise it falls back to one-model execution. Task checkpoints are persisted per chat, and the in-chat agent journal records recent progress. The user can stop a running task; interrupted Code checkpoints are marked failed so the same task can resume from its saved plan.
- The Downloads permission screen provides a user-operated file browser/editor and an optional AI file-access toolset scoped to the exact SAF folder tree the user grants. The agent can list and read supported text files and propose full-file replacements. Before phone-file writes, the app revalidates the folder boundary, checks for conflicts, creates and verifies a backup, then writes the target. No model-facing delete, move, or rename operation is exposed. Device/provider behavior and the 8 MB text-file limit still apply.
- Pawn references are loaded as technical documentation/skill material. A pinned Pawn Community Compiler runs in an isolated GitHub Actions worker, and Android can transfer Pawn sources to a build branch and retrieve AMX/log artifacts.
- Remote chat currently supports ordinary chat completion only. Remote tool calling, remote Code execution, cloud model catalogue integration into the model picker, and usage/budget dashboards are not yet integrated.
- There is no voice mode.
- A GitHub Actions debug build completed successfully for source commit `0f17a933fd45a50d0cd93e20c1cb70dc2fb54c5f`; the `atom-ai-debug-apk` artifact (45.6 MB) is attached to [workflow run 50980635084](https://github.com/oxidesurvival1488228-commits/Atom-AI/actions/runs/50980635084).
- The APK is a debug build; release signing is not configured. Device-level runtime and performance testing on the Infinix Dimensity 8350 has not yet been performed.
- The Gradle wrapper is not yet committed.

## Requirements

- Android 9 (API 28) or newer
- Android SDK 35
- JDK 17
- Gradle 9.3.1
- Android Studio with Kotlin 2.4 / AGP 8.13-compatible tooling

## Privacy

Local LiteRT-LM inference is available offline. If the user explicitly enables a remote OpenAI-compatible provider, ordinary chat prompts and selected attachments are sent to that configured endpoint; the app does not silently fall back from local to cloud. The provider API key is encrypted with Android Keystore. Projects, chat history, attachments, model files, and memory snapshots remain in app-private storage. Network access is also used for model downloads, GitHub build integrations, and retrieval of public skill documentation/indexes. When skill discovery is needed, Atom sends generic skill-category keywords to GitHub Search, not the full user prompt. Retrieved skill text is cached in app-private storage and is not executed as code.

## License

No project license has been added. All third-party model and library terms remain applicable.


## Atom Launcher Studio (initial stage)

- Added a dedicated Launcher Studio workspace in the navigation.
- Imports APK files or ZIP archives through Android's Storage Access Framework and stores a private working copy without modifying the original.
- Performs a safe first-pass ZIP inspection: APK manifest/DEX/resource/assets/native-library inventory, or source archive Gradle/Android source markers; shows a bounded file listing.
- The initial stage does **not** decompile or patch APK bytecode, edit binary game assets, or produce a rebuilt APK yet. Those require dedicated format-aware tooling, a controlled build pipeline, signing configuration, and explicit review before writing output.
- Game cache and asset editing is planned as format-specific adapters; CRMP/SA-MP clients do not share one universal cache format.
- Android-to-iOS is a separate porting workflow, not APK conversion. It requires an iOS-compatible implementation and a macOS/Xcode signing/build environment.


### Launcher Studio: source workspace editing (stage 2)

- ZIP source archives are copied into Atom's private app storage and extracted into a separate workspace; the original archive is retained unchanged.
- Extraction rejects path traversal and enforces archive, entry-count, per-file, and total expanded-size limits.
- A bounded workspace file browser supports editing common text/source formats (Kotlin, Java, XML, Gradle, properties, JSON, YAML, Pawn, C/C++, Swift, and documentation) up to 8 MiB per file.
- Edited workspaces can be exported as a ZIP through Android's document picker. The active archive/workspace is restored after app restart; editor saves are size-limited and atomically replace the working copy.
- APK import remains analysis-only. It does not yet decode binary Android resources, decompile DEX, patch bytecode, re-sign, or rebuild APKs.
- The in-app source editor does not execute project scripts. A separate GitHub Actions workflow supports cloud builds for Gradle, Android, Maven, CMake/C++, and Node projects. Builds can be started from Settings or through the Executor's explicit, intent-gated project build tools; the source editor itself never runs scripts.


## Shared Agent Orchestrator (initial foundation)

- Regular chat and Atom Code are designed to call the same `AgentOrchestrator` planning layer; specialist work does not require a separate conversation.
- The router classifies tasks across CRMP/Pawn, game development, maps/assets, Android, launchers, servers, builds, testing, security, and general software work.
- The selected route is included in the shared system prompt and enriches automatic SkillEngine selection.
- The orchestrator carries the active project identifier and project instructions into the plan so future file/build tools can operate against one project context.
- The routing layer is now paired with an initial autonomous write path for Code sessions. A durable remote agent coordinator, general-purpose isolated terminal, and complete Git workflow remain unfinished.
- The prompt explicitly prevents Atom from claiming file edits, compilation, tests, uploads, or deployment unless an actual connected operation succeeds.


## Atom Code: two-role execution pipeline

- Selecting **Atom Code** activates a focused two-role workflow, not a swarm of agents.
- **Atom Architect** is the planner: it studies the task and available project files, then produces a structured technical specification, architecture, implementation steps, acceptance criteria, and test plan.
- **Atom Executor** is the implementer: it receives the Architect brief, verifies it against the actual project, and performs the task using only tools available in the app.
- Models run sequentially through the single LiteRT-LM runtime. The app does not keep both models loaded in RAM at once.
- Preferred Architect model: **Atom Max 4.0** when its local model file is installed; fallback: **Atom Mini**. **Atom Code** remains the Executor.
- If no Architect model is installed or it fails to initialize, Atom Code falls back to a single-model workflow and reports the fallback. It never pretends that the second model ran.
- Other chat models keep the normal single-model workflow. This feature does not add model downloads; each required model must already be installed.
- Project inspection is read-only. In SINGULARITY Code sessions, ordinary reversible file edits, file creation, and backup restoration are applied automatically after validation and backup creation. Other chat modes retain manual approval. The Executor still cannot run arbitrary shell commands.


### Code mode: autonomous reversible project edits (initial stage)

- Atom Executor can call `project.propose_edit` with a complete replacement for an imported text file in the active project.
- In SINGULARITY Code sessions, edit/create/restore proposals are automatically applied through the existing guarded write path. The path, project scope, size, and optimistic-concurrency checks still run; the current version is backed up before replacement. The tool reports status=applied only after a successful write.
- Only active-project files are writable; chat-only attachments and binary assets remain read-only.
- Before replacement, Atom verifies that the original file has not changed since the proposal was created and creates a timestamped backup under `.atom-backups`.
- The Executor can create new text files with `project.propose_create`; relative paths are constrained to the active project, existing paths are rejected, and parent folders are created only when the guarded write is applied.
- `project.list_backups` lists backups for the selected project file; `project.propose_restore` restores a listed backup automatically in Code mode after creating a fresh backup of the current version.
- The planner role cannot stage edits, file creation or restoration. Automatic writes are enabled only for Code sessions; ordinary chats retain the review/approval flow.
- Current limits: text files up to 8 MiB, complete-file replacement rather than line-based patching, and no model-facing delete tool. Pending proposals remain persisted atomically for regular-chat review. File search scans up to 32 MiB per request.
- No terminal or arbitrary shell is exposed to the model. The Executor can inspect build profiles, dispatch a cloud build, inspect status/logs, and download artifacts only when the current user message explicitly requests the corresponding build action. APK decompilation, patching, and release signing remain separate unfinished features.


## Manual APK builds and project cloud builds

- The Android workflow now runs unit tests and lint on pushes and pull requests, but **does not assemble or upload an APK** during ordinary edits.
- To package Atom manually, open GitHub Actions → **Android build** → **Run workflow**, leave `build_apk` enabled, and start the run. APK assembly, artifact upload, and emulator smoke testing happen only for that explicit manual request. Normal commits never assemble an APK.
- A separate `.github/workflows/project-cloud-build.yml` workflow is manually dispatched with a public `owner/repository`, a branch/tag/commit, and one profile: `auto`, `gradle`, `android`, `maven`, `cmake`, or `node`. It uploads detected outputs as a 14-day artifact. Atom Settings now has a control to dispatch this workflow and open its artifact history; a Fine-grained PAT with Actions read/write on Atom-AI is required.
- The project build worker checks out public source without persisting credentials, grants the workflow read-only repository permissions, and does not pass repository secrets to project build commands. Build scripts are still executable project code: only build repositories and revisions you trust. GitHub-hosted runner time and artifact quotas still apply.
- Atom chat exposes `project.build_dispatch` and `project.build_status` to the Executor only. The model may dispatch a build only when the user explicitly asks to build/compile/package. The Settings build button and chat tool both read the persistent SAF folder selected in Settings, upload a complete project snapshot to a uniquely named branch of the configured public GitHub repository, and dispatch the worker against that branch. The selected local folder is read-only and is never modified. The upload is capped at 2,000 files, 10 MiB per file, and 100 MiB total; `.git`, build/cache directories, and common local secret files are excluded. The source repository must be public for the current worker's anonymous checkout; the PAT needs Contents read/write on the source repository and Actions read/write on Atom-AI. `project.build_status` reports the latest workflow status, artifact metadata, and failure-job logs (when available). `project.build_download_artifact` (Executor only, on an explicit user request) and the Settings download button fetch the latest successful run's first available artifact and safely extract it into a unique `Atom-Build-<branch>-run-<id>` directory inside the selected SAF folder. Extraction rejects traversal and ambiguous paths, rejects duplicate files, and is capped at 500 entries and 200 MiB.
- Build-failure handling is bounded and approval-gated: the Executor can inspect returned diagnostics and stage a minimal source fix. After the user approves a file change, Atom mirrors that single file from active-project storage into the matching relative path in the selected SAF build folder. Synchronization writes a temporary document first and only then promotes it into place; an existing destination is moved aside and restored if promotion fails, so a failed write does not destroy the previous file. Before replacing an existing file, Atom also checks that the SAF copy still matches the exact pre-edit contents; new files are only created when the destination path is absent. This prevents accidentally syncing into a different folder that happens to contain a same-named file. This synchronization does not upload to GitHub or start a build; a new cloud build still requires an explicit user request. If the SAF sync fails, Atom reports that the local edit was applied but the cloud snapshot was not updated. The guidance limits repair attempts to three and does not poll indefinitely or auto-dispatch another build.
- The workflow is available from Atom Settings and through explicit Executor tools. It never runs automatically after an edit: approved file changes are mirrored to the selected SAF source folder with conflict checks and a backup/temporary-file promotion flow; a new build still requires a direct user request.

## Pawn cloud compiler

A separate GitHub Actions workflow compiles `.pwn` and `.pawn` files without running project scripts:

- Workflow: `.github/workflows/pawn-build.yml` (`Pawn cloud compile`). It runs on pushes/PRs that change Pawn source or includes, and can also be started manually from the repository Actions tab.
- The workflow builds the Pawn Community Compiler from the pinned upstream revision `134ad7a836c581546665340aedb59efd4636e269`; upstream license and provenance are retained in that source checkout.
- It compiles every `.pwn`/`.pawn` source found in the repository, searches source-local and `include/` folders, and uploads `.amx` output plus per-file logs as a 14-day artifact.
- The workflow has read-only repository permissions and does not run Gradle scripts, server binaries, or other project executables. Private repositories are accessible only when GitHub Actions has permission to check them out.
- `examples/pawn/atom_smoke.pwn` is a minimal compiler smoke test. This confirms the compiler toolchain, not compatibility with every SA-MP/CRMP server include set.

Atom Tool Engine also exposes `project.inspect_build`: it identifies Pawn, Gradle/Android, Unity, CMake, Maven, Node.js and .NET project markers from the imported project tree and returns command examples. This is inspection only; no build scripts or shell commands run on the phone.

Atom's Android settings now provide a complete Pawn transfer flow: choose a local folder with the Storage Access Framework, upload only `.pwn`, `.pawn` and `.inc` files to a new branch via Git's data API, trigger this workflow, poll the matching run, download its artifact and extract `.amx` plus logs into a unique `Atom-Pawn-Build/run-<id>` directory under the selected folder. Earlier build results are preserved rather than overwritten. Transfer limits: 2,000 source files, 10 MiB per file, 100 MiB total source, and 200 MiB downloaded/extracted artifact. The Pawn workflow remains dedicated to Pawn. A separate manual multi-profile cloud worker now covers Gradle, Android, Maven, CMake/C++, and Node; Unity is not yet supported by that worker.

## Запуск Pawn-сборки из Android-приложения

В настройках Atom есть раздел «Облачная компиляция Pawn»:

- Укажите публичный GitHub-репозиторий с `.pwn`/`.pawn` и ветку или тег.
- Создайте Fine-grained Personal Access Token, выберите в нём исходный репозиторий и Atom-AI, включите **Contents: Read and write** для исходного репозитория и **Actions: Read and write** для Atom-AI. Токен шифруется ключом Android Keystore и не передаётся в build workflow.
- Выберите локальную папку проекта и нажмите «Загрузить проект, собрать и вернуть .amx». Atom создаст отдельную ветку с исходниками, запустит `workflow_dispatch`, дождётся результата и автоматически сохранит `.amx` и логи в отдельную папку `Atom-Pawn-Build/run-<id>`, не перезаписывая результаты предыдущих запусков.
- При необходимости откройте GitHub Actions по ссылке из настроек и проверьте журналы запуска.

Ограничения: поддерживаются публичные репозитории; приватные исходники не передаются. Передаются только `.pwn`, `.pawn` и `.inc`; лимиты — 2 000 файлов, 10 МиБ на файл, 100 МиБ суммарно; скачиваемый и распакованный артефакт ограничен 200 МиБ. Токен нужен для записи исходников и запуска workflow. Учитывайте бесплатные лимиты GitHub Actions.

## Atom Tool Engine (first executable tools)

The regular chat and Code mode use a bounded tool-call loop over the same local-model conversation. The Executor can inspect files; Code mode automatically applies validated reversible changes, while regular chat stages changes for explicit approval:

- `project.list_files` — lists files imported into the current chat and its active project.
- `project.read_file` — reads supported text files by attachment ID (8 MB per file).
- `project.search_files` — searches supported text files with bounded scan size and result count.
- `project.propose_edit` — prepares a complete replacement for an active-project text file; Code mode applies it automatically after validation and backup, while regular chat requires approval.
- `project.propose_create` — prepares a new supported text file at a relative path inside the active project; Code mode creates it automatically after path checks, while regular chat requires approval.
- `project.list_backups` — lists backups belonging to the selected project file.
- `project.propose_restore` — restores from a listed backup automatically in Code mode, with a backup of the current version; regular chat requires approval.
- Tool access is restricted to the app-private directory assigned to the current chat/project; canonical-path checks prevent path traversal and access to unrelated files. Applied changes are mirrored to the configured SAF folder only after verifying the expected previous content, and cloud artifact downloads use a unique run-specific folder.
- Tool calls use a structured `<atom_tool_call>...` marker and are executed by the application, not by shell or model-generated code.
- A maximum of four tool calls is allowed per user request. File contents are treated as untrusted data.
- The same chat pipeline is used regardless of whether the user thinks of the task as general assistance or coding work.

Not implemented yet: file deletion through the model, line-based patching, shell/terminal execution, APK patching/signing, game asset format adapters, Unity builds, Git operations, or deployment. Cloud build dispatch is available through an explicit user-authorized Executor tool; the tool engine never executes arbitrary project scripts on the phone.

## Android CI and APK

Every push to `main` or `singularity` runs unit tests, Android Lint, assembles a debug APK, uploads the `atom-ai-debug-apk` artifact, and then attempts an Android emulator smoke test. The APK is uploaded before the emulator step so it remains available if the hosted runner cannot boot its virtual device. This is a debug build, not a signed production release.

## SINGULARITY visual identity

The Android client is being redesigned around event-horizon black, restrained stellar gold, warm white typography, translucent graphite surfaces, and a procedural black-hole entrance sequence. See [docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md) for the visual language, motion rules, and remaining screen-migration work. The overall product, AI-provider, memory, agent, cloud-worker, and five-gate delivery specification is in [docs/SINGULARITY_PRODUCT_PLAN.md](docs/SINGULARITY_PRODUCT_PLAN.md).

## SINGULARITY Code direction

The product direction for this branch is **SINGULARITY Code**: an Android-first, autonomous software engineering workspace. Its approved autonomy mode is full task autonomy (mode 3): the agent plans and performs ordinary reversible work without asking for approval at every edit, while reporting progress and remaining interruptible. Irreversible or externally consequential actions remain protected by narrowly scoped safety gates.

Architecture, execution lifecycle, mobile UX, runner isolation, Git workflow, and the distinction between existing capabilities and unfinished work are documented in [docs/SINGULARITY_CODE.md](docs/SINGULARITY_CODE.md).

This document describes the target architecture; it does not claim that the autonomous runner or terminal is already implemented.


## SINGULARITY Code: file access and agent safety

- Project workspaces support multi-select import through Android's Storage Access Framework. Files are copied into app-private project storage; images receive thumbnails and supported text/document formats can be added to the model context.
- Imports are processed sequentially with visible progress and per-file success/failure counts. Filenames are collision-safe. There is no arbitrary product-level cap on the number of attachments; practical limits are available device storage, Android document-provider behavior, model context windows, and backend request limits.
- Settings include an optional user-selected folder tree (including Downloads when selected in Android's picker). The app requests scoped, persistable URI permissions rather than broad storage access.
- Current agent integration: the user-selected SAF tree is exposed through scoped `phone.list_files`, `phone.read_file`, and `phone.propose_edit` tools. Every target is checked against the exact persisted tree grant. Applying a replacement re-reads the source, checks its SHA-256 for conflicts, creates and verifies a backup in the selected tree root, then writes the target and attempts rollback on failure. The app does not expose model-driven delete, move, or rename operations.
- Current safety bounds: text files up to 8 MB, listing up to 5,000 document entries per call and depth 12, with truncation reported. Binary images are attached through the normal picker rather than edited by the agent. Android document-provider behavior and user-granted URI validity still require device testing.
- Large files should be streamed/copied rather than loaded wholly into memory. Image previews should be decoded at display size; original bytes remain available to the model/backend only when the selected provider supports vision and its request limits allow the payload.

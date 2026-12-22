# Atom AI

Atom AI is an Android-first local assistant. Model inference is designed to run on the device with Google's LiteRT-LM Kotlin runtime. Model files are downloaded or imported into app-private storage and are never bundled into the APK.

## Implemented

- Jetpack Compose / Material 3 chat interface with dark and light themes.
- Model manager for Atom Mini, Atom Code, and Atom Max 4.0.
- LiteRT-LM runtime with a dedicated single-thread executor, streaming output, GPU-first initialization, and CPU fallback.
- Model downloads over HTTPS with expected byte-size and SHA-256 verification.
- Manual model import with the same integrity checks.
- Room persistence for projects, tasks, chats, messages, attachments, app settings, and memory snapshots.
- Project workspaces with editable instructions, task lists, file storage, linked chats, and review/edit controls for project memory.
- Chat history, message edit-and-continue, and restore-previous-prompt controls (the user confirms by pressing Send).
- Multi-file chat attachments stored in app-private storage, removable before sending, with image thumbnails.
- Image input is sent to Gemma 4 E4B through the LiteRT-LM vision backend. Atom Mini and Atom Code remain text-only and retain attached images as local files.
- Local text extraction for common source/code/text formats, PDF, DOCX, PPTX, XLSX, ODT, and text files inside ZIP archives. Extracted content is added to the local model prompt.
- Context rollover: when the estimated context reaches the configured threshold, Atom AI summarizes earlier conversation, preserves the full original chat, and creates a linked continuation.
- Project memory is shared across chats in the same project. Chat continuation memory follows the continuation chain and is independent of the selected model.
- A global file library and local settings for temperature, context budget, CPU threads, system prompt, and rollover threshold.

## Model catalog

| App name | Base model | Artifact | License / access |
| --- | --- | --- | --- |
| Atom Mini | Gemma 3 1B IT | 584 MB INT4 LiteRT-LM · 2K context cap | Gemma terms; accept Hugging Face conditions, download manually, then import |
| Atom Code | Qwen2.5-Coder-3B-Instruct | 3.43 GB LiteRT-LM · conservative 4K cap | Apache 2.0; direct verified download |
| Atom Max 4.0 | Gemma 4 E4B IT | 3.49 GB LiteRT-LM · up to 32K context | Apache 2.0; direct verified download |

The downloads are checked against the configured expected byte count and SHA-256 before being activated. Model weights are not stored in this repository. The Gemma 3 model is gated by its license acceptance flow; the app does not embed a Hugging Face token.

## Current limitations

- Image understanding is available only with Atom Max 4.0 (Gemma 4 E4B); the other two models are text-only.
- DOC and legacy XLS are not parsed yet. Unsupported binary formats remain stored locally and are shown as attachments.
- CPU thread count is stored in settings but is not yet passed into the LiteRT-LM backend. Context length currently controls rollover budgeting; the loaded model's own context support remains authoritative.
- There is no voice mode.
- A GitHub Actions debug build completed successfully for commit `27902a60c3c10b2f8a115a97f4747113813cfc40`; the `atom-ai-debug-apk` artifact is attached to [workflow run 50980172472](https://github.com/oxidesurvival1488228-commits/Atom-AI/actions/runs/50980172472).\n- The APK is a debug build; release signing is not configured. Device-level runtime and performance testing on the Infinix Dimensity 8350 has not yet been performed.
- The Gradle wrapper is not yet committed.

## Requirements

- Android 9 (API 28) or newer
- Android SDK 35
- JDK 17
- Gradle 9.3.1
- Android Studio with Kotlin 2.4 / AGP 8.13-compatible tooling

## Privacy

Inference runs locally. Projects, chat history, attachments, model files, and memory snapshots are stored in the app's private storage. Network access is used for user-initiated model downloads only. No cloud inference endpoint is configured.

## License

No project license has been added. All third-party model and library terms remain applicable.

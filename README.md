# Atom AI

Atom AI is an Android-first, offline AI assistant. The intended inference runtime is LiteRT-LM. Model files are planned to be downloaded to the app's private storage and will not be bundled into the APK.

## Current implementation

- Jetpack Compose and Material 3 chat shell with light/dark themes.
- Model catalog loaded from `app/src/main/assets/models.json`.
- Room persistence layer for projects, chats, messages, attachments, memory snapshots, and app settings.
- Project hub with project descriptions, editable project instructions, project-local file import, and linked chats.
- Project files are copied into app-private storage; the database stores their local paths and metadata.
- User messages in the basic chat shell are persisted locally.
- Context rollover coordinator creates a linked continuation only after a non-empty summary is returned. The original transcript is retained. The coordinator is not yet connected to model inference.

## Planned model catalog

| App name | Base model | Role |
| --- | --- | --- |
| Atom Mini | Gemma 3 1B | Lightweight assistant |
| Atom Code | Qwen2.5-Coder-3B-Instruct | Coding assistant |
| Atom Max 4.0 | Gemma 4 E4B | General-purpose flagship |

Exact LiteRT-LM artifacts, download locations, compatibility, and checksums must be verified before downloads are enabled. No model weights are stored in this repository.

## Next implementation stages

1. Complete project navigation, global file library, and persistent chat history.
2. Add message editing, regeneration, and multi-file chat attachments.
3. Connect the local LiteRT-LM runtime and real generation status.
4. Connect automatic memory summarization and safe context rollover to inference.
5. Add settings UI, model downloads, and device-aware context/thread defaults.
6. Add build tooling and verify the project with an Android build.

## Requirements

- Android Studio with Android SDK 35
- Android 9 (API 28) or newer
- JDK 17

The Gradle wrapper and build verification have not yet been added.

## Privacy

The intended inference path is on-device. Project files and the Room database are stored in the app's private storage. The current scaffold does not make network requests or perform model inference.

## License

No license has been added. All rights remain with their respective owners.

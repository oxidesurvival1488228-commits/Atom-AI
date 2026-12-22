# Atom AI

Atom AI is an Android-first, offline AI assistant. The intended inference runtime is LiteRT-LM. Model files will be downloaded to the app's private storage and will not be bundled into the APK.

## Stage 1: application skeleton

- Jetpack Compose and Material 3 interface
- Light/dark appearance switch
- Model selector populated from `app/src/main/assets/models.json`
- Basic chat UI shell; inference is not connected yet

## Planned model catalog

| App name | Base model | Role |
| --- | --- | --- |
| Atom Mini | Gemma 3 1B | Lightweight assistant |
| Atom Code | Qwen2.5-Coder-3B-Instruct | Coding assistant |
| Atom Max 4.0 | Gemma 4 E4B | General-purpose flagship |

Exact LiteRT-LM artifacts, download locations, compatibility, and checksums must be verified before downloads are enabled. No model weights are stored in this repository.

## Requirements

- Android Studio with Android SDK 35
- Android 9 (API 28) or newer
- JDK 17

The Gradle wrapper and build verification will be added in the build-tooling pass.

## Privacy

This initial UI scaffold makes no network requests and does not perform model inference. The intended inference path is on-device.

## License

No license has been added. All rights remain with their respective owners.

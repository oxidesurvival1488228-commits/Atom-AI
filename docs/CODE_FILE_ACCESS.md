# SINGULARITY Code — file access contract

## Product requirement

SINGULARITY Code must let the user attach many files and images to a coding task and optionally grant access to a folder on the Android device, especially Download/Downloads. Do not impose an arbitrary small count limit. The practical ceiling is storage capacity, Android document-provider behavior, model context, upload transport, and backend/provider payload limits. Surface those constraints clearly rather than inventing a fixed attachment quota.

## Existing foundation

- Project workspaces use Android Storage Access Framework multi-select (OpenMultipleDocuments).
- Selected project files are copied to app-private storage and persisted as project attachments.
- Image attachments have thumbnail previews; the model runtime supports vision only on compatible model routes.
- Settings provide a folder-tree picker (OpenDocumentTree) and persist the scoped URI permission. The user can browse, edit supported text files, create files, and revoke access.
- Project and chat attachment imports run sequentially with visible progress, per-file result accounting, cancellation, and cleanup of a partially copied file. Successful items remain attached if another item fails. Destination filenames use unique IDs to avoid collisions.

## Required Code experience

1. Attach files — multi-select documents and images from the system picker; support repeated attachment batches; show type, size, thumbnail, and import state.
2. Attach a folder — allow the user to select a project folder or Downloads tree; show exactly which root has been granted.
3. Persistent scoped access — call takePersistableUriPermission for the granted flags; restore URI permissions on restart; handle revoked/missing providers without crashing.
4. Agent file tools — current SAF agent tools provide recursive text-file listing, chunked reads, and full-file replacement proposals inside the explicitly granted tree. Listing is bounded to 5,000 document entries and depth 12 per call, and reports truncation. A text file is capped at 8 MB; reads currently snapshot the bounded file before slicing the requested character range, so this is not an unlimited streaming reader. Images are attached through the normal multi-document/image picker and are not listed or edited by the phone text-file tools. File deletion, move, rename, and arbitrary binary mutation are intentionally not exposed to the model.
5. Review before write — show target file, unified diff, and backup policy. Reversible edits may be applied under the user's configured autonomy mode; destructive operations (delete, overwrite large sets, move/rename trees) require explicit confirmation.
6. Audit and cancellation — append operation journal entries with timestamps, target URI, action, result, and error; expose stop/cancel; never report success before the provider confirms the write.
7. Large payload handling — keep file operations on Dispatchers.IO; enforce the current 8 MB phone-text-file bound; avoid claiming unbounded streaming; chunk text extraction; generate image thumbnails at display resolution; preserve original content for supported vision routes.
8. Limits and transparency — no hard-coded low file-count cap. Display storage/provider/API limits when known; report unsupported formats and partial imports individually.

## Security boundaries

- Prefer SAF scoped permissions. Do not request broad MANAGE_EXTERNAL_STORAGE access for this workflow.
- A folder grant is not permission to access unrelated folders. Enforce canonical document-tree boundaries for every tool operation.
- Treat imported files as untrusted data and never execute their contents automatically.
- Keep cloud uploads explicit and disclose which files are sent to which provider. Local-only processing must remain local.
- Keep the original file safe when applying edits; use temp-write/verify/replace where the provider supports it, otherwise create a sibling backup before mutation.

## Current implementation boundary

The Code agent now has SAF-scoped phone tools for listing supported text files, reading them in chunks, and proposing full-file replacements. Every target URI is checked against the exact persisted tree grant. Applying a replacement re-reads the source and checks its SHA-256 to detect conflicts, creates a timestamped backup in the selected tree root, then writes the target; a failed write attempts rollback. Autonomous mode may apply this reversible operation under its configured policy; review mode keeps the proposal pending. The implementation is committed. On the current source baseline, unit tests, Android Lint, and debug APK assembly completed successfully in GitHub Actions run 52235283757; the emulator smoke-test step ended as cancelled in run 52235283757; a later run exposed one incorrect instrumentation-test precondition in project continuity cleanup. That test setup has been corrected, and a fresh CI run is queued/in progress. Emulator verification is not yet complete. Device-level validation with Android document providers remains required. The listing limit is 5,000 entries per call and depth 12; this is a safety bound, not an unlimited filesystem crawl.

## Acceptance checks

- Import a mixed selection of at least 100 small files and several images; all successful items appear in the project library, with individual failures reported.
- Import repeated batches without filename collisions or silent overwrites.
- Grant Downloads access, restart the app, and verify the grant is still usable.
- Revoke access in Settings/Android and verify graceful recovery.
- Read a selected source file through the agent, propose a replacement, review the diff, apply it, verify exact saved bytes, and confirm a timestamped backup appears in the selected tree root.
- Attempt to address a sibling folder outside the granted tree; operation must be rejected.
- Cancel a long import or agent task and verify no false success is recorded.
- Exercise a file larger than available memory budget; processing must stream or return a clear size/provider error rather than crash.
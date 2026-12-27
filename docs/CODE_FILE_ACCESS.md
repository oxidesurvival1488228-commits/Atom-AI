# SINGULARITY Code — file access contract

## Product requirement

SINGULARITY Code must let the user attach many files and images to a coding task and optionally grant access to a folder on the Android device, especially Download/Downloads. Do not impose an arbitrary small count limit. The practical ceiling is storage capacity, Android document-provider behavior, model context, upload transport, and backend/provider payload limits. Surface those constraints clearly rather than inventing a fixed attachment quota.

## Existing foundation

- Project workspaces use Android Storage Access Framework multi-select (OpenMultipleDocuments).
- Selected project files are copied to app-private storage and persisted as project attachments.
- Image attachments have thumbnail previews; the model runtime supports vision only on compatible model routes.
- Settings provide a folder-tree picker (OpenDocumentTree) and persist the scoped URI permission. The user can browse, edit supported text files, create files, and revoke access.
- Project import now runs sequentially with progress and per-file result accounting. Destination filenames use unique IDs to avoid collisions.

## Required Code experience

1. Attach files — multi-select documents and images from the system picker; support repeated attachment batches; show type, size, thumbnail, and import state.
2. Attach a folder — allow the user to select a project folder or Downloads tree; show exactly which root has been granted.
3. Persistent scoped access — call takePersistableUriPermission for the granted flags; restore URI permissions on restart; handle revoked/missing providers without crashing.
4. Agent file tools — provide recursive list, chunked read, and proposed text patch over explicitly granted roots only. Resolve tree/document IDs with DocumentsContract; never treat a display path as an authorization boundary. File deletion, move, and rename remain unavailable to the model.
5. Review before write — show target file, unified diff, and backup policy. Reversible edits may be applied under the user's configured autonomy mode; destructive operations (delete, overwrite large sets, move/rename trees) require explicit confirmation.
6. Audit and cancellation — append operation journal entries with timestamps, target URI, action, result, and error; expose stop/cancel; never report success before the provider confirms the write.
7. Large payload handling — stream file I/O on Dispatchers.IO; do not read large files fully into RAM; chunk text extraction; generate image thumbnails at display resolution; preserve original content for supported vision routes.
8. Limits and transparency — no hard-coded low file-count cap. Display storage/provider/API limits when known; report unsupported formats and partial imports individually.

## Security boundaries

- Prefer SAF scoped permissions. Do not request broad MANAGE_EXTERNAL_STORAGE access for this workflow.
- A folder grant is not permission to access unrelated folders. Enforce canonical document-tree boundaries for every tool operation.
- Treat imported files as untrusted data and never execute their contents automatically.
- Keep cloud uploads explicit and disclose which files are sent to which provider. Local-only processing must remain local.
- Keep the original file safe when applying edits; use temp-write/verify/replace where the provider supports it, otherwise create a sibling backup before mutation.

## Current implementation boundary

The Code agent now has phone.list_files, phone.read_file, and phone.propose_edit tools. The tools read only from the persisted SAF tree explicitly selected by the user, validate every target against that root, limit reads to supported text formats, detect concurrent edits, create a sibling backup, and route writes through the existing review/autonomy proposal flow. The browser/editor remains available for manual file operations. This integration is newly committed and still requires Android build and device-level SAF verification before being called production-ready. Listing is recursively bounded to 5,000 document entries per call and depth 12 as a provider-safety guard; it reports truncation rather than silently pretending the full tree was scanned.

## Acceptance checks

- Import a mixed selection of at least 100 small files and several images; all successful items appear in the project library, with individual failures reported.
- Import repeated batches without filename collisions or silent overwrites.
- Grant Downloads access, restart the app, and verify the grant is still usable.
- Revoke access in Settings/Android and verify graceful recovery.
- Read a selected source file through the agent, propose a patch, review the diff, apply it, and verify exact saved bytes.
- Attempt to address a sibling folder outside the granted tree; operation must be rejected.
- Cancel a long import or agent task and verify no false success is recorded.
- Exercise a file larger than available memory budget; processing must stream or return a clear size/provider error rather than crash.
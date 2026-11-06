# Public API used by the app

The base origin is configured at build time. Users cannot change it in the app. Native requests use HTTPS without cookies or owner/application keys.

| Operation | Endpoint | Authorization |
| --- | --- | --- |
| Availability and abuse contact | `GET /v1/public/config` | None |
| Start upload | `POST /v1/public/uploads` | None |
| Resume status and part pages | `GET /v1/public/uploads/{id}` | Upload bearer token |
| Upload numbered part | `PUT /v1/public/uploads/{id}/parts/{n}` | Upload bearer token |
| Verify and publish | `POST /v1/public/uploads/{id}/complete` | Upload bearer token |
| Abort unfinished upload | `DELETE /v1/public/uploads/{id}` | Upload bearer token |
| Share metadata | `GET /v1/public/shares/{token}` | Link capability |
| Download metadata/content | `HEAD /s/{token}/download`, `GET /s/{token}/download` | Link capability |
| Inline preview | `GET /s/{token}/preview` | Link capability |
| Create personal cloud identity | `POST /v1/public/profiles` | None |
| Read/update profile | `GET/PATCH /v1/public/profile` | Recovery bearer key |
| List cloud and usage stats | `GET /v1/public/cloud` | Recovery bearer key |
| Save completed upload | `POST /v1/public/cloud/files` | Recovery bearer key + upload capability |
| Rename/move/remove cloud entry | `PATCH/DELETE /v1/public/cloud/files/{id}` | Recovery bearer key |
| Create folder | `POST /v1/public/cloud/folders` | Recovery bearer key |
| Publish batch collection | `POST /v1/public/collections` | Recovery bearer key + upload capabilities |
| Collection metadata | `GET /v1/public/collections/{token}` | Link capability |

Responses wrap results in `data`, or failures in `error`. Initialization sends `name`, `size`, and `mime` and returns `id`, `upload_token`, `part_size`, and `total_parts`. File sizes and counters use `Long`, within the service’s safe byte representation. All formats are accepted; there is no application-configured per-file quota. Device storage and service resources remain finite.

Before an upload, the app snapshots the selected stream into independently authenticated encrypted records and computes SHA-256. Each part sends `application/octet-stream`, an exact content length, and `X-Part-SHA256`. Receipts and resumed part pages are checked before advancing durable checkpoints. Initialization is not automatically retried because a lost response has an unknown capability. Replay-safe operations retry transient failures at most three times, with server cooldowns respected.

Completion can return `202` with `state: "finalizing"` and `retry_after`. The app polls the same endpoint. `retry=1` is used only to restart a previously failed verification, then removed from subsequent polls. Completion is idempotent. Publication is checked against the original size and the SHA-256 exposed in the download’s strong ETag.

Upload integrity is recorded while network parts arrive. Quanta Cloud stores files up to 2 GB as one native object and splits only larger files at the storage boundary. Small HTTP parts are transport checkpoints rather than separate final storage objects. Existing downloads keep their original compatible range format.

Initialization may include the private `profile_token` and an `anonymous` flag. Display names come from the authenticated server profile. A collection contains up to 100 completed upload capabilities and a UUID `request_id` for idempotent publication. Canonical `/s/{43-character-token}` and `/c/{43-character-token}` URLs also have 22-character short aliases. Native parsing accepts both without redirects or forwarding recovery keys. Preview and download URLs are validated against the configured HTTPS origin.

Cloud metadata, folders, display names, file associations, usage statistics, collection membership, and short aliases are retained on Quanta Cloud servers. The Android encrypted vault retains the recovery key and offline transfer history. Connecting an existing recovery key validates it before changing the local identity. Removing a cloud entry removes its library association; it does not revoke existing share links.

Downloads first check the HEAD response's `Content-Length`, `Accept-Ranges`, and ETag. GET requests fetch consecutive ranges of at most 8 MiB using `Range` and `If-Range`. Every response must be `206` with the exact range and unchanged identity. Streaming responses may omit `Content-Length`; when supplied, it must equal the requested range length. The app reads exactly the expected number of bytes and checks for excess bytes in either case. Partial snapshots resume from committed checkpoints. The complete file is hashed before it is saved through the Storage Access Framework. Successful downloads are not automatically opened.

Aborting a completed upload does not revoke its share link. The app checks the resulting upload state before claiming cancellation, retains capabilities after uncertain cancellation, and explains when verification is already running. Removing a library entry affects local history only.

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
| Create anonymous sharing identity | `POST /v1/public/profiles` | None |
| Connect Google account | `POST /v1/public/auth/firebase` | Verified Firebase ID token in request body |
| Revoke current cloud session | `POST /v1/public/auth/logout` | Cloud session bearer token |
| Read profile | `GET /v1/public/profile` | Cloud session or unbound legacy capability |
| List cloud and usage stats | `GET /v1/public/cloud` | Signed-in cloud session bearer token |
| Save completed upload | `POST /v1/public/cloud/files` | Signed-in cloud session + upload capability |
| Rename/move/remove cloud entry | `PATCH/DELETE /v1/public/cloud/files/{id}` | Signed-in cloud session bearer token |
| Create folder | `POST /v1/public/cloud/folders` | Signed-in cloud session bearer token |
| Publish batch collection | `POST /v1/public/collections` | Cloud session or anonymous identity + upload capabilities |
| Collection metadata | `GET /v1/public/collections/{token}` | Link capability |

Responses wrap results in `data`, or failures in `error`. Initialization sends `name`, `size`, and `mime` and returns `id`, `upload_token`, `part_size`, and `total_parts`. File sizes and counters use `Long`, within the service’s safe byte representation. All formats are accepted; there is no application-configured per-file quota. Device storage and service resources remain finite.

Before an upload, the app snapshots the selected stream into independently authenticated encrypted records and computes SHA-256. It prepares the next bounded part while sending the current part, preserving sequential durable checkpoints. Each part sends `application/octet-stream`, an exact content length, and `X-Part-SHA256`. Receipts and resumed part pages are checked before advancing durable checkpoints. Initialization is not automatically retried because a lost response has an unknown capability. Replay-safe operations retry transient failures at most three times, with server cooldowns respected.

Completion can return `202` with `state: "finalizing"` and `retry_after`. The app polls the same endpoint. `retry=1` is used only to restart a previously failed verification, then removed from subsequent polls. Completion is idempotent. Publication is checked against the original size and the SHA-256 exposed in the download’s strong ETag.

Upload integrity is recorded while network parts arrive. Quanta Cloud stores files up to 2 GB as one native object and splits only larger files at the storage boundary. Small HTTP parts are transport checkpoints rather than separate final storage objects. Existing downloads keep their original compatible range format.

Initialization may include the private `profile_token` and an `anonymous` flag. Display names come from the verified Google account profile. A collection contains up to 100 completed upload capabilities and a UUID `request_id` for idempotent publication. New shared links always use eight case-sensitive alphanumeric characters; legacy 43- and 22-character capabilities remain accepted. Preview and download URLs are validated against the configured HTTPS origin.

Cloud metadata, folders, display names, file associations, usage statistics, collection membership, and short aliases are retained on Quanta Cloud servers. `POST /v1/public/auth/firebase` sends `{id_token, legacy_token?}` and returns `{token, expires_at, profile}` with expiry in milliseconds. Firebase restores login state; the encrypted vault retains the expiring cloud session and offline transfer history. The app refreshes the session near expiry. A valid legacy capability can migrate its library during verified Google sign-in; account changes retain explicit upload ownership. Cloud listing supports `sort=latest|oldest|biggest|smallest`, including pagination. Removing a cloud entry removes its library association; it does not revoke existing share links.

Downloads first check the HEAD response's `Content-Length`, `Accept-Ranges`, and ETag. GET requests fetch consecutive ranges of at most 8 MiB using `Range` and `If-Range`. Every response must be `206` with the exact range and unchanged identity. Streaming responses may omit `Content-Length`; when supplied, it must equal the requested range length. The app reads exactly the expected number of bytes and checks for excess bytes in either case. Partial snapshots resume from committed checkpoints. The complete file is hashed before it is saved through the Storage Access Framework. Successful downloads are not automatically opened.

Aborting a completed upload does not revoke its share link. The app checks the resulting upload state before claiming cancellation, retains capabilities after uncertain cancellation, and explains when verification is already running. Removing a library entry affects local history only.

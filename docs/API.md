# Public API used by the app

The app sends API requests to `https://tgstore.100coldice.workers.dev` and uses `https://quanta-share.100coldice.workers.dev` for canonical share links and website pages. These are independent origins configured at build time. Users cannot change them in the app. Native requests use HTTPS and upload or Cloud capabilities, without cookies or owner/application keys.

`BuildConfig.API_ORIGIN` controls REST, upload WebSockets, public bytes/previews, and private Cloud content. `BuildConfig.WEB_ORIGIN` controls share/collection URLs, QR cards, incoming-link normalization, website navigation, and the app-link host. The API's `PUBLIC_ORIGIN` must match the client's web origin. Both build settings accept an HTTPS origin without credentials, paths, queries, or fragments:

```powershell
gradlew.bat :app:assembleDebug -PquantaApiOrigin=https://tgstore.100coldice.workers.dev -PquantaWebOrigin=https://quanta-share.100coldice.workers.dev
```

To use the compatible website gateway, set both properties to the website origin. Existing `tgstore` share and collection links normalize to the canonical website when using the official deployment. A link never chooses the API server; content requests are reconstructed from the validated capability on the configured API origin.

| Operation | Endpoint | Authorization |
| --- | --- | --- |
| Availability and abuse contact | `GET /v1/public/config` | None |
| Start upload | `POST /v1/public/uploads` | None |
| Resume status and part pages | `GET /v1/public/uploads/{id}` | Upload bearer token |
| Continuous upload | `GET /v1/public/uploads/{id}/stream` (WebSocket upgrade) | Upload capability in `Sec-WebSocket-Protocol` |
| Upload numbered part | `PUT /v1/public/uploads/{id}/parts/{n}` | Upload bearer token |
| Verify and publish | `POST /v1/public/uploads/{id}/complete` | Upload bearer token |
| Abort unfinished upload | `DELETE /v1/public/uploads/{id}` | Upload bearer token |
| Share metadata | `GET /v1/public/shares/{token}` | Link capability |
| Reserve one-time download | `POST /v1/public/shares/{token}/download-session` | Link capability + `X-Download-Session` |
| Download metadata/content | `HEAD /s/{token}/download`, `GET /s/{token}/download` | Link capability |
| Inline preview | `GET /s/{token}/preview` | Link capability |
| Create anonymous sharing identity | `POST /v1/public/profiles` | None |
| Connect Google account | `POST /v1/public/auth/firebase` | Verified Firebase ID token in request body |
| Revoke current cloud session | `POST /v1/public/auth/logout` | Cloud session bearer token |
| Read profile | `GET /v1/public/profile` | Cloud session or unbound legacy capability |
| List cloud and usage stats | `GET /v1/public/cloud` | Signed-in cloud session bearer token |
| Save completed upload | `POST /v1/public/cloud/files` | Signed-in cloud session + upload capability |
| Private Cloud preview/download | `GET/HEAD /v1/public/cloud/files/{id}/preview`, `/download` | Signed-in cloud session bearer token |
| Rename/move/remove cloud entry | `PATCH/DELETE /v1/public/cloud/files/{id}` | Signed-in cloud session bearer token |
| Create folder | `POST /v1/public/cloud/folders` | Signed-in cloud session bearer token |
| Publish batch collection | `POST /v1/public/collections` | Cloud session or anonymous identity + upload capabilities |
| Collection metadata | `GET /v1/public/collections/{token}` | Link capability |

Responses wrap results in `data`, or failures in `error`. Initialization sends `name`, `size`, and `mime` and returns `id`, `upload_token`, `part_size`, `total_parts`, and `upload_transport: "websocket"` for supported sessions. File sizes and counters use `Long`, within the service’s safe byte representation. All formats are accepted; there is no application-configured per-file quota. Device storage and service resources remain finite.

Known-size files start a supported upload session immediately. A progressive source reads, encrypts, and syncs bounded local records only as the connection asks for bytes. Already-read bytes remain immutable for reconnects and process recovery; the selected provider is checked against the cached prefix before reading a resumed tail. Unknown-size providers and legacy sessions retain full snapshot preparation and the compatible HTTP part path.

The app upgrades a fixed-origin connection with protocols `quanta-upload-v1` and `bearer.<upload_token>`; only the protocol name is echoed, and the token stays out of URLs. `ready` supplies the durable absolute offset and receive limits. Binary frames are at most 256 KiB, the local socket queue stays at most 1 MiB, and outstanding bytes stay within the server's two-checkpoint receive window. `ack` reports received progress and committed offsets separately. Send `finish` after exactly the declared size and wait for `complete` before publication. Interrupted connections reopen at the durable server offset. Handshake timeout is 30 seconds; five minutes without file progress ends a stalled attempt. Heartbeats do not count as progress.

The legacy part API sends `application/octet-stream`, an exact content length, and `X-Part-SHA256`. Receipts and resumed pages are checked before advancing durable checkpoints. Initialization is not automatically retried because a lost response has an unknown capability. Replay-safe operations retain the transfer recovery policy and respect server cooldowns.

Completion can return `202` with `state: "finalizing"` and `retry_after`. The app polls the same endpoint. `retry=1` is used only to restart a previously failed verification, then removed from subsequent polls. Completion is idempotent. Publication is checked against the original size and authenticated completion `file.sha256`. Older servers fall back to the SHA-256 in the download's strong ETag. Authenticated completion verification remains available after the outward link expires or is consumed.

Upload integrity is recorded while bytes arrive. Quanta Cloud stores files up to 2 GB as one native object and splits larger files at the storage boundary. Internal packets and recovery checkpoints do not create separate final storage objects. Existing downloads keep their original compatible range format.

Initialization may include the private `profile_token` and an `anonymous` flag. Display names come from the verified Google account profile. A collection contains up to 100 completed upload capabilities and a UUID `request_id` for idempotent publication. New shared links always use eight case-sensitive alphanumeric characters; legacy 43- and 22-character capabilities remain accepted. Public preview and download metadata uses the canonical web origin; private Cloud content URLs are validated against the API origin. Actual content transfer stays on the API origin.

Initialization also accepts `expires_in` (60–31,536,000 seconds; omitted for no expiry) and `one_time` (boolean). Expiry starts at publication. Share metadata includes `expires_at` (epoch milliseconds or null) and `one_time`. A batch applies the selected limits separately to each member. Public previews are disabled for one-time links, and metadata/HEAD requests do not consume a download.

Before a one-time download, Android generates a random 32-byte base64url session token and saves it in the encrypted transfer record. It posts that token in `X-Download-Session` to reserve the link, then sends the same header on every HEAD/range request. These requests all use the API origin, including when the returned outward download URL belongs to the website. The client explicitly disables its cookie jar; cross-origin browser cookies are unnecessary. Reservation is idempotent for that token, including after a lost response. The returned `expires_at` limits resume to 24 hours or the share's earlier expiry. A different recipient cannot acquire the used link. Private Cloud reads instead use the owner's authenticated endpoints and do not consume public links.

Cloud metadata, folders, display names, file associations, usage statistics, collection membership, and short aliases are retained on Quanta Cloud servers. `POST /v1/public/auth/firebase` sends `{id_token, legacy_token?}` and returns `{token, expires_at, profile}` with expiry in milliseconds. Firebase restores login state; the encrypted vault retains the expiring cloud session and offline transfer history. The app refreshes the session near expiry. A valid legacy capability can migrate its library during verified Google sign-in; account changes retain explicit upload ownership. Cloud listing supports `sort=latest|oldest|biggest|smallest`, including pagination. Removing a cloud entry removes its library association; it does not revoke existing share links.

Downloads first check the HEAD response's `Content-Length`, `Accept-Ranges`, and ETag. GET requests fetch consecutive ranges of at most 8 MiB using `Range` and `If-Range`. Every response must be `206` with the exact range and unchanged identity. Streaming responses may omit `Content-Length`; when supplied, it must equal the requested range length. The app reads exactly the expected number of bytes and checks for excess bytes in either case. Partial snapshots resume from committed checkpoints. The complete file is hashed before it is saved through the Storage Access Framework. Successful downloads are not automatically opened.

Aborting a completed upload does not revoke its share link. The app checks the resulting upload state before claiming cancellation, retains capabilities after uncertain cancellation, and explains when verification is already running. Removing a library entry affects local history only.

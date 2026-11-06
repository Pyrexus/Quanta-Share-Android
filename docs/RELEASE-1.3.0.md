# Android 1.3.0

Uploads now distinguish network transmission from storage confirmation. Previously, the same two-minute deadline covered both phases, and only three immediate retries were attempted. A lost response could cause the app to retry while the server was still processing the previous request. The speed display also decayed during storage confirmation, making those waits look like a failing connection.

The upload transport now allows continuously progressing requests to finish, bounds idle writes and response waits separately, and recovers transient failures with backoff for up to twenty minutes. Before resending a part, it checks the server checkpoint and verifies its size and SHA-256 when available. A lost acknowledgement can therefore recover without uploading the same part again. User pause cancels both the request and retry waits. The app still verifies the complete file hash before presenting a finished share.

An extended outage, an invalid file hash, an expired session, or revoked file access can still prevent completion. Those cases retain the existing explicit failure and resume controls; this release does not promise a particular network speed or immunity to operating-system termination.

Other changes:

- Duplicate-name checks offer an existing file or a numbered copy, preserving file extensions. Names and sizes indicate a possible duplicate, not proof of identical contents.
- Compact grid, list, and details views share a saved preference across Cloud and device history.
- Profile names are editable after sign-in and survive refreshed sessions. Logout is at the bottom of Profile.
- Gallery images can supply a QR code in the receive sheet. Images are decoded locally and the resulting link must pass the normal Quanta origin checks.
- Notification icons use the current cloud/document mark. File actions and QR cards have consistent controls, and the extra navigation divider is removed.

The final GitHub verification workflow builds the signed APK and app bundle, runs JVM and emulator checks, and optionally performs a 64 MiB multi-part upload/download with a complete SHA-256 comparison. The live transfer generates synthetic data only. Its result and UI screenshots are retained with the workflow artifacts.

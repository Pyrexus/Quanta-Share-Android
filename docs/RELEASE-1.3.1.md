# Android 1.3.1

Known-size uploads now begin sending after the upload session opens, without first copying the complete selected file. One persistent WebSocket connection sends bounded frames while Quanta Cloud receives and stores earlier bytes. The app no longer waits for a separate HTTP storage response after each part on supported sessions.

The previous path copied and encrypted the entire file before starting, then sent one HTTP part at a time. Each part waited for storage confirmation before the next could be sent. The web client shared the sequential part behavior, so fixing the app also required the backend and web uploader to support a continuous connection.

The app keeps an encrypted recovery journal as bytes are read. It sends only bounded queued data, resumes from the server's durable checkpoint after interruptions, and verifies the full size and SHA-256 before publishing the share. Resumed reads check the provider against the saved prefix before accepting new bytes. Changed files, invalid acknowledgments, and missing recovery data produce explicit errors instead of publishing a mixed or incomplete file.

Connection setup and stalled progress have separate deadlines. A slow but progressing transfer can continue beyond the ordinary API request deadline. Pause, cancellation, and server failure close the active file reader, including providers that ignore thread interruption. Heartbeats alone cannot keep a stalled transfer alive.

Files whose provider does not report a size and sessions created by older servers retain the compatible preparation and HTTP upload path. Internal network frames and recovery records remain necessary for bounded memory and resume; files up to the backend's native storage limit are retained as one final object. Transfer speed still depends on the connection and storage service.

Local validation passed all 81 JVM tests, debug and release lint with no errors, and debug APK packaging. Coverage includes immediate startup, bounded streaming, authoritative resume offsets, immutable replay, changed providers, protocol failures, stalled connections, and cancellation of blocked readers. The existing GitHub workflow builds the signed release APK and app bundle and runs emulator checks after the push.

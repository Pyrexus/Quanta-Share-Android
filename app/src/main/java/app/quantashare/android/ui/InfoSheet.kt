package app.quantashare.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun InfoSheet(kind: String, dismiss: () -> Unit, docs: (String) -> Unit) {
    ModalBottomSheet(dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(19.dp)) {
            Eyebrow("QUANTA SHARE, WITH CLARITY", QuantaIcons.Shield)
            Text(if (kind == "about") "Small effort.\nMore possibility." else "Your files.\nA few clear facts.", style = MaterialTheme.typography.headlineMedium)
            if (kind == "about") {
                InfoParagraph("Made to move things forward", "Share a file or an entire collection in one short link. Keep photos, videos, music, documents, and everything else in your personal Quanta Cloud. Sign in with the same account to restore your library on another device.")
                InfoParagraph("Thoughtful by default", "Sora and Inter fonts, an OLED black theme, smooth motion, native media previews, and Android’s own file picker. No advertising or analytics SDKs are included.")
                TextButton({ docs("developers") }) { Text("Explore the developer API") }
                Text("Sora and Inter are distributed under the SIL Open Font License. This application and its original code are licensed under MIT. Dependency licenses are included in the project documentation.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                InfoParagraph("What goes to Quanta Share", "Only files you select and confirm are uploaded, together with their names, sizes, and file types. The service receives your network address and request metadata to deliver files and enforce rate and abuse controls. Ordinary sharing works without signing in. Cloud saving requires Google sign-in and uses your display name and account photo. You can edit your display name in Profile.")
                InfoParagraph("Encrypted, with honest boundaries", "Connections use HTTPS. Public uploads are encrypted at rest on Quanta Share storage. This is server-managed encryption, not end-to-end encryption. A verified download is checked against the server’s SHA-256 before it is saved.")
                InfoParagraph("A link is access", "Anyone with a share link or QR code can download its file. There is no public file directory. Keep links private when the file is private. The service owner can access stored files for support, and administrators can remove files and revoke links for abuse or operating needs.")
                InfoParagraph("Link controls", "Senders can set an expiry or allow one recipient per file. One-time downloads reserve a session that can resume for up to 24 hours, ending earlier if the link expires. Previews are disabled for one-time links. Expiring a link keeps its private Cloud copy. Keep your own copy of important files.")
                InfoParagraph("On this device", "Link history, upload capabilities, and temporary transfer copies are encrypted with keys protected by Android Keystore. Local history and temporary copies are excluded from app backups. Transfers need temporary device storage; successful transfer copies are removed. Files you save in a folder are ordinary files managed by that folder’s provider.")
                InfoParagraph("Share responsibly", "Share only content you own or have permission to distribute. Illegal, abusive, exploitative, or infringing content is prohibited. Use Report this file or Support & report misuse to contact the service’s published abuse address. Never open an unexpected file just because its download is verified.")
            }
        }
    }
}
@Composable private fun InfoParagraph(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) { Text(title, style = MaterialTheme.typography.titleMedium); Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package app.quantashare.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoSheet(kind: String, dismiss: () -> Unit, docs: (String) -> Unit) {
    ModalBottomSheet(
        dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(19.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Eyebrow(
                        if (kind == "about") "APP INFORMATION" else "PRIVACY",
                        if (kind == "about") QuantaIcons.Info else QuantaIcons.Shield,
                    )
                    Text(
                        if (kind == "about") "About Quanta Share" else "Privacy & content policy",
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(dismiss) {
                    Icon(QuantaIcons.Close, "Close information", Modifier.size(22.dp))
                }
            }
            if (kind == "about") {
                InfoParagraph(
                    "Files and collections",
                    "Share a file or an entire collection in one short link. Keep photos, videos, music, documents, and everything else in your personal Quanta Cloud. Sign in with the same account to restore your library on another device.",
                )
                InfoParagraph(
                    "Built for Android",
                    "Dynamic Material You colours, Google Sans Flex, an OLED black theme, native media previews, and Android’s file picker. No advertising or analytics SDKs are included.",
                )
                FilledTonalButton(
                    { docs("developers") },
                    modifier = Modifier.fillMaxWidth(),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(QuantaIcons.Code, null, Modifier.padding(end = 8.dp).size(20.dp))
                    Text("Developer API")
                }
                Text(
                    "Google Sans Flex is distributed under the SIL Open Font License. Phosphor Icons are distributed under the MIT License. This application and its original code are licensed under MIT. Dependency licences are included in the project documentation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                InfoParagraph(
                    "What goes to Quanta Share",
                    "Only files you select and confirm are uploaded, together with their names, sizes, and file types. The service receives your network address and request metadata to deliver files and enforce rate and abuse controls. Ordinary sharing works without signing in. Cloud saving requires Google sign-in and uses your display name and account photo. You can edit your display name in Profile.",
                )
                InfoParagraph(
                    "Find your files",
                    "With your permission, Quanta Share searches the names of photos, videos and audio files you allow it to access. The search runs on your device without uploading files or filenames. You can still choose files to share and save with Android’s file picker if you decline.",
                )
                InfoParagraph(
                    "Encrypted, with honest boundaries",
                    "Connections use HTTPS. Public uploads are encrypted at rest on Quanta Share storage. This is server-managed encryption, not end-to-end encryption. A verified download is checked against the server’s SHA-256 before it is saved.",
                )
                InfoParagraph(
                    "A link is access",
                    "Anyone with a share link or QR code can download its file. There is no public file directory. Keep links private when the file is private. The service owner can access stored files for support, and administrators can remove files and revoke links for abuse or operating needs.",
                )
                InfoParagraph(
                    "Link controls",
                    "Senders can set an expiry or allow one recipient per file. One-time downloads reserve a session that can resume for up to 24 hours, ending earlier if the link expires. Previews are disabled for one-time links. Expiring a link keeps its private Cloud copy. Keep your own copy of important files.",
                )
                InfoParagraph(
                    "On this device",
                    "Link history, upload capabilities, and temporary transfer copies are encrypted with keys protected by Android Keystore. Local history and temporary copies are excluded from app backups. Transfers need temporary device storage; successful transfer copies are removed. Files you save in a folder are ordinary files managed by that folder’s provider.",
                )
                InfoParagraph(
                    "Share responsibly",
                    "Share only content you own or have permission to distribute. Illegal, abusive, exploitative, or infringing content is prohibited. Use Report this file or Support & report misuse to contact the service’s published abuse address. Never open an unexpected file just because its download is verified.",
                )
            }
        }
    }
}

@Composable
private fun InfoParagraph(title: String, body: String) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = settingsCardColor(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

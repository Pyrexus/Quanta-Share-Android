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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                InfoParagraph("What goes to Quanta Share") {
                    append("Quanta Share uploads only ")
                    strong("files you select and confirm")
                    append(", with their names, sizes and file types. The service receives your network address and request metadata to deliver files, limit requests and prevent abuse.")
                }
                InfoParagraph("Your account") {
                    append("You can share without signing in. Saving to Cloud requires ")
                    strong("Google sign-in")
                    append(" and uses your display name and account photo. You can edit your display name in Profile.")
                }
                InfoParagraph("Find your files") {
                    strong("With your permission")
                    append(", Quanta Share searches the names of photos, videos and audio files you allow it to access. Search runs ")
                    strong("on your device")
                    append(" without uploading files or filenames. If you decline, you can still share and save files with Android’s file picker.")
                }
                InfoParagraph("Encryption and verification") {
                    append("Connections use ")
                    strong("HTTPS")
                    append(". Public uploads are ")
                    strong("encrypted at rest")
                    append(" on Quanta Share storage. The server manages the keys. Encryption is ")
                    strong("not end-to-end")
                    append(". Before saving a verified download, the app checks it against the server’s SHA-256 hash.")
                }
                InfoParagraph("Who can access files") {
                    strong("Anyone with a share link or QR code")
                    append(" can download its file. There is no public file directory. Keep links to private files private. The service owner can access stored files for support. Administrators can remove files and revoke links to address abuse or operational needs.")
                }
                InfoParagraph("Link controls") {
                    append("Senders can set an ")
                    strong("expiry")
                    append(" or allow ")
                    strong("one recipient per file")
                    append(". One-time links disable previews and reserve a download session that can resume for up to 24 hours or until the link expires, whichever comes first. Expiring a link keeps its private Cloud copy. Keep your own copy of important files.")
                }
                InfoParagraph("On this device") {
                    strong("Android Keystore")
                    append(" protects the keys used to encrypt link history, upload capabilities and temporary transfer copies. App backups ")
                    strong("exclude local history and temporary copies")
                    append(". Transfers need temporary storage. The app removes temporary copies after successful transfers. Files you save in a folder are ordinary files managed by that folder’s provider.")
                }
                InfoParagraph("Share responsibly") {
                    append("Share only content you ")
                    strong("own or have permission to distribute")
                    append(". Illegal, abusive, exploitative or infringing content is prohibited. Use ")
                    strong("Report this file")
                    append(" or ")
                    strong("Support & report misuse")
                    append(" to contact the service’s published abuse address. Never open an unexpected file just because its download is verified.")
                }
            }
        }
    }
}

@Composable
private fun InfoParagraph(title: String, body: String) = InfoParagraph(title) { append(body) }

private fun AnnotatedString.Builder.strong(text: String) {
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(text) }
}

@Composable
private fun InfoParagraph(title: String, body: AnnotatedString.Builder.() -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                buildAnnotatedString(body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

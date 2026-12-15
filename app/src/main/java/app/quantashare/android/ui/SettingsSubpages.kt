@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package app.quantashare.android.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.quantashare.android.BuildConfig
import app.quantashare.android.R
import app.quantashare.android.update.UpdateState
import app.quantashare.android.util.FileRules

@Composable
internal fun UpdatesScreen(update: UpdateState, actions: AppActions, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsPageHeader("App updates", "updates.back", onBack)
        Column(
            Modifier.weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .testTag("updates.list")
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SettingsGroup {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 17.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        update.release?.let { "Version " + it.version + " available" }
                            ?: "Quanta Share " + BuildConfig.VERSION_NAME,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        update.message
                            ?: "Checks for stable releases every 12 hours. Updates keep your files and settings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (update.release != null && !update.downloading && !update.ready)
                        Button(
                            actions.downloadUpdate,
                            modifier = Modifier.fillMaxWidth().testTag("updates.download"),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text("Download update · " + FileRules.size(update.release.bytes))
                        }
                    if (update.ready)
                        Button(
                            actions.installUpdate,
                            modifier = Modifier.fillMaxWidth().testTag("updates.install"),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text("Install update")
                        }
                    if (update.release?.notes?.isNotBlank() == true)
                        Text(
                            update.release.notes.take(1500),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    TextButton(
                        actions.checkUpdate,
                        enabled = !update.checking,
                        modifier = Modifier.testTag("updates.check"),
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        if (update.checking) {
                            QuantaLoadingIndicator(
                                Modifier.size(24.dp),
                                color = androidx.compose.material3.LocalContentColor.current,
                            )
                            Spacer(Modifier.size(8.dp))
                        }
                        Text(if (update.checking) "Checking GitHub…" else "Check for updates")
                    }
                    TextButton(
                        actions.updateNotifications,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text("Update notifications")
                    }
                }
            }
        }
    }
}

@Composable
internal fun AboutScreen(info: (String) -> Unit, actions: AppActions, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsPageHeader("About & support", "about.back", onBack)
        Column(
            Modifier.weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .testTag("about.list")
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Surface(
                Modifier.fillMaxWidth(),
                MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Image(
                        painterResource(R.drawable.ic_quanta_mark),
                        contentDescription = "Quanta Share app mark",
                        modifier = Modifier.fillMaxWidth(.32f)
                            .wrapContentWidth()
                            .widthIn(max = 104.dp)
                            .aspectRatio(1f),
                    )
                    Text(
                        "Quanta Share",
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center,
                    )
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Text(
                            "Version " + BuildConfig.VERSION_NAME,
                            Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Text(
                        "A project from Quanta Lab",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            SettingsGroup {
                SettingLink(
                    "Star on GitHub",
                    "Help others discover the open-source Android app",
                    QuantaIcons.Star,
                    actions.openRepository,
                )
                Spacer(Modifier.size(2.dp))
                SettingLink(
                    "Support development",
                    "Email the team about funding options",
                    QuantaIcons.External,
                    actions.supportDevelopment,
                )
            }
            SettingsGroup {
                SettingLink(
                    "About Quanta Share",
                    "Features, licences and project information",
                    QuantaIcons.Info,
                    { info("about") },
                )
                Spacer(Modifier.size(2.dp))
                SettingLink(
                    "Privacy & content policy",
                    "How files, links and account data are handled",
                    QuantaIcons.Shield,
                    { info("privacy") },
                )
                Spacer(Modifier.size(2.dp))
                SettingLink(
                    "Developer docs",
                    "Quanta Share API documentation",
                    QuantaIcons.Code,
                    { actions.docs("docs") },
                )
                Spacer(Modifier.size(2.dp))
                SettingLink(
                    "Support & report misuse",
                    "Get help or report a shared file",
                    QuantaIcons.Info,
                    { actions.report(null) },
                )
            }
        }
    }
}

@Composable
private fun SettingsPageHeader(title: String, backTag: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        androidx.compose.material3.IconButton(onBack, Modifier.testTag(backTag)) {
            Icon(QuantaIcons.Back, "Back to settings", Modifier.size(22.dp))
        }
        Text(
            title,
            Modifier.weight(1f),
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

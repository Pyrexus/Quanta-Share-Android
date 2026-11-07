package app.quantashare.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.quantashare.android.BuildConfig
import app.quantashare.android.data.AppTheme
import app.quantashare.android.data.Preferences
import app.quantashare.android.data.CloudIdentity

@Composable fun SettingsScreen(preferences: Preferences, actions: AppActions, canLock: Boolean, canClear: Boolean, info: (String) -> Unit, reset: () -> Unit, identity: CloudIdentity? = null, authLoading: Boolean = false, authError: String? = null, update: app.quantashare.android.update.UpdateState = app.quantashare.android.update.UpdateState()) {
    val colors = MaterialTheme.colorScheme
    val signedIn = identity?.firebaseUid != null
    var editName by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable(identity?.id, identity?.name) { mutableStateOf(identity?.name.orEmpty()) }
    LazyColumn(Modifier.testTag("settings.list"), contentPadding = PaddingValues(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Eyebrow("YOUR SPACE IN QUANTA CLOUD", QuantaIcons.Profile)
                Text(if (signedIn) identity?.name?.takeIf { it.isNotBlank() }?.let { "Hi, $it." } ?: "Your account." else "Your Cloud,\nwherever you go.", style = MaterialTheme.typography.headlineLarge)
                Text(if (signedIn) "Your files, preferences, and a name that feels like you." else "Keep your uploads together and find them on any device.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (signedIn) {
                    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp), color = colors.surfaceContainerLow, border = BorderStroke(1.dp, colors.outlineVariant)) {
                        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            ProfileAvatar(identity?.name, identity?.photoUrl, Modifier.size(52.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(identity?.name?.ifBlank { "Your account" } ?: "Your account", style = MaterialTheme.typography.titleMedium)
                                Text("Your Quanta profile", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                            IconButton({ name = identity?.name.orEmpty(); editName = true }, Modifier.testTag("profile.editName"), enabled = !authLoading) { Icon(QuantaIcons.Edit, "Edit display name", Modifier.size(19.dp)) }
                        }
                    }
                } else {
                    Button(actions.signIn, Modifier.fillMaxWidth().testTag("profile.signIn"), enabled = !authLoading) {
                        Icon(QuantaIcons.Profile, null, Modifier.size(20.dp)); Spacer(Modifier.size(10.dp))
                        Text(if (authLoading) "Signing in…" else "Sign in with Google")
                    }
                    Text("Your profile and files will be here whenever you sign in again.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                authError?.let { NoticeCard(it, error = true) }
                SettingsGroup {
                    SettingSwitch("Share with my name", "Show your display name on new links. Turn off to share anonymously.", QuantaIcons.Profile, preferences.shareWithName, { value -> actions.preferences { it.copy(shareWithName = value) } }, enabled = signedIn, tag = "profile.shareName")
                    HorizontalDivider(color = colors.outlineVariant)
                    SettingSwitch("Save uploads to Cloud", "Keep files in your personal cloud for easy access later.", QuantaIcons.Cloud, preferences.saveToCloud, { value -> actions.preferences { it.copy(saveToCloud = value) } }, tag = "profile.saveCloud")
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("Appearance")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppTheme.entries.forEach { theme ->
                        val selected = preferences.theme == theme
                        Surface(Modifier.weight(1f).selectable(selected, role = Role.RadioButton, onClick = { actions.preferences { it.copy(theme = theme) } }).testTag("settings.theme.${theme.name.lowercase()}"),
                            RoundedCornerShape(20.dp), color = if (selected) colors.primaryContainer else colors.surfaceContainerLow, border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant)) {
                            Column(Modifier.heightIn(min = 86.dp).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterVertically)) {
                                Icon(when (theme) { AppTheme.SYSTEM -> QuantaIcons.System; AppTheme.LIGHT -> QuantaIcons.Sun; AppTheme.OLED -> QuantaIcons.Moon }, null, Modifier.size(23.dp), tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant)
                                Text(when (theme) { AppTheme.SYSTEM -> "Device"; AppTheme.LIGHT -> "Light"; AppTheme.OLED -> "OLED" }, style = MaterialTheme.typography.labelLarge, color = if (selected) colors.onPrimaryContainer else colors.onSurface)
                            }
                        }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("App updates")
                SettingsGroup {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(update.release?.let { "Version ${it.version} available" } ?: "Quanta Share ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                        Text(update.message ?: "Checks GitHub for stable releases every 12 hours. Android installs updates while keeping your files and settings.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        if (update.release != null && !update.downloading && !update.ready) Button(actions.downloadUpdate, Modifier.fillMaxWidth().testTag("updates.download")) { Text("Download update · ${app.quantashare.android.util.FileRules.size(update.release.bytes)}") }
                        if (update.ready) Button(actions.installUpdate, Modifier.fillMaxWidth().testTag("updates.install")) { Text("Install update") }
                        if (update.release?.notes?.isNotBlank() == true) Text(update.release.notes.take(1500), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        TextButton(actions.checkUpdate, enabled = !update.checking, modifier = Modifier.testTag("updates.check")) { Text(if (update.checking) "Checking GitHub…" else "Check for updates") }
                        TextButton(actions.updateNotifications) { Text("Update notifications") }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("A little more peace of mind")
                SettingsGroup {
                    SettingSwitch("App lock", if (canLock) "Unlock with biometrics or your device screen lock." else "Set a device screen lock to enable this.", QuantaIcons.Lock, preferences.appLock, actions.appLock, enabled = canLock || preferences.appLock, tag = "settings.appLock")
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("Transfer your way")
                SettingsGroup {
                    SettingSwitch("Unmetered network only", "Wait for Wi-Fi or another unmetered connection.", QuantaIcons.Wifi, preferences.wifiOnly, { value -> actions.preferences { it.copy(wifiOnly = value) } }, tag = "settings.wifi")
                    HorizontalDivider(color = colors.outlineVariant)
                    SettingSwitch("One link for a batch", "Group selected files into a swipeable collection.", QuantaIcons.Library, preferences.batchUpload, { value -> actions.preferences { it.copy(batchUpload = value) } }, tag = "settings.batch")
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("The details matter")
                SettingsGroup {
                    SettingLink("About Quanta Share", "Built for the small effort in big moments.", QuantaIcons.Info, { info("about") })
                    HorizontalDivider(color = colors.outlineVariant)
                    SettingLink("Privacy & content policy", "How files, links, and local history work.", QuantaIcons.Shield, { info("privacy") })
                    HorizontalDivider(color = colors.outlineVariant)
                    SettingLink("Developer docs", "The public API, explained.", QuantaIcons.Code, { actions.docs("docs") })
                    HorizontalDivider(color = colors.outlineVariant)
                    SettingLink("Support & report misuse", "Help keep sharing useful for everyone.", QuantaIcons.Info, { actions.report(null) })
                }
            }
        }
        item {
            SettingsGroup {
                SettingLink("Clear local history", if (canClear) "Remove saved links and transfer history on this device." else "Finish or cancel uploads before clearing history.", QuantaIcons.Delete, reset, enabled = canClear)
            }
        }
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("QUANTA SHARE", style = MaterialTheme.typography.labelSmall, color = colors.primary)
                Text("Less friction. More connection.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Text("Version ${BuildConfig.VERSION_NAME} · A project from Quanta Labs", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        if (signedIn) item {
            OutlinedButton(actions.signOut, Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("profile.signOut"), enabled = !authLoading, shape = RoundedCornerShape(16.dp)) {
                Icon(QuantaIcons.SignOut, null, Modifier.size(19.dp)); Spacer(Modifier.size(9.dp))
                Text(if (authLoading) "Signing out…" else "Sign out")
            }
        }
    }
    if (editName) AlertDialog(onDismissRequest = { editName = false }, icon = { Icon(QuantaIcons.Edit, null) }, title = { Text("Your display name") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Choose the name shown on your profile and new shared links.", style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(name, { name = it.take(80) }, Modifier.fillMaxWidth().testTag("profile.name"), label = { Text("Display name") }, singleLine = true, shape = RoundedCornerShape(16.dp))
        }
    }, confirmButton = { Button({ actions.saveProfile(name.trim()); editName = false }, enabled = name.isNotBlank()) { Text("Save name") } }, dismissButton = { TextButton({ editName = false }) { Text("Cancel") } })
}
@Composable private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) { Column(content = content) }
}
@Composable private fun SettingSwitch(title: String, description: String, icon: ImageVector, value: Boolean, change: (Boolean) -> Unit, enabled: Boolean = true, tag: String) {
    Row(Modifier.fillMaxWidth().toggleable(value, enabled = enabled, role = Role.Switch, onValueChange = change).testTag(tag).padding(horizontal = 17.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        Icon(icon, null, Modifier.size(23.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(title, style = MaterialTheme.typography.titleSmall); Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Switch(value, onCheckedChange = null, enabled = enabled)
    }
}
@Composable private fun SettingLink(title: String, description: String, icon: ImageVector, click: () -> Unit, enabled: Boolean = true) {
    Card(onClick = click, enabled = enabled, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 17.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            Icon(icon, null, Modifier.size(23.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(title, style = MaterialTheme.typography.titleSmall); Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Icon(QuantaIcons.Chevron, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

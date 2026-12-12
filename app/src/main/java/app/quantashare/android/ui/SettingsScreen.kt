@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package app.quantashare.android.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.quantashare.android.BuildConfig
import app.quantashare.android.data.AppTheme
import app.quantashare.android.data.CloudIdentity
import app.quantashare.android.data.Preferences
import app.quantashare.android.ui.theme.LocalMotion

@Composable
fun SettingsScreen(
    preferences: Preferences,
    actions: AppActions,
    canLock: Boolean,
    canClear: Boolean,
    info: (String) -> Unit,
    reset: () -> Unit,
    identity: CloudIdentity? = null,
    authLoading: Boolean = false,
    authError: String? = null,
    update: app.quantashare.android.update.UpdateState =
        app.quantashare.android.update.UpdateState(),
) {
    val colors = MaterialTheme.colorScheme
    val signedIn = identity?.firebaseUid != null
    var editName by rememberSaveable { mutableStateOf(false) }
    var name by
        rememberSaveable(identity?.id, identity?.name) { mutableStateOf(identity?.name.orEmpty()) }
    LazyColumn(
        Modifier.testTag("settings.list"),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Eyebrow("ACCOUNT & SETTINGS", QuantaIcons.Profile)
                Text("Profile", style = MaterialTheme.typography.headlineLarge)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (signedIn) {
                    Surface(
                        Modifier.fillMaxWidth(),
                        MaterialTheme.shapes.extraLarge,
                        color = colors.secondaryContainer,
                    ) {
                        Row(
                            Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            ProfileAvatar(identity?.name, identity?.photoUrl, Modifier.size(56.dp))
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    identity?.name?.ifBlank { "Your account" } ?: "Your account",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    "Your Quanta profile",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSecondaryContainer,
                                )
                            }
                            FilledTonalIconButton(
                                {
                                    name = identity?.name.orEmpty()
                                    editName = true
                                },
                                modifier = Modifier.testTag("profile.editName"),
                                enabled = !authLoading,
                                shapes = IconButtonDefaults.shapes(),
                            ) {
                                Icon(QuantaIcons.Edit, "Edit display name", Modifier.size(19.dp))
                            }
                        }
                    }
                } else {
                    Button(
                        actions.signIn,
                        modifier =
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("profile.signIn"),
                        enabled = !authLoading,
                        shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                    ) {
                        if (authLoading)
                            QuantaLoadingIndicator(
                                Modifier.size(24.dp),
                                color = LocalContentColor.current,
                            )
                        else Icon(QuantaIcons.Profile, null, Modifier.size(20.dp))
                        Spacer(Modifier.size(10.dp))
                        Text(if (authLoading) "Signing in…" else "Sign in with Google")
                    }
                    Text(
                        "Sign in to sync your Cloud files across devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                authError?.let { NoticeCard(it, error = true) }
                SettingsGroup {
                    SettingSwitch(
                        "Share with my name",
                        "Show your display name on new links. Turn off to share anonymously.",
                        QuantaIcons.Profile,
                        preferences.shareWithName,
                        { value -> actions.preferences { it.copy(shareWithName = value) } },
                        enabled = signedIn,
                        tag = "profile.shareName",
                    )
                    Spacer(Modifier.size(2.dp))
                    SettingSwitch(
                        "Save uploads to Cloud",
                        "Keep files in your personal cloud for easy access later.",
                        QuantaIcons.Cloud,
                        preferences.saveToCloud,
                        { value -> actions.preferences { it.copy(saveToCloud = value) } },
                        tag = "profile.saveCloud",
                    )
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("Appearance")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    AppTheme.entries.forEachIndexed { index, theme ->
                        val selected = preferences.theme == theme
                        SegmentedButton(
                            selected = selected,
                            onClick = { actions.preferences { it.copy(theme = theme) } },
                            shape = SegmentedButtonDefaults.itemShape(index, AppTheme.entries.size),
                            modifier =
                                Modifier.heightIn(min = 56.dp)
                                    .testTag("settings.theme.${theme.name.lowercase()}"),
                            colors =
                                SegmentedButtonDefaults.colors(
                                    activeContainerColor = colors.primaryContainer,
                                    inactiveContainerColor = colors.surfaceContainerLow,
                                    activeBorderColor = Color.Transparent,
                                    inactiveBorderColor = Color.Transparent,
                                ),
                            icon = {
                                Icon(
                                    if (selected) QuantaIcons.Check
                                    else
                                        when (theme) {
                                            AppTheme.SYSTEM -> QuantaIcons.System
                                            AppTheme.LIGHT -> QuantaIcons.Sun
                                            AppTheme.OLED -> QuantaIcons.Moon
                                        },
                                    null,
                                    Modifier.size(18.dp),
                                )
                            },
                        ) {
                            Text(
                                when (theme) {
                                    AppTheme.SYSTEM -> "Device"
                                    AppTheme.LIGHT -> "Light"
                                    AppTheme.OLED -> "OLED"
                                },
                            )
                        }
                    }
                }
                Text(
                    "Uses your wallpaper colours on Android 12 and later.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("App updates")
                SettingsGroup {
                    Column(
                        Modifier.fillMaxWidth()
                            .animateContentSize(tween(LocalMotion.current))
                            .background(colors.surfaceContainerLow)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            update.release?.let { "Version ${it.version} available" }
                                ?: "Quanta Share ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            update.message
                                ?: "Checks for stable releases every 12 hours. Updates keep your files and settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        if (update.release != null && !update.downloading && !update.ready)
                            Button(
                                actions.downloadUpdate,
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("updates.download"),
                                shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                            ) {
                                Text(
                                    "Download update · ${app.quantashare.android.util.FileRules.size(update.release.bytes)}",
                                )
                            }
                        if (update.ready)
                            Button(
                                actions.installUpdate,
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("updates.install"),
                                shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                            ) {
                                Text("Install update")
                            }
                        if (update.release?.notes?.isNotBlank() == true)
                            Text(
                                update.release.notes.take(1500),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        TextButton(
                            actions.checkUpdate,
                            enabled = !update.checking,
                            modifier = Modifier.testTag("updates.check"),
                            shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                        ) {
                            if (update.checking) {
                                QuantaLoadingIndicator(
                                    Modifier.size(24.dp),
                                    color = LocalContentColor.current,
                                )
                                Spacer(Modifier.size(8.dp))
                            }
                            Text(if (update.checking) "Checking GitHub…" else "Check for updates")
                        }
                        TextButton(
                            actions.updateNotifications,
                            shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                        ) {
                            Text("Update notifications")
                        }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("Security")
                SettingsGroup {
                    SettingSwitch(
                        "App lock",
                        if (canLock) "Unlock with biometrics or your device screen lock."
                        else "Set a device screen lock to enable this.",
                        QuantaIcons.Lock,
                        preferences.appLock,
                        actions.appLock,
                        enabled = canLock || preferences.appLock,
                        tag = "settings.appLock",
                    )
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("Transfers")
                SettingsGroup {
                    SettingSwitch(
                        "Unmetered network only",
                        "Wait for Wi-Fi or another unmetered connection.",
                        QuantaIcons.Wifi,
                        preferences.wifiOnly,
                        { value -> actions.preferences { it.copy(wifiOnly = value) } },
                        tag = "settings.wifi",
                    )
                    Spacer(Modifier.size(2.dp))
                    SettingSwitch(
                        "One link for a batch",
                        "Group selected files into a swipeable collection.",
                        QuantaIcons.Library,
                        preferences.batchUpload,
                        { value -> actions.preferences { it.copy(batchUpload = value) } },
                        tag = "settings.batch",
                    )
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle("About & support")
                SettingsGroup {
                    SettingLink(
                        "About Quanta Share",
                        "App information and open-source licences.",
                        QuantaIcons.Info,
                        { info("about") },
                    )
                    Spacer(Modifier.size(2.dp))
                    SettingLink(
                        "Privacy & content policy",
                        "How files, links, and local history work.",
                        QuantaIcons.Shield,
                        { info("privacy") },
                    )
                    Spacer(Modifier.size(2.dp))
                    SettingLink(
                        "Developer docs",
                        "Quanta Share API documentation.",
                        QuantaIcons.Code,
                        { actions.docs("docs") },
                    )
                    Spacer(Modifier.size(2.dp))
                    SettingLink(
                        "Support & report misuse",
                        "Get help or report a shared file.",
                        QuantaIcons.Info,
                        { actions.report(null) },
                    )
                }
            }
        }
        item {
            SettingsGroup {
                SettingLink(
                    "Clear local history",
                    if (canClear) "Remove saved links and transfer history on this device."
                    else "Finish or cancel uploads before clearing history.",
                    QuantaIcons.Delete,
                    reset,
                    enabled = canClear,
                )
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    "Version ${BuildConfig.VERSION_NAME} · A project from Quanta Labs",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        if (signedIn)
            item {
                OutlinedButton(
                    actions.signOut,
                    modifier =
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("profile.signOut"),
                    enabled = !authLoading,
                    shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                ) {
                    Icon(QuantaIcons.SignOut, null, Modifier.size(19.dp))
                    Spacer(Modifier.size(9.dp))
                    Text(if (authLoading) "Signing out…" else "Sign out")
                }
            }
    }
    if (editName)
        AlertDialog(
            shape = MaterialTheme.shapes.extraLarge,
            onDismissRequest = { editName = false },
            icon = { Icon(QuantaIcons.Edit, null) },
            title = { Text("Your display name") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Choose the name shown on your profile and new shared links.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextField(
                        name,
                        { name = it.take(80) },
                        Modifier.fillMaxWidth().testTag("profile.name"),
                        label = { Text("Display name") },
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                    )
                }
            },
            confirmButton = {
                Button(
                    {
                        actions.saveProfile(name.trim())
                        editName = false
                    },
                    enabled = name.isNotBlank(),
                    shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                ) {
                    Text("Save name")
                }
            },
            dismissButton = {
                TextButton(
                    { editName = false },
                    shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                ) {
                    Text("Cancel")
                }
            },
        )
}

@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(content = content)
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    description: String,
    icon: ImageVector,
    value: Boolean,
    change: (Boolean) -> Unit,
    enabled: Boolean = true,
    tag: String,
) {
    Row(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .toggleable(value, enabled = enabled, role = Role.Switch, onValueChange = change)
            .testTag(tag)
            .padding(horizontal = 17.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Icon(
                icon,
                null,
                Modifier.padding(10.dp).size(22.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            value,
            onCheckedChange = null,
            enabled = enabled,
            thumbContent =
                if (value) {
                    { Icon(QuantaIcons.Check, null, Modifier.size(16.dp)) }
                } else null,
        )
    }
}

@Composable
private fun SettingLink(
    title: String,
    description: String,
    icon: ImageVector,
    click: () -> Unit,
    enabled: Boolean = true,
) {
    Card(
        onClick = click,
        enabled = enabled,
        shape = RoundedCornerShape(4.dp),
        colors =
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 17.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Icon(
                    icon,
                    null,
                    Modifier.padding(10.dp).size(22.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                QuantaIcons.Chevron,
                null,
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

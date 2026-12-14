@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package app.quantashare.android.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.quantashare.android.BuildConfig
import app.quantashare.android.data.CloudIdentity
import app.quantashare.android.data.Preferences
import app.quantashare.android.update.UpdateState

private enum class SettingsPage { PROFILE, APPEARANCE, UPDATES, ABOUT }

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
    update: UpdateState = UpdateState(),
) {
    val colors = MaterialTheme.colorScheme
    val largeText = LocalDensity.current.fontScale > 1.2f
    val signedIn = identity?.firebaseUid != null
    var editName by rememberSaveable { mutableStateOf(false) }
    var name by
        rememberSaveable(identity?.id, identity?.name) { mutableStateOf(identity?.name.orEmpty()) }
    val listState = rememberLazyListState()
    var page by rememberSaveable { mutableStateOf(SettingsPage.PROFILE) }
    val backToProfile = { page = SettingsPage.PROFILE }
    BackHandler(enabled = page != SettingsPage.PROFILE, onBack = backToProfile)
    when (page) {
        SettingsPage.APPEARANCE -> return AppearanceScreen(
            theme = preferences.theme,
            onTheme = { theme -> actions.preferences { it.copy(theme = theme) } },
            onBack = backToProfile,
        )
        SettingsPage.UPDATES -> return UpdatesScreen(update, actions, backToProfile)
        SettingsPage.ABOUT -> return AboutScreen(info, actions, backToProfile)
        SettingsPage.PROFILE -> Unit
    }
    LazyColumn(
        Modifier.testTag("settings.list"),
        state = listState,
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(if (largeText) 14.dp else 22.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Eyebrow("ACCOUNT & SETTINGS", QuantaIcons.Profile)
                Text(
                    "Profile",
                    style = MaterialTheme.typography.headlineLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Surface(
                    Modifier.fillMaxWidth(),
                    MaterialTheme.shapes.extraLarge,
                    color = settingsCardColor(),
                    contentColor = colors.onSurface,
                ) {
                    Row(
                        Modifier.padding(horizontal = 18.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ProfileCompanion(Modifier.size(if (largeText) 48.dp else 64.dp), animated = true)
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                if (signedIn)
                                    identity?.name?.ifBlank { "Your account" } ?: "Your account"
                                else "Hi, guest!",
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                if (signedIn) "Your Quanta profile"
                                else "Sign in to sync your Cloud files across devices.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        if (signedIn)
                            IconButton(
                                {
                                    name = identity?.name.orEmpty()
                                    editName = true
                                },
                                modifier = Modifier.testTag("profile.editName"),
                                enabled = !authLoading,
                            ) {
                                Icon(QuantaIcons.Edit, "Edit display name", Modifier.size(19.dp))
                            }
                    }
                }
                if (!signedIn) {
                    Button(
                        actions.signIn,
                        modifier =
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("profile.signIn"),
                        enabled = !authLoading,
                        shapes = ButtonDefaults.shapes(),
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
        item { AppearanceLink { page = SettingsPage.APPEARANCE } }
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
            SettingsGroup {
                SettingLink(
                    "App updates",
                    update.release?.let { "Version ${it.version} available" }
                        ?: "Installed version ${BuildConfig.VERSION_NAME}",
                    QuantaIcons.Refresh,
                    { page = SettingsPage.UPDATES },
                    modifier = Modifier.testTag("settings.updates"),
                )
                Spacer(Modifier.size(2.dp))
                SettingLink(
                    "About & support",
                    "App details, privacy, documentation and help",
                    QuantaIcons.Info,
                    { page = SettingsPage.ABOUT },
                    modifier = Modifier.testTag("settings.about"),
                )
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
                    destructive = true,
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
                    shapes = ButtonDefaults.shapes(),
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
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text("Save name")
                }
            },
            dismissButton = {
                TextButton(
                    { editName = false },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text("Cancel")
                }
            },
        )
}

@Composable
internal fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(content = content)
    }
}

@Composable
internal fun SettingSwitch(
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
            .background(settingsCardColor())
            .toggleable(value, enabled = enabled, role = Role.Switch, onValueChange = change)
            .testTag(tag)
            .padding(horizontal = 17.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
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
internal fun SettingLink(
    title: String,
    description: String,
    icon: ImageVector,
    click: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val warning = destructive
    val secondary = if (warning) colors.onErrorContainer else colors.onSurfaceVariant
    Card(
        onClick = click,
        modifier = modifier,
        enabled = enabled,
        shape = RoundedCornerShape(4.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = if (warning) colors.errorContainer else settingsCardColor(),
                contentColor = if (warning) colors.onErrorContainer else colors.onSurface,
            ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            Icon(
                icon,
                null,
                Modifier.size(22.dp),
                tint = if (warning) colors.onErrorContainer else colors.primary,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(description, style = MaterialTheme.typography.bodyMedium, color = secondary)
            }
            if (!destructive)
                Icon(QuantaIcons.Chevron, null, Modifier.size(20.dp), tint = secondary)
        }
    }
}

@Composable
internal fun settingsCardColor() = with(MaterialTheme.colorScheme) {
    lerp(surface, surfaceVariant, .22f)
}

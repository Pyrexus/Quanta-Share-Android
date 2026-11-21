package app.quantashare.android.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.quantashare.android.BuildConfig
import app.quantashare.android.data.AppTheme
import app.quantashare.android.data.CloudIdentity
import app.quantashare.android.data.Preferences
import app.quantashare.android.ui.theme.LocalAurora
import app.quantashare.android.ui.theme.LocalMotion

@Composable fun SettingsScreen(preferences: Preferences, actions: AppActions, canLock: Boolean, canClear: Boolean, info: (String) -> Unit, reset: () -> Unit, identity: CloudIdentity? = null, authLoading: Boolean = false, authError: String? = null, update: app.quantashare.android.update.UpdateState = app.quantashare.android.update.UpdateState()) {
    val a = LocalAurora.current
    val signedIn = identity?.firebaseUid != null
    var editName by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable(identity?.id, identity?.name) { mutableStateOf(identity?.name.orEmpty()) }
    LazyColumn(Modifier.testTag("settings.list"), contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp + LocalDockInset.current), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            ScreenHeader(if (signedIn) identity?.name?.takeIf { it.isNotBlank() }?.let { "Hi, $it." } ?: "Your account." else "Your Cloud,\nwherever you go.",
                if (signedIn) "Your files, preferences, and a name that feels like you." else "Keep your uploads together and find them on any device.", Modifier.arrive(0))
        }
        item {
            Column(Modifier.arrive(1), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (signedIn) {
                    GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), tint = a.coral) {
                        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            ProfileAvatar(identity?.name, identity?.photoUrl, Modifier.size(58.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(identity?.name?.ifBlank { "Your account" } ?: "Your account", style = MaterialTheme.typography.titleLarge, color = a.ink)
                                Text("Your Quanta profile", style = MaterialTheme.typography.bodySmall, color = a.inkMuted)
                            }
                            IconButton({ name = identity?.name.orEmpty(); editName = true }, Modifier.testTag("profile.editName"), enabled = !authLoading) { Icon(QuantaIcons.Edit, "Edit display name", Modifier.size(19.dp), tint = a.coral) }
                        }
                    }
                } else {
                    AuroraButton(if (authLoading) "Signing in…" else "Sign in with Google", actions.signIn, Modifier.fillMaxWidth().testTag("profile.signIn"), icon = QuantaIcons.Profile, enabled = !authLoading, loading = authLoading)
                    Text("Your profile and files will be here whenever you sign in again.", style = MaterialTheme.typography.bodySmall, color = a.inkMuted, modifier = Modifier.padding(horizontal = 4.dp))
                }
                authError?.let { NoticeCard(it, error = true) }
                SettingsGroup {
                    SettingSwitch("Share with my name", "Show your display name on new links. Turn off to share anonymously.", QuantaIcons.Profile, a.coral, preferences.shareWithName, { value -> actions.preferences { it.copy(shareWithName = value) } }, enabled = signedIn, tag = "profile.shareName")
                    GroupDivider()
                    SettingSwitch("Save uploads to Cloud", "Keep files in your personal cloud for easy access later.", QuantaIcons.Cloud, a.sky, preferences.saveToCloud, { value -> actions.preferences { it.copy(saveToCloud = value) } }, tag = "profile.saveCloud")
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("Appearance")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppTheme.entries.forEach { theme -> ThemeOption(theme, preferences.theme == theme, Modifier.weight(1f)) { actions.preferences { it.copy(theme = theme) } } }
                }
                SettingsGroup {
                    SettingSwitch("Reduce motion", "Keep transitions and effects still. Useful for focus or motion sensitivity.", QuantaIcons.Motion, a.magenta, preferences.reduceMotion, { value -> actions.preferences { it.copy(reduceMotion = value) } }, tag = "settings.reduceMotion")
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("App updates")
                SettingsGroup {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            GlowIcon(QuantaIcons.Download, if (update.release != null) a.mint else a.iris, size = 40.dp, iconSize = 19.dp, corner = 13.dp)
                            Text(update.release?.let { "Version ${it.version} available" } ?: "Quanta Share ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = a.ink)
                        }
                        Text(update.message ?: "Checks GitHub for stable releases every 12 hours. Android installs updates while keeping your files and settings.", style = MaterialTheme.typography.bodySmall, color = a.inkMuted)
                        if (update.release != null && !update.downloading && !update.ready) AuroraButton("Download update · ${app.quantashare.android.util.FileRules.size(update.release.bytes)}", actions.downloadUpdate, Modifier.fillMaxWidth().testTag("updates.download"), height = 50.dp, colors = listOf(a.mint, a.sky, a.iris))
                        if (update.ready) AuroraButton("Install update", actions.installUpdate, Modifier.fillMaxWidth().testTag("updates.install"), height = 50.dp, colors = listOf(a.mint, a.sky, a.iris))
                        if (update.release?.notes?.isNotBlank() == true) Text(update.release.notes.take(1500), style = MaterialTheme.typography.bodySmall, color = a.inkMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            QuietButton(if (update.checking) "Checking GitHub…" else "Check for updates", actions.checkUpdate, Modifier.testTag("updates.check"), enabled = !update.checking)
                            QuietButton("Update notifications", actions.updateNotifications, color = a.inkMuted)
                        }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("A little more peace of mind")
                SettingsGroup {
                    SettingSwitch("App lock", if (canLock) "Unlock with biometrics or your device screen lock." else "Set a device screen lock to enable this.", QuantaIcons.Lock, a.mint, preferences.appLock, actions.appLock, enabled = canLock || preferences.appLock, tag = "settings.appLock")
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("Transfer your way")
                SettingsGroup {
                    SettingSwitch("Unmetered network only", "Wait for Wi-Fi or another unmetered connection.", QuantaIcons.Wifi, a.sky, preferences.wifiOnly, { value -> actions.preferences { it.copy(wifiOnly = value) } }, tag = "settings.wifi")
                    GroupDivider()
                    SettingSwitch("One link for a batch", "Group selected files into a swipeable collection.", QuantaIcons.Library, a.iris, preferences.batchUpload, { value -> actions.preferences { it.copy(batchUpload = value) } }, tag = "settings.batch")
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("The details matter")
                SettingsGroup {
                    SettingLink("About Quanta Share", "Built for the small effort in big moments.", QuantaIcons.Info, a.iris, { info("about") })
                    GroupDivider()
                    SettingLink("Privacy & content policy", "How files, links, and local history work.", QuantaIcons.Shield, a.mint, { info("privacy") })
                    GroupDivider()
                    SettingLink("Developer docs", "The public API, explained.", QuantaIcons.Code, a.sky, { actions.docs("docs") })
                    GroupDivider()
                    SettingLink("Support & report misuse", "Help keep sharing useful for everyone.", QuantaIcons.Info, a.amber, { actions.report(null) })
                }
            }
        }
        item {
            SettingsGroup {
                SettingLink("Clear local history", if (canClear) "Remove saved links and transfer history on this device." else "Finish or cancel uploads before clearing history.", QuantaIcons.Delete, MaterialTheme.colorScheme.error, reset, enabled = canClear)
            }
        }
        if (signedIn) item {
            SoftButton(if (authLoading) "Signing out…" else "Sign out", actions.signOut, Modifier.fillMaxWidth().testTag("profile.signOut"), icon = QuantaIcons.SignOut, accent = a.inkMuted, enabled = !authLoading, loading = authLoading)
        }
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(app.quantashare.android.R.drawable.ic_quanta_mark), null, Modifier.size(34.dp))
                Text("Less friction. More connection.", style = MaterialTheme.typography.titleSmall, color = a.ink)
                Text("Version ${BuildConfig.VERSION_NAME} · A project from Quanta Labs", style = MaterialTheme.typography.bodySmall, color = a.inkMuted)
            }
        }
    }
    if (editName) AuroraDialog({ editName = false }, "Your display name", QuantaIcons.Edit, a.coral,
        body = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Choose the name shown on your profile and new shared links.", style = MaterialTheme.typography.bodyMedium, color = a.inkMuted)
                OutlinedTextField(name, { name = it.take(80) }, Modifier.fillMaxWidth().testTag("profile.name"), label = { Text("Display name") }, singleLine = true, shape = RoundedCornerShape(18.dp), colors = auroraFieldColors(a.coral))
            }
        },
        actions = {
            AuroraButton("Save name", { actions.saveProfile(name.trim()); editName = false }, Modifier.fillMaxWidth(), enabled = name.isNotBlank(), height = 50.dp)
            QuietButton("Cancel", { editName = false }, Modifier.fillMaxWidth(), color = a.inkMuted)
        })
}

/** A miniature of each theme, so the choice is seen rather than read. */
@Composable private fun ThemeOption(theme: AppTheme, selected: Boolean, modifier: Modifier, choose: () -> Unit) {
    val a = LocalAurora.current
    val motion = LocalMotion.current
    val source = remember { MutableInteractionSource() }
    val edge by animateColorAsState(if (selected) a.iris else a.hairline, tween(if (motion == 0) 0 else 240), label = "Theme edge")
    val width by animateDpAsState(if (selected) 2.dp else 1.dp, tween(if (motion == 0) 0 else 240), label = "Theme edge width")
    val shape = RoundedCornerShape(22.dp)
    val (paper, ink) = when (theme) { AppTheme.LIGHT -> Color(0xFFF7F5F2) to Color(0xFF16121F); AppTheme.OLED -> Color.Black to Color(0xFFF5F2FB); AppTheme.SYSTEM -> Color(0xFF7A7488) to Color.White }
    Column(modifier.pressSpring(source).clip(shape).background(a.glass).border(width, edge, shape)
        .selectable(selected, interactionSource = source, indication = ripple(color = a.iris), role = Role.RadioButton, onClick = choose)
        .testTag("settings.theme.${theme.name.lowercase()}").padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(15.dp))
            .background(if (theme == AppTheme.SYSTEM) Brush.horizontalGradient(0f to Color(0xFFF7F5F2), .5f to Color(0xFFF7F5F2), .5f to Color.Black, 1f to Color.Black) else Brush.linearGradient(listOf(paper, paper)))
            .border(1.dp, a.hairline, RoundedCornerShape(15.dp)).padding(8.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(width = 28.dp, height = 6.dp).clip(PillShape).background(Brush.linearGradient(a.signatureColors)))
                Box(Modifier.size(width = 40.dp, height = 4.dp).clip(PillShape).background(ink.copy(alpha = .35f)))
                Box(Modifier.size(width = 22.dp, height = 4.dp).clip(PillShape).background(ink.copy(alpha = .2f)))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(when (theme) { AppTheme.SYSTEM -> QuantaIcons.System; AppTheme.LIGHT -> QuantaIcons.Sun; AppTheme.OLED -> QuantaIcons.Moon }, null, Modifier.size(15.dp), tint = if (selected) a.iris else a.inkMuted)
            Text(when (theme) { AppTheme.SYSTEM -> "Device"; AppTheme.LIGHT -> "Light"; AppTheme.OLED -> "OLED" }, style = MaterialTheme.typography.labelLarge, color = if (selected) a.ink else a.inkMuted)
        }
    }
}

@Composable private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), content = content)
}
@Composable private fun GroupDivider() {
    Box(Modifier.fillMaxWidth().padding(start = 70.dp).height(1.dp).background(LocalAurora.current.hairline))
}
@Composable private fun SettingSwitch(title: String, description: String, icon: ImageVector, accent: Color, value: Boolean, change: (Boolean) -> Unit, enabled: Boolean = true, tag: String) {
    val a = LocalAurora.current
    Row(Modifier.fillMaxWidth().toggleable(value, enabled = enabled, role = Role.Switch, onValueChange = change).testTag(tag).padding(horizontal = 16.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        GlowIcon(icon, if (enabled) accent else a.inkFaint, size = 40.dp, iconSize = 19.dp, corner = 13.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (enabled) a.ink else a.inkFaint)
            Text(description, style = MaterialTheme.typography.bodySmall, color = a.inkMuted)
        }
        Switch(value, onCheckedChange = null, enabled = enabled, colors = auroraSwitchColors(accent))
    }
}
@Composable private fun SettingLink(title: String, description: String, icon: ImageVector, accent: Color, click: () -> Unit, enabled: Boolean = true) {
    val a = LocalAurora.current
    val source = remember { MutableInteractionSource() }
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(source, ripple(color = accent), enabled = enabled, role = Role.Button, onClick = click)
        .padding(horizontal = 16.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        GlowIcon(icon, if (enabled) accent else a.inkFaint, size = 40.dp, iconSize = 19.dp, corner = 13.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (enabled) a.ink else a.inkFaint)
            Text(description, style = MaterialTheme.typography.bodySmall, color = a.inkMuted)
        }
        Icon(QuantaIcons.Chevron, null, Modifier.size(17.dp), tint = if (enabled) accent else a.inkFaint)
    }
}

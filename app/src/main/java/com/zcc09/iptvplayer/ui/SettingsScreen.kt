package com.zcc09.iptvplayer.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zcc09.iptvplayer.BuildConfig
import com.zcc09.iptvplayer.R
import com.zcc09.iptvplayer.core.AppUiMode
import com.zcc09.iptvplayer.core.BackupCodec
import com.zcc09.iptvplayer.core.CastMode
import com.zcc09.iptvplayer.core.L10n
import com.zcc09.iptvplayer.core.Net
import com.zcc09.iptvplayer.core.PlayUpdate
import com.zcc09.iptvplayer.core.RelayManager
import com.zcc09.iptvplayer.core.RelayStatus
import com.zcc09.iptvplayer.core.Repo
import com.zcc09.iptvplayer.core.SpeedTest
import com.zcc09.iptvplayer.core.Updater
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.zcc09.iptvplayer.core.ThemePrefs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val currentLang by L10n.tag.collectAsState()
    val castMode by Repo.castMode.collectAsState()
    val uiMode by Repo.uiMode.collectAsState()
    val usePreviewPane by Repo.previewPane.collectAsState()
    val epgWindow by Repo.epgWindowHours.collectAsState()
    val epgNowPlaying by Repo.epgNowPlaying.collectAsState()
    val themeStyle by ThemePrefs.style.collectAsState()
    val playlists by Repo.playlists.collectAsState()
    var userAgent by remember { mutableStateOf(Repo.userAgent) }
    var relayStatus by remember { mutableStateOf(RelayManager.status()) }
    var backupNote by remember { mutableStateOf<String?>(null) }
    var speedBusy by remember { mutableStateOf<String?>(null) }
    var speedResults by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    // Backup goes through the system file picker: no storage permission, and the
    // user decides where the file lives (Drive, a USB stick, Downloads).
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) {
            backupNote = context.getString(R.string.settings_export_cancelled)
            return@rememberLauncherForActivityResult
        }
        val doc = Repo.backupDoc()
        val result = runCatching {
            context.contentResolver.openOutputStream(uri)?.use {
                it.write(BackupCodec.encode(doc).toByteArray())
            } ?: error("the chosen file could not be opened")
        }
        backupNote = result.fold(
            onSuccess = {
                context.getString(R.string.settings_backup_written, BackupCodec.summary(doc))
            },
            onFailure = {
                context.getString(R.string.settings_export_failed, it.message ?: "")
            }
        )
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) {
            backupNote = context.getString(R.string.settings_import_cancelled)
            return@rememberLauncherForActivityResult
        }
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
        val doc = text?.let { BackupCodec.decode(it) }
        if (doc == null) {
            backupNote = context.getString(R.string.settings_not_backup)
        } else {
            Repo.restore(doc)
            // Channel lists are not carried in a backup; fetch them again.
            doc.playlists.forEach { Repo.refreshAsync(it.id) }
            backupNote = context.getString(
                R.string.settings_restored,
                BackupCodec.summary(doc)
            )
        }
    }

    fun refreshRelayStatus() {
        relayStatus = RelayManager.status()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = { Nav.pop() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            // Language: two equal-weighted choices, matching the interface row below.
            Text(
                stringResource(R.string.settings_language),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                L10n.languages.forEach { language ->
                    FilterChip(
                        selected = currentLang == language.tag,
                        onClick = { L10n.apply(context, language.tag) },
                        label = { Text(language.label) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            Text(
                stringResource(R.string.settings_interface),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.settings_interface_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            // One row of equal thirds. Long labels ("Android TV & Remote") used to
            // wrap the third chip onto its own line, which read as an accident.
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = uiMode == AppUiMode.AUTO,
                    onClick = {
                        Repo.setUiMode(AppUiMode.AUTO)
                        Repo.postStatus(context.getString(R.string.settings_mode_auto_status))
                    },
                    label = { Text(stringResource(R.string.settings_mode_auto)) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = uiMode == AppUiMode.TV,
                    onClick = {
                        Repo.setUiMode(AppUiMode.TV)
                        Repo.postStatus(context.getString(R.string.settings_mode_tv_status))
                    },
                    label = { Text(stringResource(R.string.settings_mode_tv)) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = uiMode == AppUiMode.MOBILE,
                    onClick = {
                        Repo.setUiMode(AppUiMode.MOBILE)
                        Repo.postStatus(context.getString(R.string.settings_mode_touch_status))
                    },
                    label = { Text(stringResource(R.string.settings_mode_touch)) },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.settings_preview_pane),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        stringResource(R.string.settings_preview_pane_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = usePreviewPane,
                    onCheckedChange = { Repo.setPreviewPane(it) }
                )
            }

            Spacer(Modifier.height(18.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            Text(
                stringResource(R.string.settings_appearance),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.settings_appearance_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.settings_theme_bg),
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                BACKGROUNDS.forEach { option ->
                    Swatch(
                        color = option.color,
                        label = stringResource(option.label),
                        selected = (themeStyle.bg ?: DEFAULT_BACKGROUND) == option.color,
                        onClick = { ThemePrefs.setBackground(option.color) }
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                stringResource(R.string.settings_theme_accent),
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                ACCENTS.forEach { option ->
                    Swatch(
                        color = option.color,
                        label = stringResource(option.label),
                        selected = (themeStyle.accent ?: DEFAULT_ACCENT) == option.color,
                        onClick = { ThemePrefs.setAccent(option.color) }
                    )
                }
            }
            if (themeStyle.isCustom) {
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = {
                    ThemePrefs.reset()
                    Repo.postStatus(context.getString(R.string.settings_theme_reset_status))
                }) { Text(stringResource(R.string.settings_theme_reset)) }
            }

            Spacer(Modifier.height(18.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            Text(
                stringResource(R.string.settings_guide),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.settings_guide_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf(
                    2 to stringResource(R.string.settings_guide_hours_2),
                    4 to stringResource(R.string.settings_guide_hours_4),
                    6 to stringResource(R.string.settings_guide_hours_6)
                ).forEach { (hours, label) ->
                    FilterChip(
                        selected = epgWindow == hours,
                        onClick = { Repo.setEpgWindowHours(hours) },
                        label = { Text(label) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.settings_now_playing),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        stringResource(R.string.settings_now_playing_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = epgNowPlaying,
                    onCheckedChange = { Repo.setEpgNowPlaying(it) }
                )
            }

            Spacer(Modifier.height(22.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            Text(
                stringResource(R.string.settings_playback),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = userAgent,
                onValueChange = { userAgent = it },
                label = { Text(stringResource(R.string.settings_user_agent)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.settings_user_agent_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                Repo.setUserAgent(userAgent)
                Repo.postStatus(context.getString(R.string.settings_user_agent_saved))
            }) { Text(stringResource(R.string.settings_user_agent_save)) }

            Spacer(Modifier.height(22.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            val keepRecording by Repo.keepRecording.collectAsState()
            Text(
                stringResource(R.string.settings_recording),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.settings_keep_recording),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        stringResource(R.string.settings_keep_recording_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = keepRecording,
                    onCheckedChange = {
                        Repo.setKeepRecording(it)
                        Repo.postStatus(
                            context.getString(
                                if (it) R.string.settings_keep_recording_on
                                else R.string.settings_keep_recording_off
                            )
                        )
                    }
                )
            }

            Spacer(Modifier.height(22.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            Text(
                stringResource(R.string.settings_casting),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.settings_casting_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = castMode == CastMode.AUTO,
                    onClick = { Repo.setCastMode(CastMode.AUTO) },
                    label = { Text(stringResource(R.string.settings_cast_auto)) }
                )
                FilterChip(
                    selected = castMode == CastMode.DIRECT,
                    onClick = { Repo.setCastMode(CastMode.DIRECT) },
                    label = { Text(stringResource(R.string.settings_cast_direct)) }
                )
                FilterChip(
                    selected = castMode == CastMode.RELAY,
                    onClick = { Repo.setCastMode(CastMode.RELAY) },
                    label = { Text(stringResource(R.string.settings_cast_relay)) }
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.settings_relay_line, RelayStatus.describe(relayStatus)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(
                    R.string.settings_phone_address,
                    Net.lanIp() ?: stringResource(R.string.settings_not_on_wifi)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Row {
                TextButton(onClick = { refreshRelayStatus() }) {
                    Text(stringResource(R.string.settings_refresh_status))
                }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = {
                    RelayManager.stop()
                    refreshRelayStatus()
                    Repo.postStatus(context.getString(R.string.settings_relay_stopped))
                }) { Text(stringResource(R.string.settings_stop_relay)) }
            }

            Spacer(Modifier.height(22.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            Text(
                stringResource(R.string.settings_playlists),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(6.dp))
            Text(
                pluralStringResource(
                    R.plurals.playlists_saved,
                    playlists.size,
                    L10n.num(playlists.size)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                Repo.postStatus(context.getString(R.string.settings_refresh_all_status))
                Repo.refreshAllAsync()
            }) { Text(stringResource(R.string.settings_refresh_all)) }

            Spacer(Modifier.height(22.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            Text(
                stringResource(R.string.settings_updates),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(
                    if (BuildConfig.SELF_UPDATE) R.string.settings_updates_self
                    else R.string.settings_updates_play,
                    BuildConfig.VERSION_NAME
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                if (BuildConfig.SELF_UPDATE) {
                    scope.launch {
                        Repo.postStatus(context.getString(R.string.settings_checking_github))
                        Updater.checkForUpdate(BuildConfig.VERSION_NAME, isManual = true)
                    }
                } else {
                    Repo.postStatus(context.getString(R.string.settings_checking_play))
                    PlayUpdate.checkAndPrompt(context) { Repo.postStatus(it) }
                }
            }) {
                Text(stringResource(R.string.settings_check_updates))
            }

            Spacer(Modifier.height(22.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            // -------------------------------------------------- speed test
            Text(
                stringResource(R.string.settings_speed),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.settings_speed_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            if (playlists.isEmpty()) {
                Text(
                    stringResource(R.string.settings_add_playlist_first),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            playlists.forEach { pl ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(pl.name, style = MaterialTheme.typography.bodyMedium)
                        // Speed figures are numbers and units only: monospace is
                        // right for figures, never for Arabic prose.
                        Text(
                            speedResults[pl.id] ?: stringResource(R.string.settings_not_tested),
                            style = MaterialTheme.typography.labelMedium
                                .copy(fontFamily = PlexMono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        enabled = speedBusy == null,
                        onClick = {
                            speedBusy = pl.id
                            scope.launch {
                                val result = SpeedTest.run(SpeedTest.targetFor(pl))
                                speedResults = speedResults + (pl.id to SpeedTest.describe(result))
                                speedBusy = null
                            }
                        }
                    ) {
                        Text(
                            if (speedBusy == pl.id) {
                                stringResource(R.string.settings_testing)
                            } else {
                                stringResource(R.string.settings_test)
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            // -------------------------------------------------- guide sources
            Text(
                stringResource(R.string.settings_guide_sources),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.settings_guide_sources_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { Nav.push(Screen.EpgSources) }) {
                    Text(stringResource(R.string.settings_manage_guides))
                }
            }

            Spacer(Modifier.height(22.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            Text(
                stringResource(R.string.settings_backup),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.settings_backup_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { exportLauncher.launch("iptv-player-backup.json") }) {
                    Text(stringResource(R.string.settings_export_backup))
                }
                TextButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
                ) { Text(stringResource(R.string.settings_import_backup)) }
            }
            backupNote?.let {
                Spacer(Modifier.height(6.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(Modifier.height(22.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            Text(
                stringResource(R.string.settings_about),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(
                    R.string.settings_about_text,
                    BuildConfig.VERSION_NAME,
                    L10n.num(BuildConfig.VERSION_CODE)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(40.dp))
        }
    }
}

private data class ColourOption(val color: Int, val label: Int)

private val DEFAULT_BACKGROUND: Int = 0xFF000000.toInt()
private val DEFAULT_ACCENT: Int = 0xFFFF7309.toInt()

/**
 * Background presets, all near-black: the identity is a dark system and a light
 * canvas would leave the fixed ink and hairline tokens unreadable. Each is a
 * hue-tinted black, so the derived surface steps still read.
 */
private val BACKGROUNDS = listOf(
    ColourOption(DEFAULT_BACKGROUND, R.string.settings_theme_bg_oled),
    ColourOption(0xFF0E1014.toInt(), R.string.settings_theme_bg_charcoal),
    ColourOption(0xFF101720.toInt(), R.string.settings_theme_bg_slate),
    ColourOption(0xFF0A1220.toInt(), R.string.settings_theme_bg_navy),
    ColourOption(0xFF141210.toInt(), R.string.settings_theme_bg_warm)
)

/** One accent, eight hues. The theme holds the contrast; the viewer only picks the hue. */
private val ACCENTS = listOf(
    ColourOption(DEFAULT_ACCENT, R.string.settings_theme_ac_amber),
    ColourOption(0xFFFF5C4D.toInt(), R.string.settings_theme_ac_coral),
    ColourOption(0xFFF43F5E.toInt(), R.string.settings_theme_ac_rose),
    ColourOption(0xFFF5A524.toInt(), R.string.settings_theme_ac_gold),
    ColourOption(0xFF22C55E.toInt(), R.string.settings_theme_ac_green),
    ColourOption(0xFF14B8A6.toInt(), R.string.settings_theme_ac_teal),
    ColourOption(0xFF38BDF8.toInt(), R.string.settings_theme_ac_sky),
    ColourOption(0xFF3B82F6.toInt(), R.string.settings_theme_ac_blue)
)

@Composable
private fun Swatch(color: Int, label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color(color))
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                shape = CircleShape
            )
            .semantics { contentDescription = label }
            .clickable { onClick() }
    )
}

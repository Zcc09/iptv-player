package com.zcc09.iptvplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.zcc09.iptvplayer.BuildConfig
import com.zcc09.iptvplayer.R
import com.zcc09.iptvplayer.core.L10n
import com.zcc09.iptvplayer.core.PlayUpdate
import com.zcc09.iptvplayer.core.Repo
import com.zcc09.iptvplayer.core.TvDetector
import com.zcc09.iptvplayer.core.Updater
import com.zcc09.iptvplayer.core.UpdateState
import com.zcc09.iptvplayer.core.VersionTools
import kotlinx.coroutines.delay

@Composable
fun AppRoot() {
    val playRequest by Repo.playRequest.collectAsState()
    val status by Repo.status.collectAsState()
    val uiModePref by Repo.uiMode.collectAsState()
    val usePreviewPane by Repo.previewPane.collectAsState()
    val gamepadActive by TvDetector.gamepadDetected.collectAsState()
    val language by L10n.tag.collectAsState()
    // The wrapped context already reports RTL for Arabic; providing the local
    // explicitly keeps every layout mirrored even if a device lags the flip.
    val layoutDirection = if (L10n.isArabic(language)) LayoutDirection.Rtl else LayoutDirection.Ltr

    val context = LocalContext.current
    val configuration = LocalConfiguration.current

    val isTvMode = remember(configuration, uiModePref, gamepadActive) {
        TvDetector.isTvMode(context, configuration, uiModePref, gamepadActive)
    }
    // Window class + orientation: recomposes on rotate, resize and unfold.
    val adaptive = rememberAdaptive(isTvMode)

    // Commands (UI or debug hooks) ask for a channel to start playing.
    LaunchedEffect(playRequest) {
        val request = playRequest ?: return@LaunchedEffect
        Repo.consumePlayRequest()
        Nav.push(Screen.Player(request.channel, request.urlOverride))
    }

    // Check for updates on startup. Sideloaded builds poll GitHub Releases;
    // the Play build asks Google Play instead (silently, no nagging).
    LaunchedEffect(Unit) {
        if (BuildConfig.SELF_UPDATE) {
            Updater.checkForUpdate(currentVersion = BuildConfig.VERSION_NAME, isManual = false)
        } else {
            PlayUpdate.checkSilently(context) { Repo.postStatus(it) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            when (val screen = Nav.current) {
            is Screen.Home -> {
                if (isTvMode && !adaptive.stacked) {
                    // TV mode forced on a phone-sized window keeps the phone
                    // layout: a 353dp screen cannot carry the ten-foot grid.
                    TvHomeScreen()
                } else {
                    PlaylistsScreen()
                }
            }
            is Screen.PlaylistHome -> ModeScreen(screen.playlistId)
            is Screen.EditPlaylist -> PlaylistEditScreen(screen.playlistId)
            is Screen.Channels -> {
                // Live on a window that can hold both panes is the preview
                // layout; the back arrow returns to the mode chooser.
                if (screen.initialTab == ChannelsTab.LIVE && usePreviewPane && adaptive.twoPane) {
                    TvSplitScreen(screen.playlistId, tenFoot = adaptive.tenFoot, showBack = true)
                } else {
                    ChannelsScreen(screen.playlistId, screen.initialTab)
                }
            }
            is Screen.Player -> PlayerScreen(screen.channel, screen.urlOverride)
            is Screen.Series -> SeriesScreen(screen.playlistId, screen.seriesId, screen.title)
            is Screen.Recordings -> RecordingsScreen()
            is Screen.Settings -> SettingsScreen()
            is Screen.EpgSources -> EpgSourcesScreen()
        }

            UpdateDialog()
        }
        StatusBanner(text = status, modifier = Modifier.align(Alignment.BottomCenter))
    }

    BackHandler(enabled = Nav.canGoBack) { Nav.pop() }
}

@Composable
private fun UpdateDialog() {
    val context = LocalContext.current
    val updateState by Updater.state.collectAsState()

    when (val state = updateState) {
        is UpdateState.Available -> {
            AlertDialog(
                onDismissRequest = { Updater.dismissUpdate() },
                title = { Text(stringResource(R.string.update_available_title, state.info.versionName)) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            text = state.info.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (state.info.apkSize > 0) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(
                                    R.string.update_size,
                                    VersionTools.formatBytes(state.info.apkSize)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (state.info.notes.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.update_release_notes),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(4.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = state.info.notes.trim(),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = { Updater.startDownload(context, state.info) }) {
                        Text(stringResource(R.string.update_download_install))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { Updater.dismissUpdate() }) {
                        Text(stringResource(R.string.update_later))
                    }
                }
            )
        }

        is UpdateState.Downloading -> {
            AlertDialog(
                onDismissRequest = { /* Prevent accidental cancel during download */ },
                title = { Text(stringResource(R.string.update_downloading_title)) },
                text = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    ) {
                        Text(
                            text = if (state.percent >= 0) {
                                "${L10n.num(state.percent)}%"
                            } else {
                                stringResource(R.string.update_downloading)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(12.dp))
                        if (state.percent >= 0) {
                            LinearProgressIndicator(
                                progress = { state.percent / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (state.totalBytes > 0) {
                                "${VersionTools.formatBytes(state.downloadedBytes)} / " +
                                    VersionTools.formatBytes(state.totalBytes)
                            } else {
                                stringResource(
                                    R.string.update_downloaded,
                                    VersionTools.formatBytes(state.downloadedBytes)
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {}
            )
        }

        is UpdateState.ReadyToInstall -> {
            AlertDialog(
                onDismissRequest = { Updater.dismissUpdate() },
                title = { Text(stringResource(R.string.update_ready_title)) },
                text = {
                    Text(stringResource(R.string.update_ready_body))
                },
                confirmButton = {
                    Button(onClick = { Updater.installApk(context, state.apkFile) }) {
                        Text(stringResource(R.string.update_install))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { Updater.dismissUpdate() }) {
                        Text(stringResource(R.string.update_later))
                    }
                }
            )
        }

        is UpdateState.Error -> {
            AlertDialog(
                onDismissRequest = { Updater.dismissUpdate() },
                title = { Text(stringResource(R.string.update_check_title)) },
                text = { Text(state.message) },
                confirmButton = {
                    Button(onClick = { Updater.dismissUpdate() }) {
                        Text(stringResource(R.string.update_ok))
                    }
                }
            )
        }

        else -> {}
    }
}

@Composable
private fun StatusBanner(text: String, modifier: Modifier = Modifier) {
    if (text.isBlank()) return
    LaunchedEffect(text) {
        delay(4500)
        Repo.clearStatus()
    }
    Surface(
        modifier = modifier.padding(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        tonalElevation = 6.dp
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

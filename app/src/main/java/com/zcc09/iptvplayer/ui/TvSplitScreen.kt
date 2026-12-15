package com.zcc09.iptvplayer.ui

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.zcc09.iptvplayer.core.Channel
import com.zcc09.iptvplayer.core.EpgParser
import com.zcc09.iptvplayer.core.EpgStore
import com.zcc09.iptvplayer.core.Repo
import com.zcc09.iptvplayer.player.Playback
import kotlinx.coroutines.delay

/**
 * Wide / TV layout: the list is for browsing, the player is for watching.
 *
 * Left: every channel, D-pad focusable, with a focus bar and a 2dp accent
 * outline on the focused row. Right: a muted preview of the previewed channel,
 * its name, the guide for it underneath, and the stream facts (resolution,
 * frame rate, bitrate, container) below that. OK opens the full player.
 *
 * The preview player is its own ExoPlayer instance so browsing never disturbs a
 * full-screen session, and it stays muted so a preview is not an ambush.
 * [showBack] renders a back affordance in the top-left; [tenFoot] applies the
 * ten-foot type scale and 48dp overscan margins.
 */
@Composable
fun TvSplitScreen(playlistId: String, tenFoot: Boolean = false, showBack: Boolean = false) {
    val channelsMap by Repo.channels.collectAsState()
    val channels = remember(channelsMap, playlistId) { channelsMap[playlistId].orEmpty() }
    val playlist = remember(playlistId) { Repo.playlist(playlistId) }

    var selectedId by rememberSaveable(playlistId) { mutableStateOf<String?>(null) }
    val selected: Channel? = remember(channels, selectedId) {
        channels.firstOrNull { it.id == selectedId } ?: channels.firstOrNull()
    }

    var nowSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    val listState = rememberLazyListState()
    val rowRequester = remember { FocusRequester() }
    val backRequester = remember { FocusRequester() }
    val refreshRequester = remember { FocusRequester() }

    val context = LocalContext.current
    val preview = remember {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            playWhenReady = true
        }
    }
    DisposableEffect(Unit) {
        onDispose { preview.release() }
    }

    // Point the preview at whatever is previewed, without restarting on repaint.
    LaunchedEffect(selected?.id) {
        val channel = selected ?: return@LaunchedEffect
        if (channel.url.isBlank()) return@LaunchedEffect
        preview.setMediaItem(Playback.mediaItem(channel.url, channel.name, channel.logo))
        preview.prepare()
        preview.play()
    }

    // Guide tick, so "now" advances while the screen is open.
    LaunchedEffect(playlistId) {
        while (true) {
            delay(60_000)
            nowSec = System.currentTimeMillis() / 1000
        }
    }

    // Start with the D-pad in the list (on the previewed channel), or on the
    // one action an empty playlist offers.
    LaunchedEffect(channels.isEmpty()) {
        delay(120)
        if (channels.isNotEmpty()) {
            val start = channels.indexOfFirst { it.id == selected?.id }.coerceAtLeast(0)
            runCatching { listState.scrollToItem(start) }
            withFrameNanos { }
            runCatching { rowRequester.requestFocus() }
        } else {
            val target = if (showBack) backRequester else refreshRequester
            runCatching { target.requestFocus() }
        }
    }

    val cs = MaterialTheme.colorScheme
    val outerH = if (tenFoot) TvOverscanH else 16.dp
    val outerV = if (tenFoot) 24.dp else 8.dp

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
            .padding(horizontal = outerH, vertical = outerV)
    ) {
        // ------------------------------------------------------------- channel list
        Column(modifier = Modifier.weight(0.38f).fillMaxHeight()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            ) {
                if (showBack) {
                    TvActionButton(
                        label = "Back",
                        onClick = { Nav.pop() },
                        leadingIcon = Icons.AutoMirrored.Filled.ArrowBack,
                        requester = backRequester,
                        modifier = Modifier.padding(start = 2.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Text(
                    text = playlist?.name ?: "Channels",
                    style = if (tenFoot) TvMetaStyle else MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            if (channels.isEmpty()) {
                Column(modifier = Modifier.fillMaxSize().padding(top = 12.dp)) {
                    Text(
                        text = "No channels in this playlist",
                        style = if (tenFoot) TvTitleStyle else MaterialTheme.typography.titleMedium,
                        color = cs.onSurface,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Text(
                        text = "Refresh the playlist, or go back and pick another one.",
                        style = if (tenFoot) TvBodyStyle else MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 18.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TvActionButton(
                            label = "Refresh now",
                            onClick = {
                                Repo.postStatus("Refreshing ${playlist?.name ?: "playlist"}…")
                                Repo.refreshAsync(playlistId)
                            },
                            primary = true,
                            requester = if (showBack) null else refreshRequester
                        )
                        if (showBack) {
                            TvActionButton(
                                label = "Back to menu",
                                onClick = { Nav.pop() }
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    itemsIndexed(channels, key = { _, c -> c.id }) { _, channel ->
                        SplitChannelRow(
                            channel = channel,
                            tenFoot = tenFoot,
                            selected = channel.id == selected?.id,
                            modifier = if (channel.id == selected?.id) Modifier.focusRequester(rowRequester) else Modifier,
                            onFocus = { selectedId = channel.id },
                            onOpen = { Nav.push(Screen.Player(channel)) }
                        )
                    }
                }
            }
        }

        // ---------------------------------------------------------------- preview
        Column(
            modifier = Modifier
                .weight(0.62f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(start = if (tenFoot) 22.dp else 16.dp, end = if (tenFoot) 2.dp else 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (tenFoot) 0.88f else 1f)
                    .aspectRatio(16f / 9f)
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            keepScreenOn = true
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            player = preview
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                if (selected == null) {
                    Text(
                        text = "Choose a channel to preview it",
                        style = if (tenFoot) TvBodyStyle else MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            Spacer(Modifier.height(if (tenFoot) 12.dp else 10.dp))

            if (selected != null) {
                Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
                    if (selected.number > 0) {
                        Text(
                            text = selected.number.toString(),
                            style = if (tenFoot) TvMonoStyle else MaterialTheme.typography.labelMedium
                                .copy(fontFamily = FontFamily.Monospace),
                            color = cs.primary,
                            maxLines = 1
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        text = selected.name,
                        style = if (tenFoot) TvTitleStyle else MaterialTheme.typography.titleMedium,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (selected.group.isNotBlank()) {
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = selected.group,
                            style = if (tenFoot) TvMetaStyle else MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            NowNextBlock(playlistId = playlistId, channel = selected, nowSec = nowSec, tenFoot = tenFoot)
            Spacer(Modifier.height(10.dp))
            StreamFacts(preview = preview, channel = selected, tenFoot = tenFoot, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            UpNextList(playlistId = playlistId, channel = selected, nowSec = nowSec, tenFoot = tenFoot)
        }
    }
}

/**
 * One row of the channel list: a 4dp accent bar marks the previewed channel,
 * and focus steps the surface up and outlines the row in the accent colour.
 * Nothing scales, so rows never move under the D-pad.
 */
@Composable
private fun SplitChannelRow(
    channel: Channel,
    tenFoot: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onFocus: () -> Unit,
    onOpen: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    TvFocusSurface(
        onClick = onOpen,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = if (tenFoot) 56.dp else 44.dp),
        restColor = if (selected) cs.surfaceVariant else Color.Transparent,
        focusedColor = cs.surfaceContainerHighest,
        restBorder = Color.Transparent,
        onFocusChange = { if (it) onFocus() }
    ) { focused ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (tenFoot) 12.dp else 10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(if (tenFoot) 30.dp else 20.dp)
                    .background(
                        when {
                            focused -> cs.primary
                            selected -> cs.primary.copy(alpha = 0.45f)
                            else -> Color.Transparent
                        }
                    )
            )
            Spacer(Modifier.width(12.dp))
            if (channel.number > 0) {
                Text(
                    text = channel.number.toString(),
                    style = if (tenFoot) TvMonoStyle
                    else MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = if (focused) cs.primary else cs.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.width(if (tenFoot) 56.dp else 40.dp)
                )
            }
            Text(
                text = channel.name,
                style = if (tenFoot) TvBodyStrongStyle else MaterialTheme.typography.bodyLarge,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** The rest of the schedule for the previewed channel, filling a tall pane. */
@Composable
private fun UpNextList(playlistId: String, channel: Channel?, nowSec: Long, tenFoot: Boolean) {
    val epgCache by EpgStore.flow(playlistId).collectAsState()
    val stamp = epgCache?.fetchedAt
    val upcoming = remember(channel?.id, nowSec, stamp) {
        channel?.let { EpgStore.programsOf(EpgStore.flow(playlistId).value, it) }
            ?.filter { it.startEpochSec > nowSec }
            ?.take(if (tenFoot) 4 else 6)
            .orEmpty()
    }
    if (upcoming.isEmpty()) {
        // A provider without a guide is normal; say so instead of leaving a void.
        Text(
            text = "No schedule for this channel",
            style = if (tenFoot) TvMetaStyle else MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    Text(
        text = "Up next",
        style = if (tenFoot) TvMetaStrongStyle else MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(6.dp))
    Column(Modifier.fillMaxWidth()) {
        upcoming.forEach { program ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = if (tenFoot) 6.dp else 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = EpgParser.formatHm(program.startEpochSec),
                    style = if (tenFoot) TvMonoStyle
                    else MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(if (tenFoot) 64.dp else 58.dp)
                )
                Text(
                    text = program.title.ifBlank { "—" },
                    style = if (tenFoot) TvBodyStyle else MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** The guide for the previewed channel: what is on now, what is next. */
@Composable
private fun NowNextBlock(playlistId: String, channel: Channel?, nowSec: Long, tenFoot: Boolean) {
    val epgCache by EpgStore.flow(playlistId).collectAsState()
    val stamp = epgCache?.fetchedAt
    val now = remember(channel?.id, nowSec, stamp) {
        channel?.let { EpgStore.nowProgram(playlistId, it, nowSec) }
    }
    val next = remember(channel?.id, nowSec, stamp) {
        channel?.let { EpgStore.nextProgram(playlistId, it, nowSec) }
    }
    val cs = MaterialTheme.colorScheme
    val labelStyle = if (tenFoot) TvMetaStrongStyle else MaterialTheme.typography.labelMedium
    val nowStyle = if (tenFoot) TvBodyStrongStyle else MaterialTheme.typography.titleMedium
    val nextStyle = if (tenFoot) TvBodyStyle else MaterialTheme.typography.bodyMedium
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = "Now",
            style = labelStyle,
            color = cs.primary
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = now?.title?.takeIf { it.isNotBlank() } ?: "No guide data for this channel",
            style = nowStyle,
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Next",
            style = labelStyle,
            color = cs.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = next?.title?.takeIf { it.isNotBlank() } ?: "—",
            style = nextStyle,
            color = cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * What the stream actually is: resolution, frame rate, bitrate and container.
 * Polled because these arrive after the first frames decode.
 */
@Composable
private fun StreamFacts(
    preview: ExoPlayer,
    channel: Channel?,
    tenFoot: Boolean,
    modifier: Modifier = Modifier
) {
    var facts by remember { mutableStateOf("Connecting…") }
    LaunchedEffect(channel?.id) {
        while (true) {
            val size = preview.videoSize
            val format = preview.videoFormat
            val parts = buildList {
                if (size.width > 0 && size.height > 0) add("${size.width}×${size.height}")
                format?.frameRate?.takeIf { it > 0 }?.let { add("${it.toInt()} fps") }
                format?.bitrate?.takeIf { it > 0 }?.let { add("${it / 1000} kbps") }
                val container = when {
                    channel == null -> null
                    channel.url.contains(".m3u8", true) -> "HLS"
                    channel.url.contains(".mkv", true) -> "MKV"
                    channel.url.contains(".mp4", true) -> "MP4"
                    else -> "TS"
                }
                container?.let { add(it) }
            }
            facts = if (parts.isEmpty()) "Connecting…" else parts.joinToString("  ·  ")
            delay(1_000)
        }
    }
    Text(
        text = facts,
        style = if (tenFoot) TvMonoStyle
        else MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

package com.zcc09.iptvplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.zcc09.iptvplayer.R
import com.zcc09.iptvplayer.core.Channel
import com.zcc09.iptvplayer.core.EpgStore
import com.zcc09.iptvplayer.core.L10n
import com.zcc09.iptvplayer.core.PlaylistType
import com.zcc09.iptvplayer.core.Repo
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelsScreen(playlistId: String, initialTab: ChannelsTab = ChannelsTab.LIVE) {
    val playlist = remember(playlistId) { Repo.playlist(playlistId) }
    val context = LocalContext.current
    val channelsMap by Repo.channels.collectAsState()
    val favorites by Repo.favorites.collectAsState()
    val busy by Repo.busy.collectAsState()

    // Xtream accounts expose films and series; a plain M3U link has no VOD API.
    // Recordings are global, so the tab row shows for every playlist.
    val vodAvailable = remember(playlistId) { Repo.supportsVod(playlistId) }
    val epgAvailable = remember(playlistId) { Repo.hasEpg(playlistId) }
    var tab by remember(playlistId) { mutableStateOf(initialTab) }

    // Films, series and recordings live in their own screen tree; the live list
    // below is only rendered for the Live tab.
    if (tab != ChannelsTab.LIVE) {
        VodScreen(playlistId, tab, vodAvailable, epgAvailable) { tab = it }
        return
    }

    val all = channelsMap[playlistId].orEmpty()
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf<String?>(null) }
    var favoritesOnly by remember { mutableStateOf(false) }

    val groups = remember(all) {
        all.map { it.group }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val shown = remember(all, query, group, favoritesOnly, favorites) {
        all.asSequence()
            // Searching is a question about every channel; keeping the group
            // filter on makes an existing channel look missing.
            .filter { query.isNotBlank() || group == null || it.group == group }
            .filter { !favoritesOnly || favorites.contains(it.id) }
            .filter {
                query.isBlank() ||
                    it.name.contains(query, ignoreCase = true) ||
                    it.group.contains(query, ignoreCase = true)
            }
            .toList()
    }

    // EPG: refresh the guide when stale and tick a clock so now-playing
    // titles advance on their own (M3U playlists never carry a guide).
    val showNowPlaying by Repo.epgNowPlaying.collectAsState()
    var epgNowSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(playlistId) {
        playlist?.let { EpgStore.refresh(it) }
        while (true) {
            delay(60_000)
            epgNowSec = System.currentTimeMillis() / 1000
        }
    }

    val refreshing = busy.contains(playlistId)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(playlist?.name ?: stringResource(R.string.channels_title_fallback))
                },
                navigationIcon = {
                    IconButton(onClick = { Nav.pop() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    if (refreshing) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.width(20.dp).height(20.dp).padding(end = 4.dp)
                        )
                    }
                    IconButton(onClick = {
                        Repo.postStatus(
                            playlist?.name?.let {
                                context.getString(R.string.channels_status_refreshing, it)
                            } ?: context.getString(R.string.channels_status_refreshing_generic)
                        )
                        Repo.refreshAsync(playlistId)
                    }) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.cd_refresh)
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
        ) {
            VodTabRow(selected = tab, showVodTabs = vodAvailable, showGuide = epgAvailable, onSelect = { tab = it })
            // A plain M3U link carries live channels only - a panel with a full
            // catalogue then looks live-only here. Say why instead of silently
            // hiding the tabs.
            if (!vodAvailable && playlist?.type == PlaylistType.M3U) {
                Text(
                    stringResource(R.string.channels_m3u_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.channels_search)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                Icons.Default.Clear,
                                contentDescription = stringResource(R.string.cd_clear)
                            )
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = favoritesOnly,
                        onClick = { favoritesOnly = !favoritesOnly },
                        // Heart, not a star: the row toggle below is a heart, and
                        // one concept gets one icon.
                        label = { Text(stringResource(R.string.channels_favourites)) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (favoritesOnly) {
                                    Icons.Default.Favorite
                                } else {
                                    Icons.Default.FavoriteBorder
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
                if (groups.isNotEmpty()) {
                    item {
                        FilterChip(
                            selected = group == null,
                            onClick = { group = null },
                            label = {
                                Text(stringResource(R.string.channels_all, L10n.num(all.size)))
                            }
                        )
                    }
                    items(groups, key = { it }) { g ->
                        FilterChip(
                            selected = group == g,
                            onClick = { group = if (group == g) null else g },
                            label = { Text(g) }
                        )
                    }
                }
            }

            // Counts carry Western digits (L10n.num): a %d placeholder formatted
            // with the Arabic locale could otherwise shape them as ٠١٢٣.
            val countText = if (shown.size == all.size) {
                // "24 of 24" is noise when nothing is filtered out.
                pluralStringResource(R.plurals.channel_count, all.size, L10n.num(all.size))
            } else {
                stringResource(
                    R.string.channels_count_filtered,
                    L10n.num(shown.size),
                    L10n.num(all.size)
                )
            }
            val updatedText = playlist?.lastRefresh?.takeIf { it > 0 }?.let { millis ->
                "  ·  " + stringResource(R.string.channels_updated, formatTime(millis))
            }.orEmpty()
            Text(
                text = countText + updatedText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )

            if (all.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        stringResource(R.string.channels_empty_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        playlist?.lastError?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.channels_empty_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (playlist?.lastError.isNullOrBlank()) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                    Spacer(Modifier.height(14.dp))
                    TextButton(onClick = { Repo.refreshAsync(playlistId) }) {
                        Text(stringResource(R.string.channels_refresh_now))
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    // clears the system gesture bar, which was clipping the last row
                    contentPadding = PaddingValues(bottom = 32.dp)
                ) {
                    items(shown, key = { it.id }) { channel ->
                        val nowPlaying =
                            if (showNowPlaying && (channel.epgId.isNotEmpty() || channel.streamId > 0)) {
                                EpgStore.nowProgram(playlistId, channel, epgNowSec)?.title
                            } else {
                                null
                            }
                        ChannelRow(
                            channel = channel,
                            favorite = favorites.contains(channel.id),
                            nowPlaying = nowPlaying,
                            onToggleFavorite = { Repo.toggleFavorite(channel.id) },
                            onPlay = { Nav.push(Screen.Player(channel)) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelRow(
    channel: Channel,
    favorite: Boolean,
    nowPlaying: String? = null,
    onToggleFavorite: () -> Unit,
    onPlay: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onPlay() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RemoteImage(
            url = channel.logo,
            contentDescription = channel.name,
            size = 44.dp,
            modifier = Modifier.background(MaterialTheme.colorScheme.surface)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Channel numbers come from tvg-chno / Xtream num: they are what
                // a remote types, so show them instead of hiding them.
                if (channel.number > 0) {
                    // Channel numbers are figures: monospace is right here (and
                    // only here - Arabic text must never be forced into monospace).
                    // Western digits keep the number typeable on a remote.
                    Text(
                        text = L10n.num(channel.number),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = PlexMono
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .width(34.dp)
                            .padding(end = 6.dp)
                    )
                }
                Text(channel.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
            }
            nowPlaying?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }
            if (channel.group.isNotBlank()) {
                Text(
                    channel.group,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = stringResource(
                    if (favorite) {
                        R.string.channels_cd_remove_favourite
                    } else {
                        R.string.channels_cd_add_favourite
                    }
                ),
                tint = if (favorite) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        Icon(
            Icons.Default.PlayArrow,
            contentDescription = stringResource(R.string.cd_play),
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

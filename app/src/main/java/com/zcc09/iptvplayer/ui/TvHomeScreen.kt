package com.zcc09.iptvplayer.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zcc09.iptvplayer.core.Channel
import com.zcc09.iptvplayer.core.EpgStore
import com.zcc09.iptvplayer.core.Playlist
import com.zcc09.iptvplayer.core.Repo
import com.zcc09.iptvplayer.core.WatchHistory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private const val RAIL_LIVE = "live"
private const val RAIL_GUIDE = "guide"
private const val RAIL_PLAYLIST_PREFIX = "pl:"

private const val ROW_CHANNELS = "channels"
private const val ROW_FAVOURITES = "favourites"
private const val ROW_RESUME = "resume"

private const val KEY_CHANNELS = "channels"
private const val KEY_FAVOURITES = "favourites"
private const val KEY_RESUME = "resume"

/** One line of the left rail: a destination, an action, a playlist, or a label. */
private data class TvRailEntry(
    val id: String,
    val label: String,
    val detail: String? = null,
    val header: Boolean = false
)

/**
 * 10-foot (Android TV / remote) home.
 *
 * Left: a persistent rail (Live TV, Movies, Shows, TV guide, Recordings,
 * Refresh, Settings, and other playlists). Right: a hero block that follows
 * focus, then horizontal shelves (channels, favourites, continue watching).
 *
 * Focus model:
 * - the rail is the anchor; Right from "Live TV" enters the shelf it was last
 *   on, at the card that was last focused (remembered per row across visits);
 * - Left on the first card of a row returns to the rail;
 * - OK plays (or activates) and Y toggles the favourite, so nothing is
 *   long-press-only;
 * - Back from content returns to the rail, Back from the rail leaves the screen.
 */
@Composable
fun TvHomeScreen() {
    val playlists by Repo.playlists.collectAsState()
    val channelsMap by Repo.channels.collectAsState()
    val favorites by Repo.favorites.collectAsState()
    val busy by Repo.busy.collectAsState()
    val history by WatchHistory.items.collectAsState()

    val context = LocalContext.current

    // ------------------------------------------------------------------ data
    var selectedPlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    val playlist: Playlist? = playlists.firstOrNull { it.id == selectedPlaylistId } ?: playlists.firstOrNull()
    val playlistId = playlist?.id.orEmpty()
    val channelList = remember(channelsMap, playlistId) { channelsMap[playlistId].orEmpty() }
    val isBusy = busy.contains(playlistId)
    val favouriteChannels = remember(channelList, favorites) {
        channelList.filter { favorites.contains(it.id) }
    }
    val resumeEntries = remember(history, playlistId) {
        history.filter {
            it.playlistId == playlistId && WatchHistory.shouldResume(it.positionMs, it.durationMs)
        }
    }
    val vodAvailable = remember(playlist) { playlist != null && Repo.supportsVod(playlist.id) }
    val guideAvailable = remember(playlist) { playlist != null && Repo.hasEpg(playlist.id) }

    // ------------------------------------------------------- remembers (per playlist)
    var guideMode by rememberSaveable(playlistId) { mutableStateOf(false) }
    var channelIndex by rememberSaveable(playlistId) { mutableStateOf(0) }
    var favouriteIndex by rememberSaveable(playlistId) { mutableStateOf(0) }
    var resumeIndex by rememberSaveable(playlistId) { mutableStateOf(0) }
    var lastRow by rememberSaveable(playlistId) { mutableStateOf(ROW_CHANNELS) }
    var heroKey by rememberSaveable(playlistId) { mutableStateOf("") }

    // Focus bookkeeping: is the D-pad in the rail or in the content?
    var inContent by remember { mutableStateOf(false) }
    var contentFocusTick by remember { mutableStateOf(0) }

    val showingGuide = guideMode && guideAvailable
    val chIdx = channelIndex.coerceIn(0, maxOf(0, channelList.lastIndex))
    val favIdx = favouriteIndex.coerceIn(0, maxOf(0, favouriteChannels.lastIndex))
    val resIdx = resumeIndex.coerceIn(0, maxOf(0, resumeEntries.lastIndex))

    val noticeVisible = playlist != null && channelList.isNotEmpty() && playlist.lastError.isNotBlank()

    val sectionKeys: List<String> = buildList {
        if (channelList.isNotEmpty()) add(KEY_CHANNELS)
        if (favouriteChannels.isNotEmpty()) add(KEY_FAVOURITES)
        if (resumeEntries.isNotEmpty()) add(KEY_RESUME)
    }

    // The hero follows whatever card has focus. A channel, or a film left part-way.
    val heroResume: WatchHistory.Entry? =
        if (heroKey.startsWith("r:")) resumeEntries.firstOrNull { it.key == heroKey.removePrefix("r:") } else null
    val heroChannel: Channel? = remember(heroKey, channelList, chIdx, heroResume) {
        if (heroResume != null) null
        else channelList.firstOrNull { it.id == heroKey.removePrefix("c:") }
            ?: channelList.getOrNull(chIdx)
            ?: channelList.firstOrNull()
    }

    // ------------------------------------------------------------------ clocks
    var clock by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        while (true) {
            clock = fmt.format(Date())
            delay(15_000)
        }
    }

    var nowSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    val epgCache by EpgStore.flow(playlistId).collectAsState()
    val epgStamp = epgCache?.fetchedAt
    LaunchedEffect(playlistId) {
        val p = playlist
        if (p != null && Repo.hasEpg(p.id)) runCatching { EpgStore.refresh(p) }
        while (true) {
            delay(30_000)
            nowSec = System.currentTimeMillis() / 1000
        }
    }

    val heroNow = remember(heroChannel?.id, nowSec, epgStamp) {
        heroChannel?.let { EpgStore.nowProgram(playlistId, it, nowSec) }
    }
    val heroNext = remember(heroChannel?.id, nowSec, epgStamp) {
        heroChannel?.let { EpgStore.nextProgram(playlistId, it, nowSec) }
    }
    val heroSchedule: String = when {
        heroChannel == null -> ""
        heroNext != null -> {
            val nowTitle = heroNow?.title?.takeIf { it.isNotBlank() }
            if (nowTitle != null) "Now  $nowTitle   ·   Next  ${heroNext.title}"
            else "Next  ${heroNext.title}"
        }
        heroNow != null -> "Now  ${heroNow.title}"
        else -> "No guide data for this channel"
    }

    // -------------------------------------------------------------- requesters
    val railRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val contentState = rememberLazyListState()
    val channelsState = rememberLazyListState()
    val favouritesState = rememberLazyListState()
    val resumeState = rememberLazyListState()
    val channelsRequester = remember { FocusRequester() }
    val favouritesRequester = remember { FocusRequester() }
    val resumeRequester = remember { FocusRequester() }
    val heroPlayRequester = remember { FocusRequester() }
    val emptyPrimaryRequester = remember { FocusRequester() }
    val addPlaylistRequester = remember { FocusRequester() }

    // ------------------------------------------------------------ rail / focus
    fun focusRail() {
        val target = if (showingGuide) RAIL_GUIDE else RAIL_LIVE
        val requester = railRequesters[target] ?: railRequesters.values.firstOrNull()
        runCatching { requester?.requestFocus() }
    }

    suspend fun focusShelf(key: String, state: LazyListState, index: Int, requester: FocusRequester) {
        val itemIndex = sectionKeys.indexOf(key)
        if (itemIndex < 0) return
        runCatching { contentState.scrollToItem(itemIndex) }
        delay(32)
        runCatching { state.scrollToItem(index.coerceAtLeast(0)) }
        delay(32)
        withFrameNanos { }
        runCatching { requester.requestFocus() }
    }

    fun focusShelfNow(row: String) {
        lastRow = row
        contentFocusTick += 1
    }

    fun focusHero() {
        runCatching { heroPlayRequester.requestFocus() }
    }

    fun shelfAfter(row: String): String? = when (row) {
        ROW_CHANNELS -> when {
            favouriteChannels.isNotEmpty() -> ROW_FAVOURITES
            resumeEntries.isNotEmpty() -> ROW_RESUME
            else -> null
        }
        ROW_FAVOURITES -> if (resumeEntries.isNotEmpty()) ROW_RESUME else null
        else -> null
    }

    fun shelfBefore(row: String): String? = when (row) {
        ROW_RESUME -> when {
            favouriteChannels.isNotEmpty() -> ROW_FAVOURITES
            channelList.isNotEmpty() -> ROW_CHANNELS
            else -> null
        }
        ROW_FAVOURITES -> if (channelList.isNotEmpty()) ROW_CHANNELS else null
        else -> null
    }

    fun moveRowUp(row: String) {
        val prev = shelfBefore(row)
        if (prev != null) focusShelfNow(prev) else focusHero()
    }

    fun moveRowDown(row: String) {
        val next = shelfAfter(row)
        if (next != null) focusShelfNow(next)
    }

    fun toggleFavourite(channel: Channel) {
        Repo.toggleFavorite(channel.id)
        val added = Repo.isFavorite(channel.id)
        Repo.postStatus(
            if (added) "Added to favourites: ${channel.name}" else "Removed from favourites: ${channel.name}"
        )
    }

    val heroKeys: (Int) -> Boolean = { code ->
        when (code) {
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                focusShelfNow(lastRow)
                true
            }
            KeyEvent.KEYCODE_DPAD_UP -> true
            else -> false
        }
    }

    fun onRailActivate(entry: TvRailEntry) {
        val p = playlist ?: return
        when {
            entry.id == RAIL_LIVE -> {
                if (guideMode) guideMode = false
                contentFocusTick += 1
            }
            entry.id == "movies" -> Nav.push(Screen.Channels(playlistId, ChannelsTab.MOVIE))
            entry.id == "shows" -> Nav.push(Screen.Channels(playlistId, ChannelsTab.SERIES))
            entry.id == RAIL_GUIDE -> guideMode = true
            entry.id == "recordings" -> Nav.push(Screen.Recordings)
            entry.id == "refresh" -> if (!isBusy) {
                Repo.postStatus("Refreshing ${p.name}…")
                Repo.refreshAsync(p.id)
            }
            entry.id == "settings" -> Nav.push(Screen.Settings)
            entry.id.startsWith(RAIL_PLAYLIST_PREFIX) -> {
                selectedPlaylistId = entry.id.removePrefix(RAIL_PLAYLIST_PREFIX)
                guideMode = false
            }
        }
    }

    // Rail entries, in the order a viewer scans them.
    val railEntries: List<TvRailEntry> = buildList {
        add(TvRailEntry(RAIL_LIVE, "Live TV"))
        if (vodAvailable) {
            add(TvRailEntry("movies", "Movies"))
            add(TvRailEntry("shows", "Shows"))
        }
        if (guideAvailable) add(TvRailEntry(RAIL_GUIDE, "TV guide"))
        add(TvRailEntry("recordings", "Recordings"))
        add(TvRailEntry("refresh", "Refresh channels"))
        add(TvRailEntry("settings", "Settings"))
        if (playlists.size > 1) {
            add(TvRailEntry("hdr:playlists", "Playlists", header = true))
            playlists.forEach { p ->
                add(
                    TvRailEntry(
                        id = "$RAIL_PLAYLIST_PREFIX${p.id}",
                        label = p.name,
                        detail = (channelsMap[p.id]?.size ?: p.channelCount).toString()
                    )
                )
            }
        }
    }

    val selectedRail: Set<String> = buildSet {
        add(if (showingGuide) RAIL_GUIDE else RAIL_LIVE)
        if (playlists.size > 1) add("$RAIL_PLAYLIST_PREFIX$playlistId")
    }

    // ------------------------------------------------------------- effects
    // Where focus lands when the screen (or another playlist) arrives.
    LaunchedEffect(playlistId) {
        if (playlistId.isEmpty()) return@LaunchedEffect
        delay(180)
        val target: FocusRequester? = when {
            showingGuide -> railRequesters[RAIL_GUIDE]
            channelList.isEmpty() && !isBusy -> emptyPrimaryRequester
            else -> railRequesters[RAIL_LIVE]
        }
        runCatching { (target ?: railRequesters[RAIL_LIVE])?.requestFocus() }
    }

    // An empty or failed playlist puts focus on its one next step.
    LaunchedEffect(channelList.isEmpty(), isBusy, showingGuide) {
        if (channelList.isNotEmpty() || isBusy || showingGuide) return@LaunchedEffect
        delay(140)
        runCatching { emptyPrimaryRequester.requestFocus() }
    }

    // "Right" on the rail (or OK on Live TV) enters the shelf at its remembered card.
    LaunchedEffect(contentFocusTick) {
        if (contentFocusTick == 0) return@LaunchedEffect
        delay(24)
        if (showingGuide) return@LaunchedEffect
        if (channelList.isEmpty()) {
            if (!isBusy) runCatching { emptyPrimaryRequester.requestFocus() }
            return@LaunchedEffect
        }
        when (lastRow) {
            ROW_FAVOURITES ->
                if (favouriteChannels.isNotEmpty())
                    focusShelf(KEY_FAVOURITES, favouritesState, favIdx, favouritesRequester)
                else focusShelf(KEY_CHANNELS, channelsState, chIdx, channelsRequester)
            ROW_RESUME ->
                if (resumeEntries.isNotEmpty())
                    focusShelf(KEY_RESUME, resumeState, resIdx, resumeRequester)
                else focusShelf(KEY_CHANNELS, channelsState, chIdx, channelsRequester)
            else -> focusShelf(KEY_CHANNELS, channelsState, chIdx, channelsRequester)
        }
    }

    // Back: content -> rail, guide on the rail -> Live TV, rail -> leave.
    val activity = remember(context) { context.findActivity() }
    BackHandler(enabled = true) {
        when {
            inContent -> focusRail()
            showingGuide -> guideMode = false
            else -> activity?.finish()
        }
    }

    // ------------------------------------------------------------------ UI
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
            .safeDrawingPadding()
    ) {
        if (playlist == null) {
            TvOnboarding(
                addRequester = addPlaylistRequester,
                onAdd = { Nav.push(Screen.EditPlaylist(null)) },
                onSettings = { Nav.push(Screen.Settings) }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = TvOverscanH, vertical = TvOverscanV)
            ) {
                TvTopBar(
                    playlistName = playlist.name,
                    channelCount = channelList.size,
                    updating = isBusy,
                    clock = clock
                )
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    TvRail(
                        entries = railEntries,
                        selectedIds = selectedRail,
                        requesters = railRequesters,
                        onActivate = { entry -> onRailActivate(entry) },
                        onRightKey = { entry ->
                            if (entry.id == RAIL_LIVE) {
                                if (guideMode) guideMode = false
                                contentFocusTick += 1
                                true
                            } else false
                        },
                        onRailFocus = { inContent = false },
                        modifier = Modifier.width(TvRailWidth).fillMaxHeight()
                    )
                    Spacer(Modifier.width(28.dp))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when {
                            showingGuide -> GuideScreen(playlistId = playlistId, tv = true)

                            channelList.isEmpty() -> TvChannelsEmptyState(
                                playlist = playlist,
                                isBusy = isBusy,
                                primaryRequester = emptyPrimaryRequester,
                                onRetry = {
                                    if (!isBusy) {
                                        Repo.postStatus("Refreshing ${playlist.name}…")
                                        Repo.refreshAsync(playlist.id)
                                    }
                                },
                                onEdit = { Nav.push(Screen.EditPlaylist(playlist.id)) },
                                onFocusIn = { inContent = true }
                            )

                            else -> Column(modifier = Modifier.fillMaxSize()) {
                                if (noticeVisible) {
                                    TvNoticeBar(
                                        error = playlist.lastError,
                                        onRetry = {
                                            if (!isBusy) {
                                                Repo.postStatus("Refreshing ${playlist.name}…")
                                                Repo.refreshAsync(playlist.id)
                                            }
                                        },
                                        onEdit = { Nav.push(Screen.EditPlaylist(playlist.id)) },
                                        onFocusIn = { inContent = true }
                                    )
                                    Spacer(Modifier.height(12.dp))
                                }

                                // Pinned: the detail for whatever card has focus is
                                // always on screen, even when the shelves scroll.
                                TvHero(
                                    channel = heroChannel,
                                    resume = heroResume,
                                    isFavourite = heroChannel != null && favorites.contains(heroChannel.id),
                                    schedule = heroSchedule,
                                    playRequester = heroPlayRequester,
                                    onPlay = {
                                        heroChannel?.let { Nav.push(Screen.Player(it)) }
                                            ?: heroResume?.let { entry ->
                                                Nav.push(
                                                    Screen.Player(
                                                        Channel(
                                                            id = entry.key,
                                                            playlistId = entry.playlistId,
                                                            name = entry.name,
                                                            url = entry.url
                                                        )
                                                    )
                                                )
                                            }
                                    },
                                    onToggleFavourite = { heroChannel?.let { toggleFavourite(it) } },
                                    onOpenChannelList = {
                                        Nav.push(Screen.Channels(playlistId, ChannelsTab.LIVE))
                                    },
                                    onRemoveResume = {
                                        heroResume?.let {
                                            WatchHistory.remove(it.key)
                                            Repo.postStatus("Removed from continue watching: ${it.name}")
                                        }
                                    },
                                    onFocusIn = { inContent = true },
                                    onSpecialKey = heroKeys
                                )
                                Spacer(Modifier.height(14.dp))

                                LazyColumn(
                                    state = contentState,
                                    modifier = Modifier.fillMaxWidth().weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                    contentPadding = PaddingValues(bottom = 12.dp)
                                ) {
                                if (channelList.isNotEmpty()) {
                                    item(key = KEY_CHANNELS) {
                                        TvShelf(title = "Channels", detail = "${channelList.size} channels") {
                                            LazyRow(
                                                state = channelsState,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                itemsIndexed(channelList, key = { _, c -> c.id }) { index, channel ->
                                                    TvChannelCard(
                                                        channel = channel,
                                                        modifier = if (index == chIdx) Modifier.focusRequester(channelsRequester) else Modifier,
                                                        onFocused = {
                                                            channelIndex = index
                                                            lastRow = ROW_CHANNELS
                                                            heroKey = "c:${channel.id}"
                                                            inContent = true
                                                        },
                                                        onActivate = { Nav.push(Screen.Player(channel)) },
                                                        onToggleFavourite = { toggleFavourite(channel) },
                                                        onNav = { code ->
                                                            when (code) {
                                                                KeyEvent.KEYCODE_DPAD_UP -> {
                                                                    moveRowUp(ROW_CHANNELS)
                                                                    true
                                                                }
                                                                KeyEvent.KEYCODE_DPAD_DOWN -> {
                                                                    moveRowDown(ROW_CHANNELS)
                                                                    true
                                                                }
                                                                KeyEvent.KEYCODE_DPAD_LEFT ->
                                                                    if (index == 0) {
                                                                        focusRail()
                                                                        true
                                                                    } else false
                                                                else -> false
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (favouriteChannels.isNotEmpty()) {
                                    item(key = KEY_FAVOURITES) {
                                        TvShelf(
                                            title = "Favourites",
                                            detail = "${favouriteChannels.size}"
                                        ) {
                                            LazyRow(
                                                state = favouritesState,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                itemsIndexed(favouriteChannels, key = { _, c -> c.id }) { index, channel ->
                                                    TvChannelCard(
                                                        channel = channel,
                                                        modifier = if (index == favIdx) Modifier.focusRequester(favouritesRequester) else Modifier,
                                                        onFocused = {
                                                            favouriteIndex = index
                                                            lastRow = ROW_FAVOURITES
                                                            heroKey = "c:${channel.id}"
                                                            inContent = true
                                                        },
                                                        onActivate = { Nav.push(Screen.Player(channel)) },
                                                        onToggleFavourite = { toggleFavourite(channel) },
                                                        onNav = { code ->
                                                            when (code) {
                                                                KeyEvent.KEYCODE_DPAD_UP -> {
                                                                    moveRowUp(ROW_FAVOURITES)
                                                                    true
                                                                }
                                                                KeyEvent.KEYCODE_DPAD_DOWN -> {
                                                                    moveRowDown(ROW_FAVOURITES)
                                                                    true
                                                                }
                                                                KeyEvent.KEYCODE_DPAD_LEFT ->
                                                                    if (index == 0) {
                                                                        focusRail()
                                                                        true
                                                                    } else false
                                                                else -> false
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (resumeEntries.isNotEmpty()) {
                                    item(key = KEY_RESUME) {
                                        TvShelf(title = "Continue watching", detail = "${resumeEntries.size}") {
                                            LazyRow(
                                                state = resumeState,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                itemsIndexed(resumeEntries, key = { _, e -> e.key }) { index, entry ->
                                                    TvResumeCard(
                                                        entry = entry,
                                                        modifier = if (index == resIdx) Modifier.focusRequester(resumeRequester) else Modifier,
                                                        onFocused = {
                                                            resumeIndex = index
                                                            lastRow = ROW_RESUME
                                                            heroKey = "r:${entry.key}"
                                                            inContent = true
                                                        },
                                                        onActivate = {
                                                            Nav.push(
                                                                Screen.Player(
                                                                    Channel(
                                                                        id = entry.key,
                                                                        playlistId = entry.playlistId,
                                                                        name = entry.name,
                                                                        url = entry.url
                                                                    )
                                                                )
                                                            )
                                                        },
                                                        onNav = { code ->
                                                            when (code) {
                                                                KeyEvent.KEYCODE_DPAD_UP -> {
                                                                    moveRowUp(ROW_RESUME)
                                                                    true
                                                                }
                                                                KeyEvent.KEYCODE_DPAD_DOWN -> {
                                                                    moveRowDown(ROW_RESUME)
                                                                    true
                                                                }
                                                                KeyEvent.KEYCODE_DPAD_LEFT ->
                                                                    if (index == 0) {
                                                                        focusRail()
                                                                        true
                                                                    } else false
                                                                else -> false
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                }
                                }
                            }
                        }
                    }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = when {
                        showingGuide -> "OK plays the channel   ·   Back returns to the menu"
                        channelList.isEmpty() -> "OK selects   ·   Back returns to the menu"
                        else -> "OK plays the channel   ·   Back returns to the menu"
                    },
                    style = TvMetaStyle,
                    color = cs.onSurfaceVariant
                )
            }
        }
    }
}

/** Brand, the playlist being shown and its size, what is loading, and the time. */
@Composable
private fun TvTopBar(
    playlistName: String,
    channelCount: Int,
    updating: Boolean,
    clock: String,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().height(40.dp)
    ) {
        Text(
            text = "Internet TV Player",
            style = TvBodyStrongStyle,
            color = cs.onSurface,
            maxLines = 1
        )
        Spacer(Modifier.width(18.dp))
        Box(Modifier.width(1.dp).height(18.dp).background(cs.outline))
        Spacer(Modifier.width(18.dp))
        Text(
            text = playlistName,
            style = TvBodyStyle,
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = "$channelCount channels",
            style = TvMetaStyle,
            color = cs.onSurfaceVariant,
            maxLines = 1
        )
        if (updating) {
            Spacer(Modifier.width(18.dp))
            Text(
                text = "Updating channels…",
                style = TvMetaStyle,
                color = cs.primary,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(18.dp))
        Text(
            text = clock,
            style = TvMonoStyle,
            color = cs.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun TvRail(
    entries: List<TvRailEntry>,
    selectedIds: Set<String>,
    requesters: MutableMap<String, FocusRequester>,
    onActivate: (TvRailEntry) -> Unit,
    onRightKey: (TvRailEntry) -> Boolean,
    onRailFocus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            entries.forEach { entry ->
                key(entry.id) {
                    if (entry.header) {
                        Text(
                            text = entry.label,
                            style = TvMetaStrongStyle,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 2.dp)
                        )
                    } else {
                        val requester = remember { FocusRequester() }
                        DisposableEffect(entry.id) {
                            requesters[entry.id] = requester
                            onDispose { requesters.remove(entry.id) }
                        }
                        TvRailItem(
                            label = entry.label,
                            detail = entry.detail,
                            selected = entry.id in selectedIds,
                            requester = requester,
                            onActivate = { onActivate(entry) },
                            onRightKey = { onRightKey(entry) },
                            onFocused = onRailFocus
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvRailItem(
    label: String,
    detail: String?,
    selected: Boolean,
    requester: FocusRequester,
    onActivate: () -> Unit,
    onRightKey: () -> Boolean,
    onFocused: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    TvFocusSurface(
        onClick = onActivate,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().height(52.dp).focusRequester(requester),
        restColor = if (selected) cs.surfaceVariant else Color.Transparent,
        focusedColor = cs.surfaceContainerHighest,
        restBorder = Color.Transparent,
        onFocusChange = { if (it) onFocused() },
        onSpecialKey = { code ->
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) onRightKey() else false
        }
    ) { focused ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize().padding(start = 12.dp, end = 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(24.dp)
                    .background(if (selected || focused) cs.primary else Color.Transparent)
            )
            Spacer(Modifier.width(14.dp))
            Text(
                text = label,
                style = TvSectionStyle,
                fontWeight = if (selected || focused) FontWeight.Medium else FontWeight.Normal,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (!detail.isNullOrBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = detail,
                    style = TvMonoStyle,
                    color = if (selected) cs.primary else cs.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * The hero block: what the focused card is, in full, with the one action that
 * matters. It follows focus rather than being focusable itself; its buttons
 * are. Nothing here is colour-coded except the single accent.
 */
@Composable
private fun TvHero(
    channel: Channel?,
    resume: WatchHistory.Entry?,
    isFavourite: Boolean,
    schedule: String,
    playRequester: FocusRequester,
    onPlay: () -> Unit,
    onToggleFavourite: () -> Unit,
    onOpenChannelList: () -> Unit,
    onRemoveResume: () -> Unit,
    onFocusIn: () -> Unit,
    onSpecialKey: (Int) -> Boolean
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cs.surfaceVariant,
        border = BorderStroke(1.dp, cs.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .background(cs.surface, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (channel != null) {
                        TvChannelMark(name = channel.name, logo = channel.logo, size = 64.dp)
                    } else {
                        TvChannelMark(name = resume?.name ?: "·", logo = "", size = 64.dp)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    if (channel != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (channel.number > 0) {
                                Text(
                                    text = channel.number.toString(),
                                    style = TvMonoStyle,
                                    color = cs.primary,
                                    maxLines = 1
                                )
                                Text(
                                    text = "  ·  ",
                                    style = TvMetaStyle,
                                    color = cs.onSurfaceVariant
                                )
                            }
                            Text(
                                text = channel.group.ifBlank { "Live TV" },
                                style = TvMetaStyle,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = channel.name,
                            style = TvTitleStyle,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = schedule.ifBlank { "No guide data for this channel" },
                            style = TvMetaStyle,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (resume != null) {
                        Text(
                            text = "Continue watching",
                            style = TvMetaStyle,
                            color = cs.primary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = resume.name,
                            style = TvTitleStyle,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${(resume.progress * 100).toInt()}% watched",
                            style = TvMetaStyle,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (channel != null) {
                    TvActionButton(
                        label = "Play",
                        onClick = onPlay,
                        primary = true,
                        requester = playRequester,
                        leadingIcon = Icons.Default.PlayArrow,
                        onFocusChange = { if (it) onFocusIn() },
                        onSpecialKey = onSpecialKey
                    )
                    TvActionButton(
                        label = "Channel list",
                        onClick = onOpenChannelList,
                        onFocusChange = { if (it) onFocusIn() },
                        onSpecialKey = onSpecialKey
                    )
                    TvActionButton(
                        label = if (isFavourite) "Remove from favourites" else "Add to favourites",
                        onClick = onToggleFavourite,
                        onFocusChange = { if (it) onFocusIn() },
                        onSpecialKey = onSpecialKey
                    )
                } else if (resume != null) {
                    TvActionButton(
                        label = "Resume",
                        onClick = onPlay,
                        primary = true,
                        requester = playRequester,
                        leadingIcon = Icons.Default.PlayArrow,
                        onFocusChange = { if (it) onFocusIn() },
                        onSpecialKey = onSpecialKey
                    )
                    TvActionButton(
                        label = "Remove from continue watching",
                        onClick = onRemoveResume,
                        onFocusChange = { if (it) onFocusIn() },
                        onSpecialKey = onSpecialKey
                    )
                }
            }
        }
    }
}

@Composable
private fun TvShelf(
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    row: @Composable () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        ) {
            Text(
                text = title,
                style = TvSectionStyle,
                color = cs.onSurface,
                maxLines = 1
            )
            if (detail.isNotBlank()) {
                Spacer(Modifier.width(12.dp))
                Text(
                    text = detail,
                    style = TvMetaStyle,
                    color = cs.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        row()
    }
}

/** A channel tile: mono number, mark, and the name. Detail lives in the hero. */
@Composable
private fun TvChannelCard(
    channel: Channel,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onActivate: () -> Unit,
    onToggleFavourite: () -> Unit,
    onNav: (Int) -> Boolean
) {
    val cs = MaterialTheme.colorScheme
    TvFocusSurface(
        onClick = onActivate,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.width(200.dp).height(124.dp),
        onFocusChange = { if (it) onFocused() },
        onSpecialKey = { code ->
            if (code == KeyEvent.KEYCODE_BUTTON_Y) {
                onToggleFavourite()
                true
            } else onNav(code)
        }
    ) { focused ->
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(cs.surface, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    TvChannelMark(name = channel.name, logo = channel.logo, size = 32.dp)
                }
                Spacer(Modifier.weight(1f))
                if (channel.number > 0) {
                    Text(
                        text = channel.number.toString(),
                        style = TvMonoStyle,
                        color = if (focused) cs.primary else cs.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = channel.name,
                style = TvBodyStrongStyle,
                color = cs.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** A film or episode left part-way: name, progress bar, percentage. */
@Composable
private fun TvResumeCard(
    entry: WatchHistory.Entry,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onActivate: () -> Unit,
    onNav: (Int) -> Boolean
) {
    val cs = MaterialTheme.colorScheme
    TvFocusSurface(
        onClick = onActivate,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.width(200.dp).height(124.dp),
        onFocusChange = { if (it) onFocused() },
        onSpecialKey = { onNav(it) }
    ) { _ ->
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp)
        ) {
            Text(
                text = entry.name,
                style = TvBodyStrongStyle,
                color = cs.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(cs.outlineVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(entry.progress.coerceIn(0.02f, 1f))
                        .height(4.dp)
                        .background(cs.primary)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${(entry.progress * 100).toInt()}% watched",
                style = TvMetaStyle,
                color = cs.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/** A refresh that failed while cached channels still exist: say so, offer the next step. */
@Composable
private fun TvNoticeBar(
    error: String,
    onRetry: () -> Unit,
    onEdit: () -> Unit,
    onFocusIn: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cs.surfaceVariant,
        border = BorderStroke(1.dp, cs.error.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Last update failed — showing saved channels",
                    style = TvBodyStrongStyle,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (error.isNotBlank()) {
                    Text(
                        text = error,
                        style = TvMetaStyle,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            TvActionButton(
                label = "Try again",
                onClick = onRetry,
                primary = true,
                onFocusChange = { if (it) onFocusIn() }
            )
            Spacer(Modifier.width(10.dp))
            TvActionButton(
                label = "Edit playlist",
                onClick = onEdit,
                onFocusChange = { if (it) onFocusIn() }
            )
        }
    }
}

/** Empty / loading / failed playlist: one heading, one sentence, the next step. */
@Composable
private fun TvChannelsEmptyState(
    playlist: Playlist,
    isBusy: Boolean,
    primaryRequester: FocusRequester,
    onRetry: () -> Unit,
    onEdit: () -> Unit,
    onFocusIn: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val failed = !isBusy && playlist.lastError.isNotBlank()
    val title = when {
        isBusy -> "Loading channels"
        failed -> "Couldn't load channels"
        else -> "No channels yet"
    }
    val body = when {
        isBusy -> "Fetching the channel list from ${playlist.name}."
        failed -> playlist.lastError.ifBlank { "The playlist server did not answer." }
        else -> "This playlist returned no channels. Refresh it, or check the link in its settings."
    }
    val action = when {
        failed -> "Try again"
        else -> "Refresh now"
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(top = 16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = title,
            style = TvTitleStyle,
            color = cs.onSurface,
            modifier = Modifier.padding(bottom = 10.dp)
        )
        Text(
            text = body,
            style = TvBodyStyle,
            color = cs.onSurfaceVariant,
            modifier = Modifier.widthIn(max = 560.dp).padding(bottom = 20.dp)
        )
        if (isBusy) {
            LinearProgressIndicator(
                modifier = Modifier.width(280.dp).height(4.dp),
                color = Oled.VioletSignal,
                trackColor = cs.surfaceVariant
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvActionButton(
                    label = action,
                    onClick = onRetry,
                    primary = true,
                    requester = primaryRequester,
                    onFocusChange = { if (it) onFocusIn() }
                )
                TvActionButton(
                    label = "Edit playlist",
                    onClick = onEdit,
                    onFocusChange = { if (it) onFocusIn() }
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = if (failed) "Check the playlist link, then try again." else "A refresh usually fixes an empty playlist.",
                style = TvMetaStyle,
                color = cs.onSurfaceVariant
            )
        }
    }
}

/** No playlists at all: one obvious action. */
@Composable
private fun TvOnboarding(
    addRequester: FocusRequester,
    onAdd: () -> Unit,
    onSettings: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    LaunchedEffect(Unit) {
        delay(160)
        runCatching { addRequester.requestFocus() }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = TvOverscanH, vertical = TvOverscanV),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = "Internet TV Player",
            style = TvMetaStrongStyle,
            color = cs.primary
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "No playlists yet",
            style = TvTitleStyle,
            color = cs.onSurface
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Add an M3U link or an Xtream account to start watching live TV.",
            style = TvBodyStyle,
            color = cs.onSurfaceVariant,
            modifier = Modifier.widthIn(max = 620.dp)
        )
        Spacer(Modifier.height(26.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvActionButton(
                label = "Add a playlist",
                onClick = onAdd,
                primary = true,
                requester = addRequester
            )
            TvActionButton(
                label = "Settings",
                onClick = onSettings
            )
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

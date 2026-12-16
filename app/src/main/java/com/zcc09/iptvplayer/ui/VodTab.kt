package com.zcc09.iptvplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zcc09.iptvplayer.R
import com.zcc09.iptvplayer.core.Channel
import com.zcc09.iptvplayer.core.Episode
import com.zcc09.iptvplayer.core.L10n
import com.zcc09.iptvplayer.core.MediaKind
import com.zcc09.iptvplayer.core.Repo
import com.zcc09.iptvplayer.core.VodBrowse
import com.zcc09.iptvplayer.core.VodCategory
import com.zcc09.iptvplayer.core.VodItem
import com.zcc09.iptvplayer.core.WatchHistory

/**
 * Films and series (the "Movies" and "Shows" tabs).
 *
 * Panels expose huge catalogues - the test server alone serves 72k films in a
 * single 38 MB response - so this never asks for "everything": it loads the
 * category list once, then the chosen category's items on demand.
 */

internal fun vodCatKey(playlistId: String, kind: MediaKind) = "$playlistId|${kind.name}"

/** Virtual category id: every category the panel lists, merged. */
private const val ALL_CATEGORY = VodBrowse.ALL

/** Categories pulled for All before showing what has arrived (~10 items each). */
private const val ALL_CATEGORY_CAP = 80

internal fun vodItemKey(playlistId: String, kind: MediaKind, categoryId: String) =
    "$playlistId|${kind.name}|$categoryId"

/** Tabs of the channels screen row: Live, (Movies, Shows for VOD accounts), Recordings. */
enum class ChannelsTab { LIVE, GUIDE, MOVIE, SERIES, RECORDINGS }

@Composable
private fun ChannelsTab.label(): String = stringResource(
    when (this) {
        ChannelsTab.LIVE -> R.string.vod_tab_live
        ChannelsTab.GUIDE -> R.string.vod_tab_guide
        ChannelsTab.MOVIE -> R.string.vod_tab_movies
        ChannelsTab.SERIES -> R.string.vod_tab_shows
        ChannelsTab.RECORDINGS -> R.string.vod_tab_recordings
    }
)

private fun ChannelsTab.mediaKind(): MediaKind = when (this) {
    ChannelsTab.MOVIE -> MediaKind.MOVIE
    ChannelsTab.SERIES -> MediaKind.SERIES
    else -> MediaKind.LIVE
}

@Composable
internal fun VodTabRow(
    selected: ChannelsTab,
    showVodTabs: Boolean,
    showGuide: Boolean = showVodTabs,
    onSelect: (ChannelsTab) -> Unit
) {
    val tabs = buildList {
        add(ChannelsTab.LIVE)
        // The guide is independent of the catalogue: an M3U playlist with an
        // XMLTV URL has a guide but no films, an Xtream account has both.
        if (showGuide) add(ChannelsTab.GUIDE)
        if (showVodTabs) {
            add(ChannelsTab.MOVIE)
            add(ChannelsTab.SERIES)
        }
        add(ChannelsTab.RECORDINGS)
    }
    // A tab can disappear (playlist edited): never index with -1.
    val selectedIndex = tabs.indexOf(selected).coerceAtLeast(0)
    TabRow(
        selectedTabIndex = selectedIndex,
        // The active-tab underline is 2dp ultraviolet: the one place the
        // secondary accent marks "where I am" rather than "what is live".
        indicator = { tabPositions ->
            val pos = tabPositions.getOrNull(selectedIndex) ?: return@TabRow
            Box(
                Modifier
                    .tabIndicatorOffset(pos)
                    .fillMaxHeight()
                    .height(2.dp)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    ) {
        tabs.forEach { tab ->
            Tab(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                text = { Text(tab.label()) }
            )
        }
    }
}

/** Films, series and recordings behind the same tab row. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VodScreen(
    playlistId: String,
    tab: ChannelsTab,
    showVodTabs: Boolean,
    showGuide: Boolean = showVodTabs,
    onTab: (ChannelsTab) -> Unit
) {
    val playlist = remember(playlistId) { Repo.playlist(playlistId) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (tab) {
                            ChannelsTab.RECORDINGS -> stringResource(R.string.vod_tab_recordings)
                            ChannelsTab.GUIDE -> stringResource(R.string.vod_tab_guide)
                            else -> playlist?.name
                                ?: if (tab == ChannelsTab.MOVIE) {
                                    stringResource(R.string.vod_tab_movies)
                                } else {
                                    stringResource(R.string.vod_tab_shows)
                                }
                        }
                    )
                },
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
        ) {
            VodTabRow(selected = tab, showVodTabs = showVodTabs, showGuide = showGuide, onSelect = onTab)
            when {
                tab == ChannelsTab.RECORDINGS -> RecordingsTabScreen()
                tab == ChannelsTab.GUIDE -> GuideScreen(playlistId)
                else -> VodTab(playlistId, tab.mediaKind())
            }
        }
    }
}

@Composable
internal fun VodTab(playlistId: String, kind: MediaKind) {
    val categories by Repo.vodCategories.collectAsState()
    val itemsMap by Repo.vodItems.collectAsState()
    val busySet by Repo.vodBusy.collectAsState()
    val errors by Repo.vodErrors.collectAsState()

    val context = LocalContext.current
    val cats = categories[vodCatKey(playlistId, kind)].orEmpty()
    var query by remember(kind) { mutableStateOf("") }
    var selected by remember(playlistId, kind) { mutableStateOf<String?>(ALL_CATEGORY) }

    LaunchedEffect(playlistId, kind) {
        if (cats.isEmpty()) Repo.loadVodCategoriesAsync(playlistId, kind)
    }
    // All is preselected: a viewer who does not know which category a title sits
    // in should not have to guess before seeing anything.

    val categoryId = selected
    val loadingCats = busySet.contains(vodCatKey(playlistId, kind))
    val loadingItems = categoryId != null &&
        busySet.contains(vodItemKey(playlistId, kind, categoryId))
    val allItems = remember(cats, itemsMap) {
        VodBrowse.mergeAll(cats.map { itemsMap[vodItemKey(playlistId, kind, it.id)].orEmpty() })
    }
    val items = if (categoryId == ALL_CATEGORY) {
        allItems
    } else {
        categoryId?.let { itemsMap[vodItemKey(playlistId, kind, it)] }.orEmpty()
    }
    val loadingText = stringResource(
        if (kind == MediaKind.MOVIE) R.string.vod_loading_movies else R.string.vod_loading_shows
    )

    // A self-hosted panel answers an unfiltered catalogue request with tens of
    // megabytes, so All fills one category at a time and shows what has arrived.
    val needsAll = categoryId == ALL_CATEGORY || query.isNotBlank()
    LaunchedEffect(playlistId, kind, categoryId, needsAll, cats.size) {
        if (!needsAll) {
            if (categoryId != null && !itemsMap.containsKey(vodItemKey(playlistId, kind, categoryId))) {
                Repo.loadVodItemsAsync(playlistId, kind, categoryId)
            }
            return@LaunchedEffect
        }
        var fetched = 0
        for (c in cats) {
            if (fetched >= ALL_CATEGORY_CAP) break
            val key = vodItemKey(playlistId, kind, c.id)
            if (Repo.vodItems.value.containsKey(key)) continue
            Repo.loadVodItems(playlistId, kind, c.id)
            fetched += 1
        }
    }

    // One search box narrows the category strip AND the list: a panel can expose
    // hundreds of categories, so hunting for one by scrolling is hopeless.
    val chipCats = remember(cats, query) {
        if (query.isBlank()) cats
        else cats.filter { it.name.contains(query, ignoreCase = true) }
    }
    val shown = remember(items, allItems, query, categoryId) {
        VodBrowse.visible(allItems, items, selectedIsAll = categoryId == ALL_CATEGORY, query = query)
    }

    VodSearchField(
        query = query,
        onChange = { query = it },
        placeholder = stringResource(
            if (kind == MediaKind.MOVIE) R.string.vod_search_movies else R.string.vod_search_shows
        )
    )

    // "Continue watching" sits above the catalogue: the title someone was in the
    // middle of is the most likely next thing they want, not a category hunt.
    if (kind == MediaKind.MOVIE) ContinueWatchingRow(playlistId)

    when {
        loadingCats && cats.isEmpty() -> VodLoading(stringResource(R.string.vod_loading_categories))

        cats.isEmpty() -> {
            val key = vodCatKey(playlistId, kind)
            VodEmpty(
                title = stringResource(
                    if (kind == MediaKind.MOVIE) {
                        R.string.vod_no_movie_categories
                    } else {
                        R.string.vod_no_show_categories
                    }
                ),
                detail = errors[key] ?: stringResource(R.string.vod_no_catalogue),
                isError = errors[key] != null,
                onRetry = { Repo.loadVodCategoriesAsync(playlistId, kind) }
            )
        }

        else -> {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = categoryId == ALL_CATEGORY,
                        onClick = { selected = ALL_CATEGORY },
                        label = { Text(stringResource(R.string.vod_all_categories)) }
                    )
                }
                items(chipCats, key = { it.id }) { c: VodCategory ->
                    FilterChip(
                        selected = categoryId == c.id,
                        onClick = { selected = c.id },
                        label = { Text(c.name) }
                    )
                }
                if (chipCats.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.vod_no_categories_match, query),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            val current = cats.firstOrNull { it.id == categoryId }
            val currentName = current?.name
                ?: if (categoryId == ALL_CATEGORY) stringResource(R.string.vod_all_categories) else null
            VodCountLine(
                when {
                    loadingItems -> loadingText
                    currentName != null -> stringResource(
                        R.string.vod_count_in_category,
                        L10n.num(shown.size),
                        L10n.num(items.size),
                        currentName
                    )
                    else -> pluralStringResource(
                        R.plurals.category_count,
                        cats.size,
                        L10n.num(cats.size)
                    )
                }
            )

            when {
                loadingItems && items.isEmpty() -> VodLoading(loadingText)

                items.isEmpty() -> {
                    val key = vodItemKey(playlistId, kind, categoryId ?: "")
                    VodEmpty(
                        title = stringResource(R.string.vod_nothing_in_category),
                        detail = errors[key] ?: stringResource(R.string.vod_pick_another),
                        isError = errors[key] != null,
                        onRetry = {
                            categoryId?.let { Repo.loadVodItemsAsync(playlistId, kind, it) }
                        }
                    )
                }

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(shown, key = { "${kind.name}-${it.id}" }) { item ->
                        VodRow(
                            item = item,
                            onOpen = {
                                if (kind == MediaKind.MOVIE) {
                                    playMovie(context, playlistId, item, current?.name)
                                } else {
                                    Nav.push(Screen.Series(playlistId, item.id, item.name))
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

/** A film is just a stream URL with a poster, so it plays straight away. */
internal fun playMovie(context: Context, playlistId: String, item: VodItem, category: String?) {
    val url = Repo.movieUrl(playlistId, item)
    if (url.isNullOrBlank()) {
        Repo.postStatus(context.getString(R.string.vod_status_url_failed, item.name))
        return
    }
    val channel = Channel(
        id = "movie:$playlistId:${item.id}",
        playlistId = playlistId,
        name = item.name,
        group = category ?: "",
        logo = item.icon,
        url = url,
        streamId = item.id
    )
    Nav.push(Screen.Player(channel))
}

@Composable
private fun VodRow(item: VodItem, onOpen: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RemoteImage(
            url = item.icon,
            contentDescription = item.name,
            size = 44.dp,
            modifier = Modifier.background(MaterialTheme.colorScheme.surface)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
            // A viewer reads "2014 · 6.5★"; the container only shows when the panel
            // gave nothing better (a series has none - its episodes do).
            val sub = when (item.kind) {
                MediaKind.SERIES -> stringResource(R.string.vod_kind_series)
                else -> listOfNotNull(
                    item.year.takeIf { it.isNotBlank() },
                    item.rating.takeIf { it.isNotBlank() }?.let { "$it★" },
                    item.containerExtension.takeIf { it.isNotBlank() }?.uppercase()
                ).joinToString(" · ")
            }
            if (sub.isNotBlank()) {
                Text(
                    sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        Icon(
            imageVector = if (item.kind == MediaKind.SERIES) {
                // AutoMirrored: the chevron points the other way in RTL.
                Icons.AutoMirrored.Filled.KeyboardArrowRight
            } else {
                Icons.Default.PlayArrow
            },
            contentDescription = stringResource(
                if (item.kind == MediaKind.SERIES) {
                    R.string.vod_cd_open_series
                } else {
                    R.string.cd_play
                }
            ),
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun VodSearchField(query: String, onChange: (String) -> Unit, placeholder: String) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onChange("") }) {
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
}

@Composable
private fun VodCountLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
    )
}

@Composable
private fun VodLoading(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(18.dp).height(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun VodEmpty(title: String, detail: String, isError: Boolean, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            detail,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
        Spacer(Modifier.height(14.dp))
        TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
    }
}

/** Seasons and episodes of one series; tapping an episode plays it. */
@Composable
internal fun SeriesScreen(playlistId: String, seriesId: Int, title: String) {
    var episodes by remember(seriesId) { mutableStateOf<List<Episode>?>(null) }

    LaunchedEffect(playlistId, seriesId) {
        episodes = Repo.loadEpisodes(playlistId, seriesId)
    }

    val list = episodes

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1) },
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
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                list == null -> VodLoading(stringResource(R.string.vod_loading_episodes))
                list.isEmpty() -> VodEmpty(
                    title = stringResource(R.string.vod_no_episodes),
                    detail = stringResource(R.string.vod_no_episodes_desc),
                    isError = false,
                    onRetry = { episodes = null }
                )

                else -> {
                    VodCountLine(
                        pluralStringResource(
                            R.plurals.episode_count,
                            list.size,
                            L10n.num(list.size)
                        )
                    )
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        val bySeason = list.groupBy { it.season }.toSortedMap()
                        bySeason.forEach { (season, eps) ->
                            item(key = "season-$season") {
                                Text(
                                    stringResource(R.string.vod_season, L10n.num(season)),
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.padding(
                                        horizontal = 14.dp,
                                        vertical = 10.dp
                                    )
                                )
                            }
                            items(eps, key = { "ep-${it.id}" }) { ep ->
                                EpisodeRow(
                                    episode = ep,
                                    onPlay = { playEpisode(playlistId, title, ep) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun playEpisode(playlistId: String, seriesTitle: String, ep: Episode) {
    val url = Repo.episodeUrl(playlistId, ep) ?: return
    // "S1E5" is a format notation, not a sentence: keep the Latin letters and
    // Western digits in both languages.
    val label = ep.title.ifBlank { "$seriesTitle S${L10n.num(ep.season)}E${L10n.num(ep.number)}" }
    val channel = Channel(
        id = "episode:$playlistId:${ep.id}",
        playlistId = playlistId,
        name = label,
        group = seriesTitle,
        url = url,
        streamId = ep.id
    )
    Nav.push(Screen.Player(channel))
}

@Composable
private fun EpisodeRow(episode: Episode, onPlay: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onPlay() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "E${L10n.num(episode.number)}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(44.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(
                episode.title.ifBlank {
                    stringResource(R.string.vod_episode, L10n.num(episode.number))
                },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2
            )
            if (episode.containerExtension.isNotBlank()) {
                Text(
                    episode.containerExtension.uppercase(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(
            Icons.Default.PlayArrow,
            contentDescription = stringResource(R.string.vod_cd_play_episode),
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

/**
 * "Continue watching": films left part-way, newest first. Only entries with real
 * progress for this playlist, and only those the resume rule accepts.
 */
@Composable
private fun ContinueWatchingRow(playlistId: String) {
    val history by WatchHistory.items.collectAsState()
    val resume = remember(history, playlistId) {
        history.filter {
            it.playlistId == playlistId && WatchHistory.shouldResume(it.positionMs, it.durationMs)
        }
    }
    if (resume.isEmpty()) return

    Text(
        stringResource(R.string.vod_continue_watching),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(start = 16.dp, top = 2.dp, bottom = 6.dp)
    )
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(resume, key = { it.key }) { entry ->
            Column(
                modifier = Modifier
                    .width(190.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
                    .clickable {
                        Repo.requestPlay(
                            Channel(
                                id = entry.key,
                                playlistId = entry.playlistId,
                                name = entry.name,
                                url = entry.url
                            )
                        )
                    }
                    .padding(10.dp)
            ) {
                Text(
                    entry.name,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(entry.progress.coerceIn(0.02f, 1f))
                            .height(3.dp)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(
                        R.string.vod_watched,
                        L10n.num((entry.progress * 100).toInt())
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

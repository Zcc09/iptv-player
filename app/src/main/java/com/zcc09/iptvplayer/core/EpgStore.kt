package com.zcc09.iptvplayer.core

import android.content.Context
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * EPG cache for live Xtream accounts: an in-memory stream-id -> programs map
 * plus a per-playlist JSON file in the app cache directory. The guide screen
 * refreshes the cache when it opens if it is older than 10 minutes. Servers
 * that do not serve EPG (404 / empty / error) degrade to a `missing`
 * snapshot and the UI shows a friendly no-guide state instead of failing.
 */
object EpgStore {

    /** One fetched EPG snapshot for a playlist. */
    @Serializable
    data class EpgCache(
        val fetchedAt: Long,
        val missing: Boolean,
        val programs: Map<String, List<EpgProgram>>,
        /**
         * Guide channel id -> display name from `<channel>` elements. Default
         * keeps cache files written before this field existed decodable.
         */
        val names: Map<String, String> = emptyMap()
    )

    private data class Resolved(val cache: EpgCache, val guideId: String?)

    // Name resolution is a scan over 912 guide channels; a guide row asks for
    // its programmes on every recomposition, so the answer is remembered per
    // channel. It lives beside the cache, never inside the JSON.
    private val resolved = HashMap<String, Resolved>()

    /** Programs for a channel resolved by name, cached against this snapshot. */
    private fun nameMatch(cache: EpgCache, channel: Channel): String? {
        val key = channel.playlistId + "|" + channel.id
        return synchronized(resolved) {
            val hit = resolved[key]
            if (hit != null && hit.cache === cache) {
                hit.guideId
            } else {
                val found = EpgMatch.best(channel.name, cache.names)?.first
                resolved[key] = Resolved(cache, found)
                found
            }
        }
    }

    /** True when the snapshot carries no usable EPG at all. */
    val EpgCache.empty: Boolean
        get() = missing || programs.isEmpty()

    /** Caches older than this are refetched the next time the guide opens. */
    const val STALE_AFTER_MS = 10 * 60 * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val store = HashMap<String, EpgCache>()
    private val flows = HashMap<String, MutableStateFlow<EpgCache?>>()
    private val refreshing = HashSet<String>()
    private var appContext: Context? = null

    private val json = Json { ignoreUnknownKeys = true }
    private val dateFmt = DateTimeFormatter.ISO_LOCAL_DATE

    /** Load the per-playlist JSON caches from disk into memory. Call once at startup. */
    fun init(context: Context) {
        appContext = context
        val dir = File(Repo.cacheDir, "epg")
        if (!dir.exists()) return
        dir.listFiles { f -> f.isFile && f.extension == "json" }?.forEach { f ->
            runCatching {
                val cache = json.decodeFromString(EpgCache.serializer(), f.readText())
                scope.launch { publish(f.nameWithoutExtension, cache) }
            }.onFailure { Logx.w("EPG_LOAD_FAILED ${f.name}: ${it.message}") }
        }
    }

    /** Observable cache state for a playlist (flow created on first read). */
    fun flow(playlistId: String): StateFlow<EpgCache?> =
        synchronized(lock) {
            flows.getOrPut(playlistId) { MutableStateFlow(store[playlistId]) }
        }

    fun isStale(playlistId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val cache = synchronized(lock) { store[playlistId] } ?: return true
        return nowMs - cache.fetchedAt > STALE_AFTER_MS
    }

    /** The program airing for [channel] at [nowSec] (unix seconds), if any. */
    fun nowProgram(playlistId: String, channel: Channel, nowSec: Long): EpgProgram? =
        programsOf(playlistId, channel)?.let { EpgParser.nowAt(it, nowSec) }

    /** The next program for [channel] starting after [nowSec], if any. */
    fun nextProgram(playlistId: String, channel: Channel, nowSec: Long): EpgProgram? =
        programsOf(playlistId, channel)?.let { EpgParser.nextAt(it, nowSec) }

    /** Programs for [channel] in a snapshot, or null when the guide has none. */
    fun programsOf(cache: EpgCache?, channel: Channel): List<EpgProgram>? {
        val c = cache ?: return null
        // Guides are keyed by the guide's own channel id (Xtream's
        // `epg_channel_id`, M3U's tvg-id). Stream id is only a fallback: on a
        // Dispatcharr panel those two differ for every channel but the first two.
        if (channel.epgId.isNotEmpty()) {
            c.programs[channel.epgId]?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        c.programs[channel.streamId.toString()]?.takeIf { it.isNotEmpty() }?.let { return it }
        if (c.names.isEmpty()) return null
        val guideId = nameMatch(c, channel) ?: return null
        return c.programs[guideId]?.takeIf { it.isNotEmpty() }
    }

    private fun programsOf(playlistId: String, channel: Channel): List<EpgProgram>? =
        programsOf(cache(playlistId), channel)

    /**
     * Fetch today 00:00 through tomorrow 23:59 (device local time) from the
     * account's panel and replace the cache. Any failure (404, empty, network)
     * is recorded as a missing snapshot so the UI degrades to the friendly
     * no-guide state.
     */
    suspend fun refresh(playlist: Playlist) {
        // Xtream accounts serve their own guide; anything else needs an explicit
        // XMLTV URL (a plain M3U link has no EPG endpoint).
        if (playlist.type != PlaylistType.XTREAM && playlist.epgUrl.isBlank()) return
        if (!isStale(playlist.id)) return
        synchronized(lock) { if (!refreshing.add(playlist.id)) return }
        try {
            val cache = withContext(Dispatchers.IO) {
                val fetched: Fetched = if (playlist.epgUrl.isNotBlank()) {
                    // An explicit guide URL wins: it is the only option for an M3U
                    // playlist and lets an Xtream account point at a better feed.
                    fetchStreamed(playlist.epgUrl)
                } else {
                    val api = XtreamApi(
                        playlist.url,
                        playlist.username,
                        playlist.password,
                        Repo.userAgent
                    )
                    val today = LocalDate.now()
                    // XMLTV first: it is the endpoint self-hosted panels actually
                    // serve. `get_full_epg` remains as the fallback for XC panels
                    // that implement it and not /xmltv.php.
                    val fromXmltv = fetchStreamed(api.xmltvUrl())
                    if (fromXmltv.programs.isNotEmpty()) {
                        fromXmltv
                    } else {
                        Fetched(
                            runCatching {
                                EpgParser.parse(
                                    api.fullEpg(today.format(dateFmt), today.plusDays(1).format(dateFmt))
                                )
                            }.getOrNull() ?: emptyMap(),
                            emptyMap()
                        )
                    }
                }
                // Guides the viewer added app-wide fill channels the provider
                // left without a schedule; the provider's own data wins.
                //
                // Only THIS playlist's channels are copied across, and they are
                // matched by name here rather than merged wholesale: a public
                // feed carries ~87,000 programmes, and serialising all of them
                // into the playlist cache is a ~45 MB single allocation that OOMs
                // on save (seen on the E2E emulator as EPG_SAVE_FAILED).
                val extraPrograms = EpgSources.cachedMerged()
                val extraNames = EpgSources.cachedMergedNames()
                val merged = LinkedHashMap(fetched.programs)
                val names = LinkedHashMap(fetched.names)
                for (ch in Repo.channelsOf(playlist.id)) {
                    val key = ch.epgId.ifBlank { ch.streamId.toString() }
                    if (merged[key]?.isNotEmpty() == true) continue
                    val hit = EpgMatch.best(ch.name, extraNames) ?: continue
                    val schedule = extraPrograms[hit.first] ?: continue
                    if (schedule.isEmpty()) continue
                    merged[key] = schedule
                }
                EpgCache(
                    fetchedAt = System.currentTimeMillis(),
                    missing = merged.isEmpty(),
                    programs = merged,
                    names = names
                )
            }
            if (cache.missing) Logx.i("E2E EPG_MISSING playlist=${playlist.id}")
            Logx.i("EPG_FETCHED playlist=${playlist.id} streams=${cache.programs.size} missing=${cache.missing}")
            publish(playlist.id, cache)
        } catch (t: Throwable) {
            Logx.w("EPG_REFRESH_FAILED ${playlist.name}: ${t.message}")
            publish(
                playlist.id,
                EpgCache(
                    fetchedAt = System.currentTimeMillis(),
                    missing = true,
                    programs = emptyMap()
                )
            )
        } finally {
            synchronized(lock) { refreshing.remove(playlist.id) }
        }
    }

    private fun cache(playlistId: String): EpgCache? =
        synchronized(lock) { store[playlistId] }

    private suspend fun publish(playlistId: String, cache: EpgCache) {
        synchronized(lock) {
            store[playlistId] = cache
            flows.getOrPut(playlistId) { MutableStateFlow(store[playlistId]) }.value = cache
        }
        // Drop name resolutions for the snapshot just replaced so the old
        // cache (and its programmes) is not kept alive by this map.
        synchronized(resolved) {
            resolved.keys.removeAll { it.startsWith("$playlistId|") }
        }
        withContext(Dispatchers.IO) {
            val file = cacheFile(playlistId) ?: return@withContext
            runCatching {
                file.parentFile?.mkdirs()
                file.writeText(json.encodeToString(cache))
            }.onFailure { Logx.w("EPG_SAVE_FAILED $playlistId: ${it.message}") }
        }
    }

    /** Programs and channel display names from one streamed guide. */
    private data class Fetched(
        val programs: Map<String, List<EpgProgram>>,
        val names: Map<String, String>
    )

    /** Fetch a guide as a stream and keep only the window the screen can show. */
    private fun fetchStreamed(url: String): Fetched = runCatching {
        Http.openTextStream(url, timeoutMs = 45_000, ua = Repo.userAgent).use { stream ->
            val names = LinkedHashMap<String, String>()
            val programs = EpgParser.prune(EpgParser.parseStream(stream, names))
            Fetched(programs, names)
        }
    }.onFailure { Logx.w("EPG_STREAM_FAILED ${it.message}") }.getOrNull()
        ?: Fetched(emptyMap(), emptyMap())

    private fun cacheFile(playlistId: String): File? {
        return File(File(Repo.cacheDir, "epg"), "$playlistId.json")
    }
}

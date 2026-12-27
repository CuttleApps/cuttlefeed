package io.github.shoalapps.blobfish.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Decides which episodes download by themselves, for the podcasts you've asked it of: the newest few of each.
 * One that you remove isn't fetched again, and one that you downloaded yourself is never cleared away.
 */
class NewEpisodes(saved: String?, private val keep: (String) -> Unit) {
    /** [seen]: already dealt with, whatever became of them. [mine]: downloaded by this, so its to clear away. */
    @Serializable private data class Known(val seen: Set<String> = emptySet(), val mine: Set<String> = emptySet())
    data class Plan(val fetch: List<RssArticle>, val drop: Set<String>)

    private var known = saved?.let { runCatching { Json.decodeFromString<Known>(it) }.getOrNull() } ?: Known()

    /** What to do now. [here]: it's downloaded or on its way. [wanted]: it's in use, so it stays, however old. */
    @Synchronized
    fun plan(state: RssState, here: (String) -> Boolean, wanted: (String) -> Boolean): Plan {
        val feeds = state.feeds.filter { it.download }.mapTo(HashSet()) { it.url }
        if (!state.loaded || feeds.isEmpty()) return Plan(emptyList(), emptySet())
        val episodes = state.articles.filter { it.audio != null && it.feed in feeds }
        val newest = episodes.groupBy { it.feed }.values.flatMap { it.take(KEEP) }
        val latest = newest.mapTo(HashSet()) { it.key }
        val fetch = newest.filter { it.key !in known.seen && !here(it.key) }
        val drop = episodes.map { it.key }.filterTo(HashSet()) { it in known.mine && it !in latest && !wanted(it) }
        val all = state.articles.mapTo(HashSet()) { it.key }
        save(Known(known.seen.intersect(all) + latest, known.mine.intersect(all) - drop + fetch.map { it.key }))
        return Plan(fetch, drop)
    }

    /** You've downloaded this one yourself, so it's yours to remove. */
    @Synchronized
    fun yours(key: String) = save(known.copy(mine = known.mine - key))

    private fun save(now: Known) {
        if (now == known) return
        known = now
        keep(Json.encodeToString(now))
    }

    companion object {
        /** Episodes kept for each podcast. */
        const val KEEP = 3
    }
}

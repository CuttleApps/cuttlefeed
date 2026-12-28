package io.github.shoalapps.blobfish.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import io.github.shoalapps.blobfish.Graph
import io.github.shoalapps.blobfish.data.FeedItem
import io.github.shoalapps.blobfish.data.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Session memory only. Never creates FeedCache or writes X posts or anchors to disk. */
object XFeeds {
    private val feeds = mutableMapOf<Boolean, ReadingFeedVm>()
    private var generation = 0
    fun home(following: Boolean): ReadingFeedVm = feeds.getOrPut(following) {
        val owner = generation
        // The list keeps what it has when it's refreshed, so this only ever grows.
        val seen = mutableSetOf<String>()
        ReadingFeedVm(null, active = { owner == generation }) { cursor -> XBridge.home(following, cursor, seen) }
    }
    fun clear() { generation++; feeds.clear(); waiting = null; ready = null }

    // ---- Following, as part of All ----

    /** Twitter's website takes seconds to start; the rest of All only waits this long for it. */
    private const val PATIENCE = 2_500L
    private var waiting: kotlinx.coroutines.Job? = null
    private var ready: Page<FeedItem>? = null
    private var seenInAll = mutableSetOf<String>()

    /** Goes up when Twitter's posts come in after All went on without them. */
    var late by mutableIntStateOf(0)
        private set
    private var taken = 0
    val missed get() = late > taken

    /** Who you follow on Twitter, newest first, or nothing yet if its website is still starting. */
    suspend fun forAll(cursor: String?): Page<FeedItem> = withContext(Dispatchers.Main) {
        if (cursor != null) return@withContext withTimeoutOrNull(20_000) { XBridge.home(true, cursor, seenInAll) } ?: Page(emptyList(), null)
        taken = late
        ready?.let { ready = null; return@withContext it }
        val owner = generation
        val job = waiting?.takeIf { it.isActive } ?: Graph.scope.launch(Dispatchers.Main) {
            // Let the app draw itself first: starting the website holds everything up for a moment.
            delay(400)
            if (!XView.signedIn) return@launch
            val page = try { seenInAll = mutableSetOf(); XBridge.home(true, null, seenInAll) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (owner == generation) ready = page
        }.also { waiting = it }
        if (withTimeoutOrNull(PATIENCE) { job.join() } == null) {
            Graph.scope.launch(Dispatchers.Main) { job.join(); if (owner == generation && ready != null) late++ }
            return@withContext Page(emptyList(), null)
        }
        ready.also { ready = null } ?: Page(emptyList(), null)
    }
}

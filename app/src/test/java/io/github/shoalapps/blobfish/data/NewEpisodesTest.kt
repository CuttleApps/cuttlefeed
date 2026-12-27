package io.github.shoalapps.blobfish.data

import org.junit.Assert.assertEquals
import org.junit.Test

class NewEpisodesTest {
    private var saved: String? = null
    private fun episodes() = NewEpisodes(saved) { saved = it }
    private fun article(n: Int, feed: String = "a", audio: String? = "https://example.com/$n.mp3") = RssArticle(feed = feed, id = "$n", title = "$n", at = n.toLong(), audio = audio)
    private fun state(vararg articles: RssArticle, on: Boolean = true) =
        RssState(listOf(RssFeed("a", "A", download = on), RssFeed("b", "B")), articles.sortedByDescending { it.at }, loaded = true)
    private fun NewEpisodes.plan(state: RssState, here: Set<String> = emptySet(), wanted: Set<String> = emptySet()) =
        plan(state, { it in here }, { it in wanted }).let { p -> p.fetch.map { it.id } to p.drop }

    @Test fun `fetches the newest few of the podcasts you chose, once`() {
        val now = state(article(1), article(2), article(3), article(4), article(5, audio = null), article(6, feed = "b"))
        assertEquals(listOf("4", "3", "2") to emptySet<String>(), episodes().plan(now))
        // Also after a restart, and even if you've removed them since.
        assertEquals(emptyList<String>() to emptySet<String>(), episodes().plan(now))
    }

    @Test fun `clears away its own once newer ones come, unless they're in use`() {
        val old = arrayOf(article(1), article(2), article(3))
        episodes().plan(state(*old))
        val now = state(*old, article(4), article(5))
        assertEquals(listOf("5", "4") to setOf(article(1).key), episodes().plan(now, wanted = setOf(article(2).key)))
        // The other goes when you've finished with it.
        assertEquals(emptyList<String>() to setOf(article(2).key), episodes().plan(now))
    }

    @Test fun `leaves your own downloads alone`() {
        val old = arrayOf(article(1), article(2), article(3))
        val episodes = episodes()
        assertEquals(listOf("3", "2") to emptySet<String>(), episodes.plan(state(*old), here = setOf(article(1).key)))
        episodes.yours(article(2).key)
        assertEquals(listOf("6", "5", "4") to setOf(article(3).key), episodes.plan(state(*old, article(4), article(5), article(6))))
    }

    @Test fun `does nothing while it's off or before the feeds are read`() {
        assertEquals(emptyList<String>() to emptySet<String>(), episodes().plan(state(article(1), on = false)))
        assertEquals(emptyList<String>() to emptySet<String>(), episodes().plan(state(article(1)).copy(loaded = false)))
        assertEquals(null, saved)
    }
}

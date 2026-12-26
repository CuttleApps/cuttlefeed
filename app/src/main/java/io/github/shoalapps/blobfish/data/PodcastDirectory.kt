package io.github.shoalapps.blobfish.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URLEncoder

data class FoundPodcast(val title: String, val author: String?, val feed: String, val picture: String?)

/** Apple's list of podcasts, which anyone may search without an account. It knows the address of each one's own feed. */
object PodcastDirectory {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun search(name: String) = "https://itunes.apple.com/search?media=podcast&entity=podcast&limit=30&term=" + URLEncoder.encode(name.trim(), "UTF-8")

    /** Where to ask about a podcast, given a link to it on Apple Podcasts. Null for any other address. */
    fun lookup(link: String): String? {
        val m = Regex("""^https?://(?:podcasts|itunes)\.apple\.com/(?:([a-z]{2})/)?(?:[^?#]*/)?id(\d+)""", RegexOption.IGNORE_CASE).find(link) ?: return null
        val country = m.groupValues[1].lowercase()
        return "https://itunes.apple.com/lookup?entity=podcast&id=" + m.groupValues[2] + if (country.isEmpty()) "" else "&country=$country"
    }

    /** Podcasts in an answer. Those without a feed of their own can't be followed, so they're left out. */
    fun read(body: String): List<FoundPodcast> {
        val results = runCatching { (json.parseToJsonElement(body.trim()) as JsonObject)["results"] as JsonArray }.getOrElse { throw FeedProblem("The podcast directory sent something CuttleFeed couldn't read.") }
        return results.mapNotNull { it as? JsonObject }.mapNotNull { r ->
            fun s(k: String) = (r[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.ifEmpty { null }
            val feed = s("feedUrl")?.let(WebAddress::typed) ?: return@mapNotNull null
            FoundPodcast(s("collectionName") ?: s("trackName") ?: WebAddress.host(feed), s("artistName"), feed, (s("artworkUrl100") ?: s("artworkUrl60"))?.takeIf { it.startsWith("https://") })
        }.distinctBy { it.feed }
    }
}

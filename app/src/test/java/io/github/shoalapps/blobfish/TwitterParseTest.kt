package io.github.shoalapps.blobfish

import io.github.shoalapps.blobfish.data.TwitterParse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reading Twitter's own timeline data (made-up posts, in the shape its website receives). */
class TwitterParseTest {
    private fun user(id: String, sn: String, name: String) =
        """{"__typename":"User","rest_id":"$id","core":{"name":"$name","screen_name":"$sn"},"avatar":{"image_url":"https://pbs.twimg.com/profile_images/1/a_normal.jpg"},"is_blue_verified":true,"relationship_perspectives":{"following":true,"followed_by":false}}"""

    private fun tweet(id: String, text: String, extra: String = "") =
        """{"__typename":"Tweet","rest_id":"$id","core":{"user_results":{"result":${user("10", "sam", "Sam")}}},"legacy":{"full_text":"$text","created_at":"Mon Oct 26 10:00:00 +0000 2026","favorite_count":5,"retweet_count":2,"reply_count":1,"quote_count":0,"favorited":true,"retweeted":false,"id_str":"$id","entities":{"urls":[{"url":"https://t.co/abc","expanded_url":"https://example.com/page"}],"user_mentions":[{"screen_name":"alex"}],"hashtags":[{"text":"cats"}]}$extra}}"""

    private val home = """{"data":{"home":{"home_timeline_urt":{"instructions":[{"type":"TimelineAddEntries","entries":[
        {"entryId":"tweet-1","content":{"itemContent":{"tweet_results":{"result":${tweet("1", "Hi @alex see https://t.co/abc #cats &amp; more")}}}}},
        {"entryId":"promoted-tweet-2","content":{"itemContent":{"promotedMetadata":{},"tweet_results":{"result":${tweet("2", "Buy now")}}}}},
        {"entryId":"tweet-3","content":{"itemContent":{"tweet_results":{"result":{"__typename":"Tweet","rest_id":"3","core":{"user_results":{"result":${user("20", "kim", "Kim")}}},"legacy":{"full_text":"RT","retweeted_status_result":{"result":${tweet("4", "Original")}}}}}}}},
        {"entryId":"cursor-bottom-9","content":{"cursorType":"Bottom","value":"NEXT"}}
    ]}]}}}}"""

    private val page = TwitterParse.timeline(Json.parseToJsonElement(home) as JsonObject)

    @Test fun readsPostsWithoutAds() {
        assertEquals(listOf("x:1", "x:4"), page.items.map { it.post.uri })
        assertEquals("NEXT", page.cursor)
    }

    @Test fun postDetails() {
        val p = page.items[0].post
        assertEquals("Hi @alex see example.com/page #cats & more", p.text)
        assertEquals("x:10", p.author.did)
        assertEquals("sam", p.author.handle)
        assertTrue(p.author.verified)
        assertTrue(p.author.avatar!!.endsWith("a_400x400.jpg"))
        assertEquals(5, p.likeCount); assertEquals("x-like", p.myLike); assertNull(p.myRepost)
        assertNotNull(p.createdAt)
        assertEquals(listOf("MENTION", "LINK", "TAG"), p.facets.map { it.kind.name })
    }

    @Test fun repostsShowTheOriginal() {
        val item = page.items[1]
        assertEquals("Original", item.post.text)
        assertEquals("kim", item.repostedBy?.handle)
    }

    private fun parse(text: String) = Json.parseToJsonElement(text) as JsonObject

    @Test fun notificationsAsATimeline() {
        val notices = TwitterParse.notices(parse("""{"data":{"viewer_v2":{"user_results":{"result":{"notification_timeline":{"timeline":{"instructions":[{"type":"TimelineClearCache"},{"type":"TimelineAddEntries","entries":[
            {"entryId":"notification-1","content":{"itemContent":{"notification_icon":"heart_icon","rich_message":{"text":"Sam liked your post"},"timestamp_ms":"2026-10-26T10:00:00.000Z","template":{"from_users":[{"user_results":{"result":${user("10", "sam", "Sam")}}}],"target_objects":[{"tweet_results":{"result":${tweet("7", "Mine")}}}]}}}},
            {"entryId":"notification-2","content":{"itemContent":{"tweet_results":{"result":${tweet("8", "Hi there")}}}}},
            {"entryId":"notification-3","content":{"itemContent":{"somethingNew":{}}}},
            {"entryId":"cursor-bottom","content":{"cursorType":"Bottom","value":"MORE"}}]}]}}}}}}}"""))!!
        assertEquals("MORE", notices.cursor)
        assertEquals(listOf("like", "mention"), notices.items.map { it.kind })
        val like = notices.items[0]
        assertEquals("Sam liked your post", like.says); assertEquals("x:7", like.post?.uri); assertEquals("sam", like.people.single().handle)
        assertEquals("2026-10-26T10:00:00Z", like.at.toString())
        assertNull(notices.items[1].says); assertEquals("x:8", notices.items[1].post?.uri)
    }

    @Test fun notificationsInTables() {
        val notices = TwitterParse.notices(parse("""{"globalObjects":{"users":{"10":{"screen_name":"sam","name":"Sam"}},
            "tweets":{"9":{"user_id_str":"10","full_text":"An answer","in_reply_to_status_id_str":"7","created_at":"Mon Oct 26 10:00:00 +0000 2026"}},
            "notifications":{"n1":{"timestampMs":"1792000000000","icon":{"id":"person_icon"},"message":{"text":"Sam followed you"},"template":{"aggregateUserActionsV1":{"targetObjects":[],"fromUsers":[{"user":{"id":"10"}}]}}}}},
            "timeline":{"instructions":[{"clearCache":{}},{"addEntries":{"entries":[
              {"entryId":"a","content":{"item":{"content":{"notification":{"id":"n1"}}}}},{"entryId":"b","content":{"item":{"content":{"tweet":{"id":"9"}}}}},
              {"entryId":"c","content":{"operation":{"cursor":{"value":"OLDER","cursorType":"Bottom"}}}}]}}]}}"""))!!
        assertEquals("OLDER", notices.cursor)
        assertEquals(listOf("follow", "reply"), notices.items.map { it.kind })
        assertEquals("sam", notices.items[0].people.single().handle); assertEquals(1792000000000, notices.items[0].at?.toEpochMilli())
        assertEquals("An answer", notices.items[1].post?.text)
    }

    @Test fun notNotifications() {
        assertNull(TwitterParse.notices(parse("""{"errors":[{"message":"Something changed"}]}""")))
        assertEquals(2, TwitterParse.unread(parse("""{"ntab_unread_count":2,"dm_unread_count":5}""")))
    }

    @Test fun whoeverWasOnTwitterStillIs() {
        val before = io.github.shoalapps.blobfish.data.Settings(service = "x", homeSource = "rss")
        assertEquals("twitter" to "bluesky", before.moved().let { it.homeSource to it.service })
        assertEquals("rss", before.copy(showX = false).moved().homeSource)
        assertEquals("rss", before.copy(service = "bluesky").moved().homeSource)
    }

    /** Optional: a real page saved locally (never committed), when present. */
    @Test fun realPageIfSaved() {
        val f = java.io.File(System.getenv("X_SAMPLE") ?: return)
        if (!f.exists()) return
        var text = f.readText()
        if (text.startsWith("\"")) text = Json.parseToJsonElement(text).let { (it as kotlinx.serialization.json.JsonPrimitive).content }
        val real = TwitterParse.timeline(Json.parseToJsonElement(text) as JsonObject)
        println("real page: ${real.items.size} posts, cursor ${real.cursor != null}, images ${real.items.sumOf { it.post.images.size }}, quotes ${real.items.count { it.post.quote != null }}, reposts ${real.items.count { it.repostedBy != null }}")
        assertTrue(real.items.size >= 10)
        assertTrue(real.items.all { it.post.author.handle.isNotBlank() })
    }
    @Test fun videosAreNotParsedAsStillPhotos() {
        val input = tweet("8", "", ",\"extended_entities\":{\"media\":[{\"type\":\"video\",\"media_url_https\":\"https://pbs.twimg.com/poster.jpg\",\"video_info\":{\"variants\":[{\"content_type\":\"video/mp4\",\"url\":\"https://video.twimg.com/video.mp4\"}]}}]}")
        val parsed = TwitterParse.tweet(Json.parseToJsonElement(input) as JsonObject)!!
        assertTrue(parsed.images.isEmpty())
        assertEquals("https://video.twimg.com/video.mp4", parsed.media.single().sources.single().url)
    }

}

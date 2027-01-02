package io.github.shoalapps.blobfish.data

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class StarterPacksTest {
    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject
    private val by = """"creator":{"did":"did:plc:a","handle":"alice.test"}"""
    private val pack = """{"${'$'}type":"app.bsky.graph.defs#starterPackViewBasic","uri":"at://did:plc:a/app.bsky.graph.starterpack/1","cid":"c",$by,"listItemCount":12,"record":{"${'$'}type":"app.bsky.graph.starterpack","name":"Gardeners","description":" Green fingers "}}"""

    private fun post(embed: String, unknown: MutableList<String> = mutableListOf()): Post =
        BlueskyParse(unknown = { unknown += it }).parsePost(json("""{"uri":"at://did:plc:a/app.bsky.feed.post/1","cid":"c","author":{"did":"did:plc:a","handle":"alice.test"},"record":{"${'$'}type":"app.bsky.feed.post","text":"Look"},"embed":$embed}"""))!!

    @Test fun sharedStarterPackIsACardWithOrWithoutPictures() {
        val alone = """{"${'$'}type":"app.bsky.embed.record#view","record":$pack}"""
        val withPicture = """{"${'$'}type":"app.bsky.embed.recordWithMedia#view","record":$alone,"media":{"${'$'}type":"app.bsky.embed.images#view","images":[{"thumb":"t","fullsize":"f","alt":""}]}}"""
        for (embed in listOf(alone, withPicture)) {
            val unknown = mutableListOf<String>()
            val post = post(embed, unknown)
            val shared = post.shared!!
            assertEquals(listOf("pack", "Gardeners", "Green fingers", "alice.test", 12), listOf(shared.type, shared.name, shared.description, shared.creator?.handle, shared.members))
            assertNull(post.quote)
            assertTrue(post.unsupportedTypes.isEmpty() && unknown.isEmpty())
        }
    }

    @Test fun sharedFeedsAndListsAreCardsAndOthersAreStillPointedOut() {
        val feed = post("""{"${'$'}type":"app.bsky.embed.record#view","record":{"${'$'}type":"app.bsky.feed.defs#generatorView","uri":"at://did:plc:a/app.bsky.feed.generator/1","displayName":"Cats",$by}}""").shared!!
        assertEquals("feed" to "Cats", feed.type to feed.name)
        val list = post("""{"${'$'}type":"app.bsky.embed.record#view","record":{"${'$'}type":"app.bsky.graph.defs#listView","uri":"at://did:plc:a/app.bsky.graph.list/1","name":"Pals","listItemCount":3,$by}}""").shared!!
        assertEquals(listOf("list", "Pals", 3), listOf(list.type, list.name, list.members))
        val labeler = post("""{"${'$'}type":"app.bsky.embed.record#view","record":{"${'$'}type":"app.bsky.labeler.defs#labelerView"}}""")
        assertNull(labeler.shared)
        assertEquals(listOf("app.bsky.labeler.defs#labelerView"), labeler.unsupportedTypes)
    }

    @Test fun followEveryoneLeavesOutYouBlocksMutesAndThoseYouFollow() {
        fun person(did: String, blocking: Boolean = false, blockedBy: Boolean = false, muted: Boolean = false) =
            Author(did, "$did.test", null, null, blocking = blocking, blockedBy = blockedBy, muted = muted)
        val people = listOf(person("me"), person("new"), person("old"), person("b", blocking = true), person("c", blockedBy = true), person("d", muted = true))
        assertEquals(listOf("new"), StarterPackRules.toFollow(people, "me") { it.did == "old" }.map { it.did })
    }

    @Test fun followsGoOutAsOneCommit() {
        val writes = StarterPackRules.follows("me", linkedMapOf("a" to "k1", "b" to "k2"), "2027-01-02T00:00:00Z").getValue("writes").jsonArray.map { it.jsonObject }
        assertEquals(listOf("k1", "k2"), writes.map { it.str("rkey") })
        assertEquals(listOf("a", "b"), writes.map { it["value"].obj.str("subject") })
        assertTrue(writes.all { it.str("collection") == "app.bsky.graph.follow" && it.str("\$type") == "com.atproto.repo.applyWrites#create" })
    }
}

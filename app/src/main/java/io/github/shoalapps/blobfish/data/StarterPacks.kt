package io.github.shoalapps.blobfish.data

import io.github.shoalapps.blobfish.Graph
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

// Starter packs: people (and a few feeds) someone put together for others to follow in one go.

/** A starter pack opened: [people] is the address of the list its people are on. */
internal data class StarterPack(val info: FeedInfo, val people: String?, val feeds: List<FeedInfo>)

internal suspend fun Atp.starterPack(uri: String): StarterPack {
    val record = BlueskyLinks.record(uri) ?: throw AtpException(400, "That link doesn't lead to a starter pack.")
    val o = call("GET", "app.bsky.graph.getStarterPack", mapOf("starterPack" to record.copy(authority = didOf(record.authority)).uri))
    val view = o["starterPack"].obj
    val info = view?.let(parser::starterPack) ?: throw AtpException(404, "Couldn't find that starter pack.")
    return StarterPack(info, view["list"].obj.str("uri"), (view["feeds"] as? JsonArray).orEmpty().mapNotNull { it.obj?.let(parser::feed) })
}

/** The starter packs someone made. */
internal suspend fun Atp.starterPacksBy(actor: String, cursor: String?): Page<FeedInfo> =
    call("GET", "app.bsky.graph.getActorStarterPacks", mapOf("actor" to actor, "limit" to "50", "cursor" to cursor)).let { Page(packs(it), it.str("cursor")) }

/** A few that Bluesky suggests. */
internal suspend fun Atp.suggestedStarterPacks(): List<FeedInfo> =
    packs(call("GET", "app.bsky.unspecced.getSuggestedStarterPacks", mapOf("limit" to "10")))

private fun Atp.packs(o: JsonObject) = (o["starterPacks"] as? JsonArray).orEmpty().mapNotNull { it.obj?.let(parser::starterPack) }.distinctBy { it.uri }

/** Everyone on a list, for following them all. */
internal suspend fun Atp.allMembers(list: String): List<Author> {
    val found = mutableListOf<Author>()
    var cursor: String? = null
    do {
        val page = listMembers(list, cursor)
        found += page.items
        cursor = page.cursor?.takeIf { it != cursor && page.items.isNotEmpty() }
    } while (cursor != null)
    return found.distinctBy { it.did }
}

/** Follows several people at once. Returns the record of each follow, by who it is of. */
internal suspend fun Atp.followAll(people: List<String>, owner: String): Map<String, String> {
    if (!Graph.offline.available()) throw AtpException(503, "Connect to the internet to follow everyone")
    val me = requireSession().did
    val made = mutableMapOf<String, String>()
    people.distinct().chunked(StarterPackRules.BATCH).forEach { some ->
        val keys = some.associateWith { RecordKeys.next() }
        call("POST", PostRecords.APPLY_WRITES, body = StarterPackRules.follows(me, keys, now()), expectedOwner = owner)
        keys.forEach { (did, key) -> made[did] = "at://$me/${StarterPackRules.FOLLOW}/$key" }
        // Said as it goes, so that if a later batch fails these still show as followed.
        if (Graph.offline.owner() == owner) Engagement.followed(made)
    }
    return made
}

internal object StarterPackRules {
    const val FOLLOW = "app.bsky.graph.follow"
    const val BATCH = 50

    /** Who "Follow everyone" follows: not you, those you follow already, or anyone either of you blocked or you muted. */
    fun toFollow(people: List<Author>, me: String, following: (Author) -> Boolean): List<Author> = people.filter {
        it.did != me && !following(it) && !it.blocking && !it.blockedBy && !it.muted && "!hide" !in it.labels
    }

    /** One commit with a follow of each person in [keys], under the record key given for them. */
    fun follows(me: String, keys: Map<String, String>, at: String): JsonObject = buildJsonObject {
        put("repo", me)
        putJsonArray("writes") {
            keys.forEach { (did, key) ->
                addJsonObject {
                    put("\$type", "${PostRecords.APPLY_WRITES}#create"); put("collection", FOLLOW); put("rkey", key)
                    putJsonObject("value") { put("\$type", FOLLOW); put("subject", did); put("createdAt", at) }
                }
            }
        }
    }
}

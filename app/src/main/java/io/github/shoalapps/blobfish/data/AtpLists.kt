package io.github.shoalapps.blobfish.data

import io.github.shoalapps.blobfish.Graph
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

// Your own lists of people. Changes are sent straight away, so what's ticked is what Bluesky has.

private const val ITEM = "app.bsky.graph.listitem"
/** Bluesky takes this many changes in one go. */
private const val BATCH = 200

/** One of your lists, and the record that puts a certain person on it, if they are. */
data class Membership(val list: FeedInfo, val item: String?)

private fun online() { if (!Graph.offline.available()) throw AtpException(503, "Connect to the internet to change your lists") }

private suspend fun <T> all(page: suspend (String?) -> Page<T>): List<T> {
    val found = mutableListOf<T>()
    var cursor: String? = null
    do {
        val next = page(cursor)
        found += next.items
        cursor = next.cursor?.takeIf { it != cursor && next.items.isNotEmpty() }
    } while (cursor != null)
    return found
}

/** Your lists, those for muting or blocking included. */
internal suspend fun Atp.myLists(owner: String): List<FeedInfo> = all { cursor ->
    val o = call("GET", "app.bsky.graph.getLists", mapOf("actor" to requireSession().did, "limit" to "100", "cursor" to cursor), expectedOwner = owner)
    Page((o["lists"] as? JsonArray).orEmpty().mapNotNull { it.obj?.let { l -> parseList(l) } }, o.str("cursor"))
}

/** Your lists, and whether [did] is on each. */
internal suspend fun Atp.listsWith(did: String, owner: String): List<Membership> = all { cursor ->
    val o = call("GET", "app.bsky.graph.getListsWithMembership", mapOf("actor" to did, "limit" to "100", "cursor" to cursor), expectedOwner = owner)
    Page((o["listsWithMembership"] as? JsonArray).orEmpty().mapNotNull { entry ->
        entry.obj?.get("list").obj?.let { parseList(it) }?.let { Membership(it, entry.obj?.get("listItem").obj.str("uri")) }
    }, o.str("cursor"))
}

internal suspend fun Atp.listMembers(uri: String, cursor: String?): Page<Author> {
    val o = call("GET", "app.bsky.graph.getList", mapOf("list" to uri, "limit" to "50", "cursor" to cursor))
    return Page((o["items"] as? JsonArray).orEmpty().mapNotNull { it.obj?.get("subject").obj?.let { a -> parseAuthor(a) } }, o.str("cursor"))
}

private suspend fun Atp.write(collection: String, record: JsonObject, owner: String): String {
    online()
    val did = requireSession().did
    val key = RecordKeys.next()
    call("POST", "com.atproto.repo.putRecord", sendQueued = true, expectedOwner = owner, body = buildJsonObject {
        put("repo", did); put("collection", collection); put("rkey", key); put("record", record)
    })
    return "at://$did/$collection/$key"
}

/** Makes a list of people whose posts you want to read together. Returns its address. */
internal suspend fun Atp.createList(name: String, owner: String): String = write(BlueskyLinks.LIST, buildJsonObject {
    put("\$type", BlueskyLinks.LIST); put("purpose", "app.bsky.graph.defs#curatelist"); put("name", name.trim()); put("createdAt", now())
}, owner)

/** Puts someone on a list. Returns the record that says so, which [removeFromList] takes. */
internal suspend fun Atp.addToList(list: String, did: String, owner: String): String = write(ITEM, buildJsonObject {
    put("\$type", ITEM); put("subject", did); put("list", list); put("createdAt", now())
}, owner)

internal suspend fun Atp.removeFromList(item: String, owner: String) { online(); erase(listOf(item), owner) }

/** Deletes a list and everyone's place on it. The list itself goes last, so if this stops halfway you can try again. */
internal suspend fun Atp.deleteList(uri: String, owner: String) {
    online()
    val places = all { cursor ->
        val o = call("GET", "app.bsky.graph.getList", mapOf("list" to uri, "limit" to "100", "cursor" to cursor), expectedOwner = owner)
        Page((o["items"] as? JsonArray).orEmpty().mapNotNull { it.obj.str("uri") }, o.str("cursor"))
    }
    (places + uri).chunked(BATCH).forEach { erase(it, owner) }
}

private suspend fun Atp.erase(uris: List<String>, owner: String) {
    val did = requireSession().did
    val body = ListRules.deletes(did, uris)
    call("POST", PostRecords.APPLY_WRITES, body = body, expectedOwner = owner)
}

internal object ListRules {
    /** One commit deleting these records, which must all be [did]'s own. */
    fun deletes(did: String, uris: List<String>): JsonObject = buildJsonObject {
        put("repo", did)
        putJsonArray("writes") {
            uris.forEach { uri ->
                val parts = uri.removePrefix("at://").split("/")
                require(uri.startsWith("at://$did/") && parts.size == 3) { "This list belongs to another account" }
                addJsonObject { put("\$type", "com.atproto.repo.applyWrites#delete"); put("collection", parts[1]); put("rkey", parts[2]) }
            }
        }
    }
}

package io.github.shoalapps.blobfish.data

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** How many notifications you haven't read yet, for the badge. */
internal suspend fun Atp.unreadNotifications(owner: String): Int =
    call("GET", "app.bsky.notification.getUnreadCount", expectedOwner = owner).int("count").coerceAtLeast(0)

/** Which of someone's new posts Bluesky tells you about. */
enum class Bell(val label: String, val posts: Boolean, val replies: Boolean) {
    OFF("Off", false, false), POSTS("New posts", true, false), ALL("New posts and replies", true, true);

    companion object {
        fun parse(o: JsonObject?): Bell = when {
            o?.get("post").bool != true -> OFF
            o?.get("reply").bool == true -> ALL
            else -> POSTS
        }

        /** Bluesky only allows it for people you follow, and they can limit it to people they follow back, or to nobody. */
        fun allowed(p: Profile): Boolean = p.bell != OFF || p.myFollow != null && when (p.bellFor) {
            "none" -> false
            "mutuals" -> p.followsYou
            else -> true
        }
    }
}

internal suspend fun Atp.setBell(did: String, bell: Bell, owner: String) {
    call("POST", "app.bsky.notification.putActivitySubscription", expectedOwner = owner, body = buildJsonObject {
        put("subject", did)
        putJsonObject("activitySubscription") { put("post", bell.posts); put("reply", bell.replies) }
    })
}

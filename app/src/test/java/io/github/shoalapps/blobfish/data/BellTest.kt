package io.github.shoalapps.blobfish.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class BellTest {
    private fun bell(json: String) = Bell.parse(Json.parseToJsonElement(json).jsonObject)

    @Test fun `what Bluesky says about your bell`() {
        assertEquals(Bell.OFF, Bell.parse(null))
        assertEquals(Bell.OFF, bell("""{"post":false,"reply":false}"""))
        assertEquals(Bell.POSTS, bell("""{"post":true,"reply":false}"""))
        assertEquals(Bell.ALL, bell("""{"post":true,"reply":true}"""))
    }

    @Test fun `only for people you follow, and as far as they allow it`() {
        val someone = Profile(Author("did:plc:a", "a.test", null, null), null, null, 0, 0, 0, myFollow = null)
        val followed = someone.copy(myFollow = "at://me/app.bsky.graph.follow/1")
        assertEquals(false, Bell.allowed(someone))
        assertEquals(true, Bell.allowed(followed))
        assertEquals(false, Bell.allowed(followed.copy(bellFor = "none")))
        assertEquals(false, Bell.allowed(followed.copy(bellFor = "mutuals")))
        assertEquals(true, Bell.allowed(followed.copy(bellFor = "mutuals", followsYou = true)))
        // One that's on can always be turned off.
        assertEquals(true, Bell.allowed(someone.copy(bell = Bell.POSTS)))
    }
}

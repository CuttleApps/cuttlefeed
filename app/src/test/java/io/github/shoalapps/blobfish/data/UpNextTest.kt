package io.github.shoalapps.blobfish.data

import org.junit.Assert.assertEquals
import org.junit.Test

class UpNextTest {
    private var kept: String? = null
    private fun list() = UpNext(kept) { kept = it }

    @Test fun `it's still there after the app was closed`() {
        list().apply { add("a feed 1"); add("a feed 2\nwith a line break"); add("a feed 1") }
        assertEquals(listOf("a feed 1", "a feed 2\nwith a line break"), list().keys.value)
    }

    @Test fun `episodes move up one place at a time`() {
        val list = list().apply { set(listOf("a", "b", "c")) }
        list.up("c")
        assertEquals(listOf("a", "c", "b"), list.keys.value)
        list.up("a")
        list.up("missing")
        assertEquals(listOf("a", "c", "b"), list.keys.value)
        list.remove("a")
        assertEquals(listOf("c", "b"), list().keys.value)
    }

    @Test fun `something unreadable is an empty list`() = assertEquals(emptyList<String>(), UpNext("not a list") {}.keys.value)
}

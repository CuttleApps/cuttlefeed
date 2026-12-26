package io.github.shoalapps.blobfish.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListRulesTest {
    @Test fun deletesAreOneCommitOfYourOwnRecords() {
        val body = ListRules.deletes("did:plc:me", listOf("at://did:plc:me/app.bsky.graph.listitem/a", "at://did:plc:me/app.bsky.graph.list/b"))
        assertEquals(Json.parseToJsonElement("""{"repo":"did:plc:me","writes":[
            {"${'$'}type":"com.atproto.repo.applyWrites#delete","collection":"app.bsky.graph.listitem","rkey":"a"},
            {"${'$'}type":"com.atproto.repo.applyWrites#delete","collection":"app.bsky.graph.list","rkey":"b"}]}"""), body)
    }

    @Test fun someoneElsesListIsLeftAlone() {
        for (uri in listOf("at://did:plc:you/app.bsky.graph.list/b", "at://did:plc:me2/app.bsky.graph.list/b", "at://did:plc:me/app.bsky.graph.list"))
            assertTrue(uri, runCatching { ListRules.deletes("did:plc:me", listOf(uri)) }.isFailure)
    }
}

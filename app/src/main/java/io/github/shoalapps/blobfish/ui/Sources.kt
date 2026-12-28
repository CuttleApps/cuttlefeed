@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.shoalapps.blobfish.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.shoalapps.blobfish.Graph
import io.github.shoalapps.blobfish.data.FeedItem
import io.github.shoalapps.blobfish.data.LemmyPost
import io.github.shoalapps.blobfish.data.MixedFeed
import io.github.shoalapps.blobfish.data.Page
import io.github.shoalapps.blobfish.data.RssArticle
import io.github.shoalapps.blobfish.data.readingKey
import io.github.shoalapps.common.ui.LocalisedIcon as Icon
import io.github.shoalapps.common.ui.LocalisedText as Text
import kotlinx.coroutines.flow.first
import java.time.Instant

/** What Home can show. */
enum class HomeSource(val key: String, val label: String) { ALL("all", "All"), BLUESKY("bluesky", "Bluesky"), TWITTER("twitter", "Twitter"), RSS("rss", "RSS"), LEMMY("lemmy", "Lemmy") }

/** Its name as you see it: Twitter can also be called X. */
internal val HomeSource.title get() = if (this == HomeSource.TWITTER) XBrand.name else label

/** The sources you've added. Just Bluesky until you add another in Accounts or on the Feeds screen. */
@Composable
private fun sourcesAdded(): List<HomeSource> {
    val rss by Graph.rss.state.collectAsState()
    val lemmy by Graph.store.lemmy.collectAsState()
    val added = listOfNotNull(HomeSource.BLUESKY, HomeSource.TWITTER.takeIf { twitterAdded() }, HomeSource.RSS.takeIf { rss.feeds.isNotEmpty() }, HomeSource.LEMMY.takeIf { lemmy != null })
    return if (added.size > 1) listOf(HomeSource.ALL) + added else added
}

@Composable
internal fun homeSource(): HomeSource {
    LaunchedEffect(Unit) { Graph.rss.load() }
    val settings by Graph.store.settings.collectAsState()
    return sourcesAdded().firstOrNull { it.key == settings.homeSource } ?: HomeSource.BLUESKY
}

/** All, then each of your sources, and a way to add more. Nothing shows while there's only Bluesky. */
@Composable
internal fun SourceChips(selected: HomeSource, onAdd: () -> Unit) {
    val added = sourcesAdded()
    if (added.size < 2) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        added.forEach { s -> FilterChip(selected = s == selected, onClick = { Graph.store.updateSettings { it.copy(homeSource = s.key) } }, label = { Text(s.title) }) }
        AssistChip(onClick = onAdd, label = { Text("Add") }, leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) })
    }
}

private sealed interface Mixed {
    data class Bluesky(val item: FeedItem) : Mixed
    data class Twitter(val item: FeedItem) : Mixed
    data class Rss(val article: RssArticle) : Mixed
    data class Lemmy(val post: LemmyPost) : Mixed
}

/** Everything you follow in one list, newest first. */
@Composable
internal fun AllSourcesFeed(nav: Nav) {
    val session by Graph.store.session.collectAsState()
    val generation by Graph.store.feedGeneration.collectAsState()
    val rss by Graph.rss.state.collectAsState()
    val lemmy by Graph.store.lemmy.collectAsState()
    val prefs by Graph.store.moderation.collectAsState()
    val signedIn = session != null
    val twitter = twitterAdded()
    val onTwitter = remember(nav) { nav.onTwitter() }
    val feeds = rss.feeds.map { it.url }.hashCode()
    val vm = viewModel(key = "all-$generation-$signedIn-${if (twitter) XAccounts.generation else -1}-$feeds-${lemmy?.server}-${lemmy?.name}") {
        val account = lemmy
        val sources = buildList<MixedFeed.Source<Mixed>> {
            add(MixedFeed.Source<Mixed>("Bluesky", { c -> (if (signedIn) Graph.atp.timeline(c) else Graph.atp.feed(Graph.atp.discoverFeed, c)).let { p -> Page(p.items.map { Mixed.Bluesky(it) }, p.cursor) } }) {
                (it as Mixed.Bluesky).item.takeIf { i -> i.repostedBy == null }?.post?.createdAt
            })
            if (twitter) {
                // Its website starts from the top again after showing something else, so posts can come twice.
                val seen = mutableSetOf<String>()
                add(MixedFeed.Source<Mixed>("Twitter", { c ->
                    if (c == null) seen.clear()
                    XFeeds.forAll(c).let { p -> Page(p.items.filter { seen.add(it.readingKey) }.map { Mixed.Twitter(it) }, p.cursor) }
                }) { (it as Mixed.Twitter).item.takeIf { i -> i.repostedBy == null }?.post?.createdAt })
            }
            if (rss.feeds.isNotEmpty()) add(MixedFeed.Source<Mixed>("RSS", {
                // A slow website shouldn't hold up everything else; what it has shows next time.
                kotlinx.coroutines.withTimeoutOrNull(6_000) { Graph.rss.refresh() }
                Page(Graph.rss.state.value.articles.map { Mixed.Rss(it) }, null)
            }) { Instant.ofEpochMilli((it as Mixed.Rss).article.at) })
            // Without an account there's nothing you follow on Lemmy, only everything there is.
            if (account?.signedIn == true) add(MixedFeed.Source<Mixed>("Lemmy", { c -> Graph.lemmy.posts(account, "Subscribed", "New", cursor = c).let { p -> Page(p.items.map { Mixed.Lemmy(it) }, p.cursor) } }) { (it as Mixed.Lemmy).post.at })
        }
        var mixed = MixedFeed<Mixed>(sources)
        var pages = 0
        PagedVm<Mixed> { cursor ->
            if (cursor == null) mixed = MixedFeed(sources)
            val items = mixed.next()
            Page(items, "${++pages}".takeIf { mixed.more })
        }
    }
    androidx.compose.runtime.key(vm) {
        val state = rememberLazyListState()
        // Twitter's website takes a while to start. Once its posts are in, they join the list, unless you're reading further down.
        LaunchedEffect(XFeeds.late, vm.loading, vm.refreshing) {
            if (!twitter || !XFeeds.missed || vm.loading || vm.refreshing) return@LaunchedEffect
            snapshotFlow { state.isAtTop(leading = 1) }.first { it }
            vm.refresh()
        }
        PagedList(vm, state = state, tab = "home") { m ->
            when (m) {
                is Mixed.Bluesky -> if (!feedRowHidden(m.item, prefs, following = signedIn)) Column { SourceLabel("Bluesky"); FeedRow(m.item, nav, following = signedIn) }
                is Mixed.Twitter -> Column { SourceLabel(HomeSource.TWITTER.title); FeedRow(m.item, onTwitter) }
                is Mixed.Rss -> Column { SourceLabel("RSS"); RssRow(m.article, nav) }
                is Mixed.Lemmy -> if (!io.github.shoalapps.blobfish.data.LemmyEdits.hidden(m.post)) Column { SourceLabel("Lemmy"); LemmyRow(m.post, nav) }
            }
        }
    }
}

@Composable
private fun SourceLabel(name: String) {
    Text(name, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 10.dp))
}

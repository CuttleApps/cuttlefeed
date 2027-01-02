@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.shoalapps.blobfish.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.shoalapps.blobfish.Graph
import io.github.shoalapps.blobfish.data.Author
import io.github.shoalapps.blobfish.data.Engagement
import io.github.shoalapps.blobfish.data.FeedInfo
import io.github.shoalapps.blobfish.data.Page
import io.github.shoalapps.blobfish.data.StarterPack
import io.github.shoalapps.blobfish.data.StarterPackRules
import io.github.shoalapps.blobfish.data.allMembers
import io.github.shoalapps.blobfish.data.compact
import io.github.shoalapps.blobfish.data.followAll
import io.github.shoalapps.blobfish.data.listMembers
import io.github.shoalapps.blobfish.data.starterPack
import io.github.shoalapps.blobfish.data.starterPacksBy
import io.github.shoalapps.common.ui.LocalisedIcon as Icon
import io.github.shoalapps.common.ui.LocalisedText as Text
import kotlinx.coroutines.CancellationException

private fun following(a: Author) = Engagement.follow(a.did, a.followUri).on

/** A starter pack: what it's for, its feeds and its people, with a button to follow everyone. */
@Composable
fun StarterPackScreen(uri: String, nav: Nav, onBack: () -> Unit, onSignIn: () -> Unit) {
    val owner = Graph.store.session.collectAsState().value?.let { it.did + "|" + it.pds }
    var pack by remember(uri, owner) { mutableStateOf<StarterPack?>(null) }
    var problem by remember(uri, owner) { mutableStateOf<String?>(null) }
    var tries by remember { mutableIntStateOf(0) }
    LaunchedEffect(uri, owner, tries) {
        problem = null
        try { pack = Graph.atp.starterPack(uri) } catch (e: CancellationException) { throw e } catch (e: Exception) { problem = friendly(e) }
    }
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Starter pack") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        Box(Modifier.padding(top = pad.calculateTopPadding())) {
            val open = pack
            val wrong = problem
            when {
                open == null && wrong != null -> Message(wrong, "Try again") { tries++ }
                open == null -> CenterLoading()
                else -> {
                    val context = LocalContext.current
                    val me = owner?.substringBefore('|')
                    val vm = viewModel(key = "starter-pack-$owner-$uri") {
                        PagedVm<Author> { cursor -> open.people?.let { Graph.atp.listMembers(it, cursor) } ?: Page(emptyList(), null) }
                    }
                    PagedList(vm, empty = "No one is in this starter pack", header = {
                        item(key = "pack") { PackHeader(open, owner, nav, onSignIn) }
                        open.feeds.forEach { feed ->
                            item(key = feed.uri) { SharedCard(feed, nav, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
                        }
                    }) { a ->
                        PersonCard(a, following(a), me != null && a.did != me, onFollow = { toggleFollow(context, a, a.followUri) }) { nav.profile(a.did) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PackHeader(pack: StarterPack, owner: String?, nav: Nav, onSignIn: () -> Unit) {
    val info = pack.info
    val context = LocalContext.current
    var busy by remember(owner) { mutableStateOf(false) }
    // Who's left to follow, once they've been looked up; then you're asked.
    var asking by remember(owner) { mutableStateOf<List<Author>?>(null) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SharedPicture(info, 56.dp)
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(info.name, localise = false, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                info.creator?.let { by ->
                    Box(Modifier.heightIn(min = 48.dp).clickable(onClickLabel = "Open profile") { nav.profile(by.did) }, contentAlignment = Alignment.CenterStart) {
                        FeedCaption("Starter pack by @${by.handle}")
                    }
                }
            }
        }
        info.description?.let { Text(it, localise = false, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp)) }
        people(info.members)?.let {
            Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }
        val list = pack.people
        if (list != null) Button(
            enabled = !busy, modifier = Modifier.padding(top = 8.dp),
            onClick = {
                if (owner == null) onSignIn()
                else {
                    busy = true
                    changeLists(context, done = { busy = false }) {
                        val left = StarterPackRules.toFollow(Graph.atp.allMembers(list), owner.substringBefore('|'), ::following)
                        if (left.isEmpty()) toast(context, "You already follow everyone here") else asking = left
                    }
                }
            },
        ) { Text(if (owner == null) "Sign in to follow everyone" else "Follow everyone") }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
    asking?.let { left ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(if (left.size == 1) "Follow 1 person?" else "Follow ${left.size} people?") },
            text = { Text("Their posts will show up in Following. You can unfollow anyone later.") },
            confirmButton = {
                TextButton(onClick = {
                    asking = null
                    if (owner != null) {
                        busy = true
                        changeLists(context, done = { busy = false }) {
                            Graph.atp.followAll(left.map { it.did }, owner)
                            toast(context, "You now follow everyone here")
                        }
                    }
                }) { Text("Follow") }
            },
            dismissButton = { TextButton(onClick = { asking = null }) { Text("Cancel") } },
        )
    }
}

/** The starter packs someone made. */
@Composable
fun StarterPacksScreen(actor: String, nav: Nav, onBack: () -> Unit) {
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Starter packs") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        val vm = viewModel(key = "starter-packs-${Graph.offline.owner()}-$actor") { PagedVm<FeedInfo> { cursor -> Graph.atp.starterPacksBy(actor, cursor) } }
        PagedList(vm, Modifier.padding(top = pad.calculateTopPadding()), empty = "No starter packs yet") {
            SharedCard(it, nav, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
    }
}

private fun people(count: Int): String? = when {
    count == 1 -> "1 person"
    count > 0 -> "${compact(count)} people"
    else -> null
}

@Composable
private fun SharedPicture(info: FeedInfo, size: Dp) {
    if (info.type != "pack") FeedPicture(info.avatar, size)
    else Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(size)) {
        Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Groups, null, Modifier.size(size / 2)) }
    }
}

/** A starter pack, feed or list as a card, in a post or a list of them. */
@Composable
internal fun SharedCard(info: FeedInfo, nav: Nav, modifier: Modifier = Modifier) {
    val prefs by Graph.store.moderation.collectAsState()
    if (info.hidden(prefs)) return
    Surface(
        shape = RoundedCornerShape(16.dp), color = Color.Transparent, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        onClick = { if (info.type == "pack") nav.starterPack(info.uri) else nav.feed(info.uri) },
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SharedPicture(info, 44.dp)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(info.name, localise = false, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    info.creator?.let {
                        FeedCaption(when (info.type) { "pack" -> "Starter pack by @${it.handle}"; "list" -> "List by @${it.handle}"; else -> "Feed by @${it.handle}" })
                    }
                }
            }
            info.description?.let { Text(it, localise = false, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp)) }
            if (info.type != "feed") people(info.members)?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

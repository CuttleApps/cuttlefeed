@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.shoalapps.blobfish.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.shoalapps.blobfish.Graph
import io.github.shoalapps.blobfish.data.Post
import io.github.shoalapps.blobfish.data.TwitterParse
import io.github.shoalapps.common.ui.LocalisedIcon as Icon
import io.github.shoalapps.common.ui.LocalisedText as Text
import kotlinx.coroutines.launch

/*
 * Twitter's part of each tab. It has no screens of its own: Home, Search, Notifications and You show
 * these in place, and posts and profiles open in the same screens as Bluesky's.
 */

/** Whether Twitter is one of your sources. */
@Composable
internal fun twitterAdded(): Boolean {
    val settings by Graph.store.settings.collectAsState()
    return settings.showX && (XAccounts.any || settings.homeSource == HomeSource.TWITTER.key)
}

/** Shows [content] once you're signed in to Twitter, starting afresh for another account; asks you to sign in until then. */
@Composable
internal fun WithTwitter(nav: Nav, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val account = XAccounts.generation
    val signedIn = remember(account) { XView.signedIn }
    // Loading the website holds up drawing for a moment, so the screen itself comes first.
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        placed = true
    }
    androidx.compose.foundation.layout.Box(modifier) {
        when {
            !signedIn -> Message("Sign in to ${XBrand.name} to see this.", "Sign in", nav.twitterSignIn)
            !placed -> CenterLoading()
            else -> key(account) { content() }
        }
    }
}

/** Twitter on Home: "For you", or who you follow, newest first. */
@Composable
internal fun TwitterHome(nav: Nav, following: Boolean) = WithTwitter(nav) {
    val twitter = remember(nav) { nav.onTwitter() }
    val vm = remember(following) { XFeeds.home(following) }
    val opened = remember(vm) { android.os.SystemClock.elapsedRealtime() }
    LaunchedEffect(vm.items.isNotEmpty()) {
        if (vm.items.isNotEmpty() && io.github.shoalapps.blobfish.BuildConfig.DEBUG)
            android.util.Log.d("XTiming", "first feed visible after ${android.os.SystemClock.elapsedRealtime() - opened}ms")
    }
    ReadingFeedList(vm, tab = "home") { FeedRow(it, twitter) }
}

/** Posts on Twitter for a search, newest first. */
@Composable
internal fun TwitterResults(query: String, nav: Nav, modifier: Modifier = Modifier) = WithTwitter(nav, modifier) {
    val twitter = remember(nav) { nav.onTwitter() }
    val vm = viewModel(key = "x-search-${XAccounts.generation}-$query") { PagedVm { c -> XBridge.search(query, c) } }
    key(vm) { PagedList(vm, empty = "No posts found. Try another search.", tab = "search") { FeedRow(it, twitter) } }
}

/** What happened on Twitter, as its website lists it. */
@Composable
internal fun TwitterNotices(nav: Nav) = WithTwitter(nav) {
    val twitter = remember(nav) { nav.onTwitter() }
    val context = LocalContext.current
    val vm = viewModel(key = "x-notices-${XAccounts.generation}") { PagedVm { c -> XBridge.notifications(c) } }
    key(vm) {
        PagedList(vm, empty = "No notifications in this view", tab = "notifications", header = {
            item {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                    Text("${XBrand.name} only says what's new while it's open here, so these don't come as phone notifications.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (vm.error != null) TextButton(onClick = { openLink(context, "https://x.com/notifications") }) { Text("Open on ${XBrand.name}") }
                }
            }
        }) { TwitterNoticeRow(it, twitter) }
    }
}

/** You on Twitter: your profile, in the same screen as anyone's. */
@Composable
internal fun TwitterYou(nav: Nav, onSettings: () -> Unit, chips: @Composable () -> Unit) {
    val account = XAccounts.generation
    // null: still looking; "": couldn't tell who you are.
    val me by produceState(XIdentity.author?.handle, account) { value = if (XView.signedIn) XBridge.myHandle().orEmpty() else null }
    val handle = me
    if (!handle.isNullOrEmpty()) {
        val twitter = remember(nav) { nav.onTwitter() }
        key(account, handle) { ProfileScreen(TwitterParse.PREFIX + "@" + handle, twitter, onBack = null, onSettings = onSettings, onAccounts = nav.accounts, chips = chips) }
        return
    }
    Scaffold(contentWindowInsets = WindowInsets(0), topBar = {
        Column {
            TopAppBar(title = {}, actions = {
                IconButton(onClick = nav.accounts) { Icon(Icons.Rounded.SwitchAccount, "Switch account") }
                IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, "Settings") }
            })
            chips()
        }
    }) { pad ->
        WithTwitter(nav, Modifier.padding(top = pad.calculateTopPadding())) {
            if (handle == null) CenterLoading() else Message("Couldn't load your ${XBrand.name} profile")
        }
    }
}

/** Twitter's own sign-in page, with a way back. Leaving without signing in goes back to the account from before. */
@Composable
internal fun TwitterSignInScreen(onDone: () -> Unit, onBack: () -> Unit) {
    LaunchedEffect(Unit) {
        // Signing in happens on the website, so look now and then until it's done.
        while (!XView.signedIn) kotlinx.coroutines.delay(1000)
        XAccounts.doneAdding()
        Graph.store.updateSettings { it.copy(showX = true, homeSource = HomeSource.TWITTER.key) }
        onDone()
    }
    fun leave() { XAccounts.doneAdding(); onBack() }
    androidx.activity.compose.BackHandler { leave() }
    Scaffold(contentWindowInsets = WindowInsets(0), topBar = {
        TopAppBar(
            title = { Text("Sign in to ${XBrand.name}") },
            navigationIcon = { IconButton(onClick = ::leave) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
        )
    }) { pad -> XScreen(Modifier.padding(top = pad.calculateTopPadding()).imePadding()) }
}

/** A new Twitter post, in the same sheet as a Bluesky one. Replies can't be sent safely, and it says so. */
@Composable
internal fun TwitterComposer(replyTo: Post?, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(onDismissRequest = { if (!busy) onDone() }, sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { !busy || it != androidx.compose.material3.SheetValue.Hidden },
    )) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(enabled = !busy, onClick = onDone) { Icon(Icons.Rounded.Close, "Close") }
                Text(if (replyTo != null) "Reply to ${replyTo.author.name}" else "New post", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (replyTo == null) {
                    Text("${LIMIT - text.length}", localise = false, color = if (text.length > LIMIT) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(enabled = text.isNotBlank() && text.length <= LIMIT && !busy, modifier = Modifier.padding(start = 12.dp), onClick = {
                        busy = true
                        problem = null
                        scope.launch {
                            val sent = XBridge.compose(text.trim(), null)
                            busy = false
                            if (sent) { toast(context, "Posted"); onDone() } else problem = "Couldn't post; try again"
                        }
                    }) { Text(if (busy) "Posting…" else "Post") }
                }
            }
            if (replyTo != null) {
                val id = replyTo.uri.removePrefix(TwitterParse.PREFIX)
                Text("CuttleFeed can't reply on ${XBrand.name} yet: its website may send a reply as a new post. You can write it on ${XBrand.name} instead.", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 12.dp))
                Button(enabled = id.isNotEmpty() && id.all(Char::isDigit), onClick = { openLink(context, "https://x.com/i/status/$id"); onDone() }) { Text("Open on ${XBrand.name}") }
            } else {
                Text(XIdentity.author?.let { "@${it.handle} · ${XBrand.name}" } ?: XBrand.name, localise = false, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = !busy, placeholder = { Text("What's happening?") }, minLines = 4)
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
                Text("Pictures and videos can't be added to ${XBrand.name} posts here yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

private const val LIMIT = 280

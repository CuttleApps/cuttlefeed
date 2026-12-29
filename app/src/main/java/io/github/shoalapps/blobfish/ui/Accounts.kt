@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.shoalapps.blobfish.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.shoalapps.blobfish.Graph
import io.github.shoalapps.blobfish.R
import io.github.shoalapps.blobfish.data.AccountList
import io.github.shoalapps.common.ui.LocalisedIcon as Icon
import io.github.shoalapps.common.ui.LocalisedText as Text
import kotlinx.coroutines.launch

/** Twitter's name and logo, or X's when you'd rather call it that. */
object XBrand {
    val name: String get() = if (Graph.store.settings.value.twitterNames) "Twitter" else "X"
    val logo: Int get() = if (Graph.store.settings.value.twitterNames) R.drawable.logo_twitter else R.drawable.logo_x
    /** Twitter's blue for the bird; X is black. */
    val colour: Color get() = if (Graph.store.settings.value.twitterNames) Color(0xFF1D9BF0) else Color.Black
}

private val BlueskyBlue = Color(0xFF1083FE)
private val LemmyGreen = Color(0xFF00856A)
private val RssOrange = Color(0xFFD9660A)

/** A service's logo on a small coloured disc. */
@Composable
fun ServiceLogo(logo: Int, colour: Color, size: Dp, modifier: Modifier = Modifier) = ServiceLogo(painterResource(logo), colour, size, modifier)

@Composable
private fun ServiceLogo(logo: Painter, colour: Color, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(colour), contentAlignment = Alignment.Center) {
        Icon(logo, null, Modifier.size(size * 0.58f), tint = Color.White)
    }
}

/**
 * Everything CuttleFeed reads from, each kind in a card of its own: the accounts you have there, with the
 * ones in use ticked, and a way to add, switch and remove. Choosing one shows it on Home.
 */
@Composable
fun AccountSwitcher(nav: Nav, onDismiss: () -> Unit, onSignInBluesky: () -> Unit, onHome: () -> Unit) {
    val context = LocalContext.current
    val settings by Graph.store.settings.collectAsState()
    val session by Graph.store.session.collectAsState()
    val bluesky by Graph.store.accounts.collectAsState()
    val lemmy by Graph.store.lemmy.collectAsState()
    val otherLemmy by Graph.store.otherLemmy.collectAsState()
    val rss by Graph.rss.state.collectAsState()
    LaunchedEffect(Unit) { Graph.rss.load() }
    fun show(source: HomeSource) { Graph.store.updateSettings { it.copy(homeSource = source.key) }; onDismiss(); onHome() }
    // When the source on Home has just lost its last account.
    fun left(source: HomeSource) { if (settings.homeSource == source.key) Graph.store.updateSettings { it.copy(homeSource = HomeSource.BLUESKY.key) } }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Text("Accounts and sources", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp))
            Text("Tap one to see it on Home. All puts them in one list.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))

            SourceCard(painterResource(R.drawable.logo_bluesky), BlueskyBlue, "Bluesky", "Not signed in", if (bluesky.isEmpty()) "Sign in" else "Add", onAdd = { onDismiss(); onSignInBluesky() }, empty = bluesky.isEmpty()) {
                bluesky.forEach { a ->
                    val key = AccountList.key(a)
                    val inUse = session?.let { AccountList.key(it) == key } == true
                    AccountRow(
                        { Avatar(if (inUse) Graph.myAvatar else null, 32.dp) }, "@${a.handle}", null, inUse,
                        "Sign out", onRemove = { Graph.signOut(key) },
                    ) { if (!inUse) Graph.switchAccount(key); show(HomeSource.BLUESKY) }
                }
            }

            val me = XIdentity.author
            val twitter = XAccounts.accounts
            // Signed in, but its website hasn't said yet who as.
            val unnamed = twitter.isEmpty() && XAccounts.any
            fun useTwitter() { Graph.store.updateSettings { it.copy(showX = true) }; show(HomeSource.TWITTER) }
            fun leaveTwitter(handle: String?) { XAccounts.signOut(handle); if (!XAccounts.any) left(HomeSource.TWITTER) }
            SourceCard(painterResource(XBrand.logo), XBrand.colour, XBrand.name, "Not signed in", if (XAccounts.any) "Add" else "Sign in", onAdd = {
                if (XAccounts.any) XAccounts.startAdding()
                onDismiss()
                nav.twitterSignIn()
            }, empty = !XAccounts.any) {
                if (unnamed) AccountRow({ Avatar(me?.avatar, 32.dp) }, me?.name ?: "Signed in", me?.let { "@${it.handle}" }, true, "Sign out", onRemove = { leaveTwitter(null) }) { useTwitter() }
                twitter.forEach { a ->
                    val inUse = me != null && XAccountList.same(me.handle, a.handle)
                    AccountRow({ Avatar(a.avatar, 32.dp) }, a.name ?: "@${a.handle}", "@${a.handle}", inUse, "Sign out", onRemove = { leaveTwitter(a.handle) }) {
                        if (!inUse) XAccounts.switchTo(a.handle)
                        useTwitter()
                    }
                }
            }

            val community = lemmy
            SourceCard(rememberVectorPainter(Icons.Rounded.Forum), LemmyGreen, "Lemmy", "Communities on many servers", "Add", onAdd = { onDismiss(); nav.sources("lemmy") }, empty = community == null) {
                if (community != null) AccountRow(
                    null, if (community.signedIn) community.name else community.host, if (community.signedIn) community.host else "Reading without an account", true,
                    if (community.signedIn) "Sign out" else "Remove",
                    onRemove = {
                        if (community.signedIn) signOutLemmy(context, community)
                        else { Graph.store.setLemmy(null, leaving = true); left(HomeSource.LEMMY) }
                    },
                ) { show(HomeSource.LEMMY) }
                otherLemmy.forEach { a ->
                    AccountRow(null, a.name, a.host, false, "Sign out", onRemove = { signOutLemmy(context, a) }) { switchLemmy(context, a); show(HomeSource.LEMMY) }
                }
            }

            SourceCard(rememberVectorPainter(Icons.Rounded.RssFeed), RssOrange, "RSS", "Websites, blogs and podcasts", "Add", onAdd = { onDismiss(); nav.sources("rss") }, empty = rss.feeds.isEmpty()) {
                AccountRow(null, if (rss.feeds.size == 1) "1 feed" else "${rss.feeds.size} feeds", "Kept on this phone", true, "Manage feeds", onRemove = { onDismiss(); nav.sources("rss") }, localise = true) { show(HomeSource.RSS) }
            }
        }
    }
}

/** One kind of source: its logo and name, a button to add to it, and what you have there. */
@Composable
private fun SourceCard(logo: Painter, colour: Color, name: String, about: String, add: String, onAdd: () -> Unit, empty: Boolean, rows: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Column(Modifier.padding(bottom = if (empty) 0.dp else 6.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = if (empty) 8.dp else 2.dp), verticalAlignment = Alignment.CenterVertically) {
                ServiceLogo(logo, colour, 32.dp)
                Column(Modifier.padding(horizontal = 12.dp).weight(1f)) {
                    Text(name, localise = false, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (empty) Text(about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val label = io.github.shoalapps.blobfish.AppLanguage.text(add) + ": " + name
                val described = Modifier.semantics { contentDescription = label }
                if (empty) FilledTonalButton(onClick = onAdd, modifier = described) { Text(add) }
                else TextButton(onClick = onAdd, modifier = described) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                    Text(add, modifier = Modifier.padding(start = 6.dp))
                }
            }
            if (!empty) rows()
        }
    }
}

/** An account, ticked while it's the one in use. Its menu holds the way out. */
@Composable
private fun AccountRow(avatar: (@Composable () -> Unit)?, title: String, subtitle: String?, inUse: Boolean, remove: String, onRemove: () -> Unit, localise: Boolean = false, onClick: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 4.dp)) {
        Row(
            Modifier.weight(1f).clickable(onClick = onClick).padding(start = 16.dp, top = 8.dp, bottom = 8.dp)
                .semantics(mergeDescendants = true) { selected = inUse; role = Role.RadioButton },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (avatar != null) avatar()
            // Without a picture the name lines up with the service's.
            Column(Modifier.padding(start = if (avatar != null) 12.dp else 44.dp, end = 8.dp).weight(1f)) {
                Text(title, localise = localise, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (inUse) Icon(Icons.Rounded.CheckCircle, "In use", tint = MaterialTheme.colorScheme.primary)
        }
        Box {
            IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, "More options for $title") }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text(remove) }, onClick = { open = false; onRemove() })
            }
        }
    }
}

/**
 * Choosing a server: Bluesky's, or your own address. Checked before it's saved.
 * [appView] picks between a hosting provider (where accounts live) and an AppView (which builds feeds).
 */
@Composable
fun ServerDialog(appView: Boolean, onDismiss: () -> Unit) {
    val settings by Graph.store.settings.collectAsState()
    val current = if (appView) settings.appView else settings.server
    val isDefault = if (appView) current.isBlank() else current == io.github.shoalapps.blobfish.data.Settings.DEFAULT_SERVER
    var custom by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(!isDefault) }
    var address by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(if (isDefault) "" else current) }
    var error by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var busy by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun save(value: String) = Graph.store.updateSettings { if (appView) it.copy(appView = value) else it.copy(server = value) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (appView) "AppView" else "Hosting provider") },
        text = {
            Column {
                Text(
                    if (appView) "The service that builds your feeds, profiles and threads. Bluesky runs the main one; others, like community-run AppViews, can be used instead."
                    else "Where your account lives. Bluesky Social for most people; your own address if your account is on another server (a PDS).",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Choice(if (appView) "Bluesky" else "Bluesky Social", !custom) { custom = false }
                Choice("Custom", custom) { custom = true }
                if (custom) androidx.compose.material3.OutlinedTextField(
                    address, { address = it; error = null }, Modifier.fillMaxWidth().padding(top = 4.dp),
                    label = { Text("Address") }, placeholder = { Text(if (appView) "appview.example.com" else "pds.example.com") }, singleLine = true,
                    isError = error != null, supportingText = error?.let { { Text(it) } },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri),
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(enabled = !busy && (!custom || address.isNotBlank()), onClick = {
                if (!custom) { save(if (appView) "" else io.github.shoalapps.blobfish.data.Settings.DEFAULT_SERVER); onDismiss(); return@TextButton }
                busy = true
                scope.launch {
                    runCatching { Graph.atp.checkServer(address, appView) }
                        .onSuccess { save(it); onDismiss() }
                        .onFailure { error = friendly(it) }
                    busy = false
                }
            }) { Text(if (busy) "Checking…" else "Save") }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp)
            .semantics(mergeDescendants = true) { this.selected = selected; role = Role.RadioButton },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.RadioButton(selected, onClick = null)
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }
}

/** A server's address without the https://. */
fun shortHost(url: String) = url.removePrefix("https://").removePrefix("http://").trimEnd('/')

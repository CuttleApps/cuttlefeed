package io.github.shoalapps.blobfish.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.shoalapps.blobfish.AppLanguage
import io.github.shoalapps.blobfish.Graph
import io.github.shoalapps.blobfish.data.Lemmy
import io.github.shoalapps.blobfish.data.LemmyAccount
import io.github.shoalapps.blobfish.data.LemmyBlocks
import io.github.shoalapps.blobfish.data.LemmyComment
import io.github.shoalapps.blobfish.data.LemmyCommunity
import io.github.shoalapps.blobfish.data.LemmyEdits
import io.github.shoalapps.blobfish.data.LemmyPerson
import io.github.shoalapps.blobfish.data.LemmyPost
import io.github.shoalapps.common.ui.LocalisedIcon as Icon
import io.github.shoalapps.common.ui.LocalisedText as Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class Asking { EDIT, DELETE, REPORT, BLOCK_PERSON, BLOCK_COMMUNITY }

private fun say(context: Context, words: String) = toast(context, AppLanguage.translate(words))

/** What can be done with a post besides voting: change or delete your own; report or block anyone else's. */
@Composable
internal fun LemmyPostMenu(post: LemmyPost, account: LemmyAccount) {
    val context = LocalContext.current
    var asking by remember(post.id) { mutableStateOf<Asking?>(null) }
    val close = { asking = null }
    LemmyMenu("More options for this post", account.wrote(post.author), community = true) { choice -> if (account.signedIn) asking = choice else withLemmy(context) { null } }
    when (asking) {
        Asking.EDIT -> EditPostDialog(post, account, close)
        Asking.DELETE -> SureDialog("Delete this post?", "Its comments stay on the server, but nobody can find them from here.", "Delete", close) {
            Graph.lemmy.deletePost(account, post.id)
            LemmyEdits.changed(LemmyEdits.of(post).copy(deleted = true))
            say(context, "Post deleted")
        }
        Asking.REPORT -> WordsDialog("Report this post", hint = "What's wrong? Moderators will read this.", button = "Send report", onDismiss = close) { why ->
            Graph.lemmy.reportPost(account, post.id, why)
            say(context, "Report sent to the moderators")
        }
        Asking.BLOCK_PERSON -> BlockPersonDialog(post.author, account, close)
        Asking.BLOCK_COMMUNITY -> SureDialog("Block ${post.community.handle(account.host)}?", "You won't see posts from this community. You can undo this under Feeds, Lemmy.", "Block", close) {
            Graph.lemmy.blockCommunity(account, post.community.id, true)
            LemmyEdits.block(post.community, true)
        }
        null -> {}
    }
}

@Composable
internal fun LemmyCommentMenu(comment: LemmyComment, account: LemmyAccount) {
    val context = LocalContext.current
    var asking by remember(comment.id) { mutableStateOf<Asking?>(null) }
    val close = { asking = null }
    LemmyMenu("More options for this comment", account.wrote(comment.author), community = false) { choice -> if (account.signedIn) asking = choice else withLemmy(context) { null } }
    when (asking) {
        Asking.EDIT -> WordsDialog("Edit your comment", comment.text, button = "Save", onDismiss = close) { text ->
            Graph.lemmy.editComment(account, comment.id, text)
            LemmyEdits.changed(comment.copy(text = text))
        }
        Asking.DELETE -> SureDialog("Delete this comment?", null, "Delete", close) {
            Graph.lemmy.deleteComment(account, comment.id)
            LemmyEdits.changed(comment.copy(gone = true))
        }
        Asking.REPORT -> WordsDialog("Report this comment", hint = "What's wrong? Moderators will read this.", button = "Send report", onDismiss = close) { why ->
            Graph.lemmy.reportComment(account, comment.id, why)
            say(context, "Report sent to the moderators")
        }
        Asking.BLOCK_PERSON -> BlockPersonDialog(comment.author, account, close)
        Asking.BLOCK_COMMUNITY, null -> {}
    }
}

@Composable
private fun LemmyMenu(label: String, mine: Boolean, community: Boolean, onChoose: (Asking) -> Unit) {
    var open by remember { mutableStateOf(false) }
    @Composable
    fun choice(words: String, icon: ImageVector, what: Asking) = DropdownMenuItem(text = { Text(words) }, leadingIcon = { Icon(icon, null) }, onClick = { open = false; onChoose(what) })
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, label, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (mine) {
                choice("Edit", Icons.Rounded.Edit, Asking.EDIT)
                choice("Delete", Icons.Rounded.Delete, Asking.DELETE)
            } else {
                choice("Block account", Icons.Rounded.Block, Asking.BLOCK_PERSON)
                if (community) choice("Block community", Icons.Rounded.Block, Asking.BLOCK_COMMUNITY)
                choice("Report", Icons.Rounded.Flag, Asking.REPORT)
            }
        }
    }
}

@Composable
private fun BlockPersonDialog(person: LemmyPerson, account: LemmyAccount, onDismiss: () -> Unit) =
    SureDialog("Block ${person.handle(account.host)}?", "You won't see their posts or comments. You can undo this under Feeds, Lemmy.", "Block", onDismiss) {
        Graph.lemmy.blockPerson(account, person.id, true)
        LemmyEdits.block(person, true)
    }

/** Asks once more, then does it. If that fails, it says why and can be tried again. */
@Composable
private fun SureDialog(title: String, about: String?, button: String, onDismiss: () -> Unit, act: suspend () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = if (about == null && error == null) null else ({ Text(error ?: about.orEmpty(), color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }),
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true; error = null
                scope.launch { try { act(); onDismiss() } catch (e: CancellationException) { throw e } catch (e: Exception) { error = friendly(e) } finally { busy = false } }
            }) { Text(button, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Writing something short: a reply, a changed comment or a report. If it can't be sent, what you wrote stays put. */
@Composable
internal fun WordsDialog(title: String, start: String = "", hint: String = "Markdown works here", button: String, onDismiss: () -> Unit, send: suspend (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf(start) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        // Only the buttons close it once there's something written.
        onDismissRequest = { if (!busy && (text.isBlank() || text == start)) onDismiss() },
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().focusRequester(focus), minLines = 4, maxLines = 12, isError = error != null, supportingText = { Text(error ?: hint) }) },
        confirmButton = {
            Button(enabled = text.isNotBlank() && text != start && !busy, onClick = {
                busy = true; error = null
                scope.launch {
                    try { send(text.trim()); onDismiss() } catch (e: CancellationException) { throw e } catch (e: Exception) { error = friendly(e) } finally { busy = false }
                }
            }) { Text(if (busy) "Sending…" else button) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun EditPostDialog(post: LemmyPost, account: LemmyAccount, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var title by rememberSaveable { mutableStateOf(post.title) }
    var body by rememberSaveable { mutableStateOf(post.body) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val changed = title != post.title || body != post.body
    AlertDialog(
        onDismissRequest = { if (!busy && !changed) onDismiss() },
        title = { Text("Edit your post") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(title, { title = it.replace('\n', ' ').take(Lemmy.TITLE.last) }, Modifier.fillMaxWidth(), enabled = !busy, label = { Text("Title") }, maxLines = 4)
                OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth(), enabled = !busy, label = { Text("Text (optional)") }, minLines = 4, maxLines = 10, isError = error != null, supportingText = { Text(error ?: "Markdown works here") })
            }
        },
        confirmButton = {
            Button(enabled = changed && !busy && title.trim().length in Lemmy.TITLE, onClick = {
                busy = true; error = null
                scope.launch {
                    try {
                        Graph.lemmy.editPost(account, post.id, title.trim(), body.trim())
                        LemmyEdits.changed(post.copy(title = title.trim(), body = body.trim()))
                        onDismiss()
                    } catch (e: CancellationException) { throw e } catch (e: Exception) { error = friendly(e) } finally { busy = false }
                }
            }) { Text(if (busy) "Saving…" else "Save") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Everyone and everything you've blocked on this server, to let them back in. */
@Composable
internal fun LemmyBlocksDialog(account: LemmyAccount, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var blocks by remember { mutableStateOf<LemmyBlocks?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(account, attempt) {
        error = null
        try { blocks = Graph.lemmy.blocks(account) } catch (e: CancellationException) { throw e } catch (e: Exception) { error = friendly(e) }
    }
    fun allow(person: LemmyPerson) = withLemmy(context) { me ->
        try { Graph.lemmy.blockPerson(me, person.id, false); LemmyEdits.block(person, false); blocks = blocks?.let { it.copy(people = it.people - person) }; null } catch (e: CancellationException) { throw e } catch (e: Exception) { e }
    }
    fun allow(community: LemmyCommunity) = withLemmy(context) { me ->
        try { Graph.lemmy.blockCommunity(me, community.id, false); LemmyEdits.block(community, false); blocks = blocks?.let { it.copy(communities = it.communities - community) }; null } catch (e: CancellationException) { throw e } catch (e: Exception) { e }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Blocked on Lemmy") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val now = blocks
                when {
                    error != null -> { Text(error.orEmpty()); TextButton(onClick = { attempt++ }) { Text("Try again") } }
                    now == null -> CenterLoading()
                    now.people.isEmpty() && now.communities.isEmpty() -> Text("You haven't blocked anyone.")
                    else -> {
                        now.people.forEach { BlockedRow(it.handle(account.host)) { allow(it) } }
                        now.communities.forEach { BlockedRow("!" + it.address) { allow(it) } }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun BlockedRow(name: String, onUnblock: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(name, localise = false, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 8.dp))
    TextButton(onClick = onUnblock) { Text("Unblock") }
}

package io.github.shoalapps.blobfish.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.shoalapps.blobfish.Graph
import io.github.shoalapps.blobfish.data.Author
import io.github.shoalapps.blobfish.data.FeedInfo
import io.github.shoalapps.blobfish.data.Membership
import io.github.shoalapps.blobfish.data.addToList
import io.github.shoalapps.blobfish.data.createList
import io.github.shoalapps.blobfish.data.graphemeCount
import io.github.shoalapps.blobfish.data.listsWith
import io.github.shoalapps.blobfish.data.removeFromList
import io.github.shoalapps.common.ui.LocalisedText as Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Bluesky's longest name for a list. */
private const val NAME_LENGTH = 64

/** Changes to lists outlast the dialog they're made in. */
internal fun changeLists(context: Context, done: () -> Unit = {}, work: suspend () -> Unit) {
    val app = context.applicationContext
    Graph.scope.launch(Dispatchers.Main) {
        try { work() } catch (e: CancellationException) { throw e } catch (e: Exception) { toast(app, friendly(e)) } finally { done() }
    }
}

/** Which of your lists someone is on. Each tick is saved as you tap it. */
@Composable
internal fun ListsDialog(person: Author, owner: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var lists by remember { mutableStateOf<List<Membership>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var tries by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(emptySet<String>()) }
    var naming by remember { mutableStateOf(false) }
    LaunchedEffect(tries) {
        problem = null
        try { lists = Graph.atp.listsWith(person.did, owner) } catch (e: CancellationException) { throw e } catch (e: Exception) { problem = friendly(e) }
    }
    fun toggle(m: Membership) {
        val uri = m.list.uri
        if (uri in busy) return
        busy = busy + uri
        changeLists(context, done = { busy = busy - uri }) {
            val item = if (m.item == null) Graph.atp.addToList(uri, person.did, owner) else { Graph.atp.removeFromList(m.item, owner); null }
            lists = lists?.map { if (it.list.uri == uri) it.copy(item = item) else it }
        }
    }
    if (naming) {
        NewListDialog(onDismiss = { naming = false }) { name ->
            naming = false
            changeLists(context) {
                val uri = Graph.atp.createList(name, owner)
                // Shown before the person is on it, so a failure in between leaves something to tap.
                lists = listOf(Membership(FeedInfo("list", uri, name, null, null, null), null)) + lists.orEmpty()
                val item = Graph.atp.addToList(uri, person.did, owner)
                lists = lists?.map { if (it.list.uri == uri) it.copy(item = item) else it }
            }
        }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lists with @${person.handle}") },
        text = {
            val mine = lists
            when {
                problem != null -> Message(problem.orEmpty(), "Try again") { tries++ }
                mine == null -> CenterLoading()
                mine.isEmpty() -> Text("You have no lists yet. A list shows the posts of the people on it, and nothing else.")
                else -> LazyColumn {
                    items(mine, key = { it.list.uri }) { m ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(m.item != null, enabled = m.list.uri !in busy, role = Role.Checkbox) { toggle(m) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(m.item != null, onCheckedChange = null, enabled = m.list.uri !in busy)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(m.list.name, localise = false, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (m.list.moderation) FeedCaption("Moderation list")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = { if (lists != null) TextButton(onClick = { naming = true }) { Text("New list") } },
    )
}

@Composable
internal fun NewListDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    val long = graphemeCount(name.trim()) > NAME_LENGTH
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New list") },
        text = {
            Column {
                Text("Anyone on Bluesky can see your lists and who is on them.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(name, { name = it }, label = { Text("List name") }, singleLine = true, isError = long,
                    supportingText = if (long) ({ Text("That name is too long.") }) else null, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank() && !long, onClick = { onCreate(name.trim()) }) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

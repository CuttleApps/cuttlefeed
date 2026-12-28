@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.shoalapps.blobfish.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.shoalapps.blobfish.Graph
import io.github.shoalapps.blobfish.data.Lemmy
import io.github.shoalapps.blobfish.data.LemmyAccount
import io.github.shoalapps.blobfish.data.LemmyCommunity
import io.github.shoalapps.blobfish.data.LemmyLanguage
import io.github.shoalapps.blobfish.data.WebAddress
import io.github.shoalapps.common.ui.LocalisedIcon as Icon
import io.github.shoalapps.common.ui.LocalisedText as Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Writes a Lemmy post: first a community, unless you came from one, then a title and whatever goes with it. */
@Composable
fun LemmyWriteScreen(to: String?, onBack: () -> Unit, onPosted: (Long) -> Unit) {
    val scope = rememberCoroutineScope()
    val account = Graph.store.lemmy.collectAsState().value?.takeIf { it.signedIn }
    var address by rememberSaveable { mutableStateOf(to) }
    var community by remember { mutableStateOf<LemmyCommunity?>(null) }
    var title by rememberSaveable { mutableStateOf("") }
    var link by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var nsfw by rememberSaveable { mutableStateOf(false) }
    // The language's number on this server and its name, or neither to leave it to the server.
    var language by rememberSaveable { mutableStateOf<Long?>(null) }
    var languageName by rememberSaveable { mutableStateOf<String?>(null) }
    var choosing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var leaving by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    val written = title.isNotBlank() || link.isNotBlank() || body.isNotBlank()
    fun back() { if (busy) return; if (written) leaving = true else onBack() }
    BackHandler(enabled = written || busy) { back() }
    LaunchedEffect(address, account, attempt) {
        val wanted = address ?: return@LaunchedEffect
        if (account == null || community?.address == wanted) return@LaunchedEffect
        error = null
        try { community = Graph.lemmy.community(account, if (wanted.substringAfter('@') == account.host) wanted.substringBefore('@') else wanted) }
        catch (e: CancellationException) { throw e } catch (e: Exception) { error = friendly(e) }
    }
    val badLink = link.isNotBlank() && WebAddress.typed(link) == null
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text(if (address == null) "Choose a community" else "New post") },
                navigationIcon = { IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                actions = {
                    if (address != null) Button(
                        enabled = !busy && account != null && community != null && title.trim().length in Lemmy.TITLE && !badLink,
                        modifier = Modifier.padding(end = 12.dp),
                        onClick = {
                            val me = account ?: return@Button
                            val where = community ?: return@Button
                            busy = true; error = null
                            scope.launch {
                                try { onPosted(Graph.lemmy.write(me, where.id, title, link, body, nsfw, language).id) }
                                // What you wrote stays put.
                                catch (e: CancellationException) { throw e } catch (e: Exception) { error = friendly(e); busy = false }
                            }
                        },
                    ) { Text(if (busy) "Posting…" else "Post") }
                },
            )
        },
    ) { pad ->
        val inside = Modifier.padding(top = pad.calculateTopPadding())
        when {
            account == null -> Message("Sign in to Lemmy first, on the Feeds screen")
            address == null -> CommunityChoice(account, inside) { community = it; address = it.address }
            else -> Column(inside.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).wrapContentWidth().widthIn(max = 680.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("To !$address", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    TextButton(enabled = !busy, onClick = { address = null; community = null; error = null; language = null; languageName = null }) { Text("Change") }
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    if (community == null) TextButton(onClick = { attempt++ }) { Text("Try again") }
                }
                OutlinedTextField(title, { title = it.replace('\n', ' ').take(Lemmy.TITLE.last) }, Modifier.fillMaxWidth(), enabled = !busy, label = { Text("Title") }, maxLines = 4)
                OutlinedTextField(
                    link, { link = it }, Modifier.fillMaxWidth(), enabled = !busy, label = { Text("Link (optional)") }, singleLine = true, isError = badLink,
                    supportingText = if (badLink) ({ Text("That doesn't look like a web address.") }) else null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth(), enabled = !busy, label = { Text("Text (optional)") }, minLines = 6, supportingText = { Text("Markdown works here") })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Adult content", modifier = Modifier.weight(1f))
                    Switch(nsfw, { nsfw = it }, enabled = !busy)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Language", modifier = Modifier.weight(1f))
                    TextButton(enabled = !busy && community != null, onClick = { choosing = true }) { Text(languageName ?: "Automatic", localise = languageName == null) }
                }
            }
        }
    }
    val where = community
    if (choosing && account != null && where != null) LanguageChoice(account, where, onDismiss = { choosing = false }) { language = it?.id; languageName = it?.name; choosing = false }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text("Discard this post?") },
        confirmButton = { TextButton(onClick = { leaving = false; onBack() }) { Text("Discard") } },
        dismissButton = { TextButton(onClick = { leaving = false }) { Text("Keep writing") } },
    )
}

/** The languages [community] takes. Null leaves the choice to the server. */
@Composable
private fun LanguageChoice(account: LemmyAccount, community: LemmyCommunity, onDismiss: () -> Unit, onChoose: (LemmyLanguage?) -> Unit) {
    var languages by remember { mutableStateOf<List<LemmyLanguage>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(account, community.id) {
        try { languages = Graph.lemmy.languages(account, community.id) } catch (e: CancellationException) { throw e } catch (e: Exception) { error = friendly(e) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Language") },
        text = {
            Column {
                val all = languages
                when {
                    error != null -> Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    all == null -> CenterLoading()
                    else -> {
                        if (all.size > 12) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search languages") }, singleLine = true)
                        LazyColumn(Modifier.heightIn(max = 360.dp)) {
                            if (query.isBlank()) item { LanguageRow { onChoose(null) } }
                            items(all.filter { it.name.contains(query.trim(), true) }, key = { it.id }) { l -> LanguageRow(l.name) { onChoose(l) } }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun LanguageRow(name: String? = null, onClick: () -> Unit) =
    Text(name ?: "Automatic", localise = name == null, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp))

@Composable
private fun CommunityChoice(account: LemmyAccount, modifier: Modifier, onChoose: (LemmyCommunity) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var asked by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(query) { if (query.trim() != asked) { kotlinx.coroutines.delay(500); asked = query.trim() } }
    val vm = communitiesVm(account, asked)
    Column(modifier) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text("Search communities") }, singleLine = true)
        androidx.compose.runtime.key(vm) {
            PagedList(vm, empty = "No communities found. Try another search.") { c -> CommunityRow(c, account, subscribe = false) { onChoose(c) } }
        }
    }
}

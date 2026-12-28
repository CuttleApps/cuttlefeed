package io.github.shoalapps.blobfish.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.shoalapps.blobfish.AppLanguage
import io.github.shoalapps.blobfish.Graph
import io.github.shoalapps.blobfish.data.Author
import io.github.shoalapps.blobfish.data.NotificationGroup
import io.github.shoalapps.blobfish.data.NotificationRules
import io.github.shoalapps.blobfish.data.TwitterParse
import io.github.shoalapps.blobfish.data.shortAgo
import io.github.shoalapps.common.ui.LocalisedIcon as Icon
import io.github.shoalapps.common.ui.LocalisedText as Text

private fun iconFor(reason: String) = when (reason) {
    "like", "like-via-repost" -> Icons.Rounded.Favorite
    "repost", "repost-via-repost", "quote" -> Icons.Rounded.Repeat
    "follow", "starterpack-joined", "contact-match" -> Icons.Rounded.PersonAdd
    "reply" -> Icons.AutoMirrored.Rounded.Reply
    "mention" -> Icons.Rounded.AlternateEmail
    "subscribed-post" -> Icons.Rounded.Edit
    "verified", "unverified" -> Icons.Rounded.Verified
    else -> Icons.Rounded.Notifications
}

/** One notification, or several alike: "Ana and 3 others liked your post", with their pictures. */
@Composable
internal fun NotificationGroupRow(group: NotificationGroup, nav: Nav) {
    val n = group.first
    val authors = group.authors
    val prefs by Graph.store.moderation.collectAsState()
    val words = remember(n, prefs) { NotificationRules.words(n, prefs) }
    fun open() {
        val post = NotificationRules.opens(n)
        val me = Graph.store.session.value?.did
        when {
            post != null -> nav.post(post)
            // Several new followers: the list of them all, newest first.
            n.reason == "follow" && authors.size > 1 && me != null -> nav.people("followers", me)
            else -> nav.profile(n.author.did)
        }
    }
    val who = AppLanguage.text(NotificationRules.who(authors))
    NoticeLayout(iconFor(n.reason), authors, AppLanguage.text(NotificationRules.says(n, who)) + " · " + shortAgo(n.at), words, group.read, nav, ::open)
}

/** Something that happened on Twitter, looking like the rest. Mostly told in Twitter's own words. */
@Composable
internal fun TwitterNoticeRow(n: TwitterParse.Notice, nav: Nav) {
    val says = n.says ?: AppLanguage.text(when (n.kind) {
        "reply" -> "${n.people.first().name} replied to you"
        "quote" -> "${n.people.first().name} quoted your post"
        else -> "${n.people.first().name} mentioned you"
    })
    NoticeLayout(iconFor(n.kind), n.people, says + (n.at?.let { " · " + shortAgo(it) } ?: ""), n.post?.text?.takeIf { it.isNotBlank() }, read = true, nav) {
        if (n.post != null) nav.post(n.post.uri) else n.people.firstOrNull()?.let { nav.profile(it.did) }
    }
}

@Composable
private fun NoticeLayout(icon: ImageVector, authors: List<Author>, says: String, words: String?, read: Boolean, nav: Nav, open: () -> Unit) {
    val background = if (read) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainer
    Row(
        Modifier.fillMaxWidth().background(background).clickable { open() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.padding(start = 14.dp).weight(1f)) {
            if (authors.size == 1) {
                authors.first().let { a -> Avatar(a.avatar, 32.dp, Modifier.semantics { contentDescription = a.name }.clickable { nav.profile(a.did) }) }
            } else if (authors.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                // Overlapping, each ringed in the row's own colour. The sentence below names them.
                authors.take(6).forEach { author ->
                    Box(Modifier.size(36.dp).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
                        Avatar(author.avatar, 32.dp)
                    }
                }
            }
            Text(
                says,
                localise = false,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (read) null else FontWeight.SemiBold,
                modifier = Modifier.padding(top = 6.dp),
            )
            words?.let {
                Text(it, localise = false, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!read) {
            val unread = AppLanguage.text("Unread")
            Box(Modifier.padding(start = 8.dp, top = 6.dp).size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).semantics { contentDescription = unread })
        }
    }
}

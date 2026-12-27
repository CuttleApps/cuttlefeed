package io.github.shoalapps.blobfish.data

import androidx.compose.runtime.mutableStateMapOf

/**
 * What you've just changed, deleted or blocked on Lemmy, so every screen agrees at once. The server
 * leaves all of it out, or sends the new words, the next time a screen loads.
 */
object LemmyEdits {
    private val posts = mutableStateMapOf<Long, LemmyPost>()
    private val comments = mutableStateMapOf<Long, LemmyComment>()
    private val people = mutableStateMapOf<Long, Boolean>()
    private val communities = mutableStateMapOf<Long, Boolean>()

    /** The post as it is now. Votes and counts come from whoever asked, as [LemmyVotes] looks after those. */
    fun of(post: LemmyPost): LemmyPost = posts[post.id]?.let { post.copy(title = it.title, body = it.body, deleted = it.deleted) } ?: post
    fun of(comment: LemmyComment): LemmyComment = comments[comment.id]?.let { comment.copy(text = it.text, gone = it.gone) } ?: comment

    fun blocked(person: LemmyPerson) = person.id != 0L && people[person.id] == true
    /** Whether a list leaves it out. */
    fun hidden(post: LemmyPost) = of(post).deleted || blocked(post.author) || communities[post.community.id] == true

    fun changed(post: LemmyPost) { posts[post.id] = post }
    fun changed(comment: LemmyComment) { comments[comment.id] = comment }
    fun block(person: LemmyPerson, block: Boolean) { people[person.id] = block }
    fun block(community: LemmyCommunity, block: Boolean) { communities[community.id] = block }

    fun clear() { posts.clear(); comments.clear(); people.clear(); communities.clear() }
}

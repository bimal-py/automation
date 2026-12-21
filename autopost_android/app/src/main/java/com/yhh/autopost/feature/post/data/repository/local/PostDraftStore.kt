package com.yhh.autopost.feature.post.data.repository.local

import com.yhh.autopost.feature.post.domain.entity.PostDraftEntity
import com.yhh.autopost.feature.post.domain.repository.PostDraftRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A one-slot mailbox: History drops a draft in, the Post tab takes it out.
 * A Channel (not a StateFlow) so the same draft is never applied twice.
 */
@Singleton
class PostDraftStore @Inject constructor() : PostDraftRepository {
    private val channel = Channel<PostDraftEntity>(Channel.CONFLATED)

    override fun send(draft: PostDraftEntity) {
        channel.trySend(draft)
    }

    override fun drafts(): Flow<PostDraftEntity> = channel.receiveAsFlow()
}

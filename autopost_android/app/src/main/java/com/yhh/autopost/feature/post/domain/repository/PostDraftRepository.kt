package com.yhh.autopost.feature.post.domain.repository

import com.yhh.autopost.feature.post.domain.entity.PostDraftEntity
import kotlinx.coroutines.flow.Flow

/** Hands a filled-in form from another screen (History) to the Post tab, once. */
interface PostDraftRepository {
    fun send(draft: PostDraftEntity)

    /** Each draft arrives once. */
    fun drafts(): Flow<PostDraftEntity>
}

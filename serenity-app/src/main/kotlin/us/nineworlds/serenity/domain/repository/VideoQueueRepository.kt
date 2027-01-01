package us.nineworlds.serenity.domain.repository

import us.nineworlds.serenity.core.model.VideoContentInfo

interface VideoQueueRepository {

    fun pollNext(): VideoContentInfo?

    fun previous(): VideoContentInfo?

    fun hasNext(): Boolean

    fun hasPrevious(): Boolean
}

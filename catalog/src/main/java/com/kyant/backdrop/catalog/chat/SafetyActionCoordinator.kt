package com.kyant.backdrop.catalog.chat

import android.content.Context
import com.kyant.backdrop.catalog.chat.cache.ChatCacheRepository
import com.kyant.backdrop.catalog.network.ApiClient
import com.kyant.backdrop.catalog.network.ChatSocketManager
import com.kyant.backdrop.catalog.network.models.BlockUserResponse

object SafetyActionCoordinator {
    suspend fun blockUser(
        context: Context,
        userId: String,
        reason: String
    ): Result<BlockUserResponse> {
        val appContext = context.applicationContext
        return ApiClient.blockUser(appContext, userId, reason).onSuccess { response ->
            val ownerId = ApiClient.getCurrentUserId(appContext)
            val conversationIds = response.effects.affectedConversationIds
            if (!ownerId.isNullOrBlank() && conversationIds.isNotEmpty()) {
                ChatCacheRepository(appContext).removeUnavailableConversations(ownerId, conversationIds)
            }
            ChatSocketManager.emitLocalSafetyStateChanged(conversationIds)
        }
    }

    suspend fun unblockUser(context: Context, userId: String): Result<Unit> {
        return ApiClient.unblockUser(context.applicationContext, userId).onSuccess {
            ChatSocketManager.emitLocalSafetyStateChanged()
        }
    }
}

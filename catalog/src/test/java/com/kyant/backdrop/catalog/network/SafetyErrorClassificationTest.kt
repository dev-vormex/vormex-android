package com.kyant.backdrop.catalog.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyErrorClassificationTest {
    @Test
    fun restBlockedErrorsAreTerminal() {
        val error = ApiClient.ApiRequestException(
            message = "This action is unavailable",
            statusCode = 403,
            errorCode = "user_blocked",
            retryable = true
        )

        assertTrue(error.isTerminalSafetyFailure)
    }

    @Test
    fun socketBlockedErrorsAreTerminalButServerFailuresRemainRetryable() {
        val blocked = ChatSocketManager.SocketAckException(
            message = "This action is unavailable",
            errorCode = "user_blocked",
            retryable = true
        )
        val transient = ChatSocketManager.SocketAckException(
            message = "Try again",
            errorCode = "temporarily_unavailable",
            retryable = true
        )

        assertTrue(blocked.isTerminalSafetyFailure)
        assertFalse(transient.isTerminalSafetyFailure)
    }
}

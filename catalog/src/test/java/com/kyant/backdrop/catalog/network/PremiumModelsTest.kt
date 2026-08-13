package com.kyant.backdrop.catalog.network

import com.kyant.backdrop.catalog.network.models.PremiumSubscriptionResponse
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumModelsTest {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    @Test
    fun `premium subscription parses a paid razorpay plan`() {
        val decoded = json.decodeFromString<PremiumSubscriptionResponse>(
            """
            {
              "isPremium": true,
              "plan": "premium",
              "status": "active",
              "provider": "razorpay",
              "amountMinor": 19900,
              "currency": "INR",
              "billingCycle": "monthly",
              "canCancel": true
            }
            """.trimIndent()
        )

        assertTrue(decoded.isPremium)
        assertTrue(decoded.canCancel)
        assertEquals("razorpay", decoded.provider)
        assertEquals("premium", decoded.plan)
        assertEquals("monthly", decoded.billingCycle)
    }
}

package com.kyant.backdrop.catalog.network

import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleAuthHelperTest {
    @Test
    fun `accepts both Google ID token credential variants`() {
        assertTrue(
            GoogleAuthHelper.isGoogleIdTokenCredentialType(
                GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            )
        )
        assertTrue(
            GoogleAuthHelper.isGoogleIdTokenCredentialType(
                GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL
            )
        )
        assertFalse(GoogleAuthHelper.isGoogleIdTokenCredentialType("password"))
    }

    @Test
    fun `account reauthentication failure is not hidden as cancellation`() {
        val type = "android.credentials.GetCredentialException.TYPE_USER_CANCELED"
        val message = "[16] Account reauth failed."

        assertTrue(GoogleAuthHelper.isAccountReauthenticationFailure(message))
        assertTrue(GoogleAuthHelper.isUserCancellation(type, message))
    }

    @Test
    fun `ordinary credential dismissal remains a cancellation`() {
        val type = "android.credentials.GetCredentialException.TYPE_USER_CANCELED"

        assertFalse(GoogleAuthHelper.isAccountReauthenticationFailure("activity is canceled by the user"))
        assertTrue(GoogleAuthHelper.isUserCancellation(type, "activity is canceled by the user"))
    }
}

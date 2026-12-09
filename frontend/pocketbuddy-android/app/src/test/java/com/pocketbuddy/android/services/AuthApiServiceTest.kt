package com.pocketbuddy.android.services

import com.pocketbuddy.android.domain.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthApiServiceTest {

    @Test
    fun `parses ASP NET Core AuthResponse JSON cleanly`() {
        val json = """
            {
              "accessToken": "eyJhbGciOiJIUzI1NiJ9.access",
              "refreshToken": "raw_refresh_token_abc",
              "accessTokenExpiresAtMillis": 1900000000000,
              "refreshTokenExpiresAtMillis": 1901209600000,
              "user": {
                "id": "usr_12345",
                "email": "bao@example.com",
                "displayName": "Phạm Bảo",
                "baseCurrency": "EUR",
                "cycleStartDay": 5
              }
            }
        """.trimIndent()

        val session = AuthApiService.parseAuthResponseJson(json)
        assertNotNull(session)
        assertEquals("eyJhbGciOiJIUzI1NiJ9.access", session!!.accessToken)
        assertEquals("raw_refresh_token_abc", session.refreshToken)
        assertEquals("usr_12345", session.user.id)
        assertEquals("bao@example.com", session.user.email)
        assertEquals("Phạm Bảo", session.user.displayName)
        assertEquals("EUR", session.user.baseCurrency)
        assertEquals(5, session.user.cycleStartDay)
        assertFalse(session.isAccessTokenExpired(nowMillis = 1800000000000L))
        assertTrue(session.isAccessTokenExpired(nowMillis = 1900000000000L))
    }

    @Test
    fun `parses UserProfileDto JSON from api auth me`() {
        val json = """
            {
              "id": "usr_99",
              "email": "user@pocketbuddy.app",
              "displayName": "Minh Anh",
              "baseCurrency": "VND",
              "cycleStartDay": 15
            }
        """.trimIndent()

        val profile = AuthApiService.parseUserProfileJson(json)
        assertNotNull(profile)
        assertEquals("usr_99", profile!!.id)
        assertEquals("Minh Anh", profile.displayName)
        assertEquals(15, profile.cycleStartDay)
    }

    @Test
    fun `extracts ASP NET Core ProblemDetails title and validation errors map`() {
        val conflictBody = """{"title":"An account with this email already exists.","status":409}"""
        assertEquals(
            "An account with this email already exists.",
            AuthApiService.extractProblemErrorMessage(409, conflictBody)
        )

        val validationBody = """
            {
              "title": "One or more validation errors occurred.",
              "status": 400,
              "errors": {
                "Password": ["Passwords must have at least one uppercase ('A'-'Z')."]
              }
            }
        """.trimIndent()
        val msg = AuthApiService.extractProblemErrorMessage(400, validationBody)
        assertTrue(msg.contains("uppercase"))
    }

    @Test
    fun `localizes common auth HTTP errors cleanly in VI and EN`() {
        val conflictVi = AuthApiService.localizeError(AuthApiException(409, "exists"), AppLanguage.VI)
        assertTrue(conflictVi.contains("đã được đăng ký"))

        val unauthEn = AuthApiService.localizeError(AuthApiException(401, "invalid"), AppLanguage.EN)
        assertTrue(unauthEn.contains("Invalid email or password"))

        val lockedVi = AuthApiService.localizeError(AuthApiException(423, "locked"), AppLanguage.VI)
        assertTrue(lockedVi.contains("15 phút"))
    }
}

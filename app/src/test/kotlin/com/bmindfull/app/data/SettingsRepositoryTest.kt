package com.bmindfull.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private class ReversingCipher : SecretCipher {
    override fun encrypt(plain: String) = "enc:" + plain.reversed()
    override fun decrypt(encoded: String) = encoded.removePrefix("enc:").reversed()
}

class SettingsRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun repo() = SettingsRepository(
        PreferenceDataStoreFactory.create { tmp.newFile("s${System.nanoTime()}.preferences_pb") },
        ReversingCipher(),
    )

    @Test
    fun defaultsWhenNothingStored() = runBlocking {
        assertEquals(AppSettings(), repo().settings.first())
    }

    @Test
    fun storesSettings() = runBlocking {
        val r = repo()
        r.setModel("gemini-x")
        r.setVerificationPrompt("be strict")
        r.setAllowedApps(setOf("com.a", "com.b"))
        val s = r.settings.first()
        assertEquals("gemini-x", s.geminiModel)
        assertEquals("be strict", s.verificationPrompt)
        assertEquals(setOf("com.a", "com.b"), s.allowedApps)
    }

    @Test
    fun apiKeyIsEncryptedAtRestAndClearable() = runBlocking {
        val r = repo()
        assertNull(r.apiKey())
        r.setApiKey("  secret  ")
        assertEquals("secret", r.apiKey())
        assertTrue(r.settings.first().hasApiKey)
        r.setApiKey("")
        assertNull(r.apiKey())
        assertFalse(r.settings.first().hasApiKey)
    }

    @Test
    fun monitoringFlagAndAcknowledgedSteps() = runBlocking {
        val r = repo()
        assertFalse(r.settings.first().monitoringEnabled)
        r.setMonitoringEnabled(true)
        r.setStepAcknowledged("autostart", true)
        r.setStepAcknowledged("recents", true)
        r.setStepAcknowledged("recents", false)
        val s = r.settings.first()
        assertTrue(s.monitoringEnabled)
        assertEquals(setOf("autostart"), s.acknowledgedSteps)
    }
}

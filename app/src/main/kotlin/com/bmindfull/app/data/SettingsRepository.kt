package com.bmindfull.app.data

import androidx.datastore.core.DataStore
import com.bmindfull.core.ai.GeminiConfig
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

data class AppSettings(
    val geminiModel: String = DEFAULT_MODEL,
    /** Instructions given to the AI that judges whether a reflection is legitimate. */
    val verificationPrompt: String = DEFAULT_VERIFICATION_PROMPT,
    /** Package names reachable from inside the block overlay. */
    val allowedApps: Set<String> = emptySet(),
    val hasApiKey: Boolean = false,
    /** Master switch: whether the background monitor should be running. */
    val monitoringEnabled: Boolean = false,
    /** Blocks can be closed without reflecting, to check that rules fire when they should. */
    val testMode: Boolean = false,
    /** Manual setup steps the user confirmed (not detectable by the app, e.g. MIUI autostart). */
    val acknowledgedSteps: Set<String> = emptySet(),
    /** Why the last verification could not produce a verdict; null when the last one worked. */
    val lastJudgeError: String? = null,
) {
    companion object {
        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
        const val DEFAULT_VERIFICATION_PROMPT =
            "You judge whether a short personal reflection is genuine. Accept thoughtful, " +
                "specific, honest answers to the question asked. Reject filler, gibberish, " +
                "copy-pasted or repeated text, and answers unrelated to the question."
    }
}

class SettingsRepository(
    private val store: DataStore<Preferences>,
    private val cipher: SecretCipher,
) {
    val settings: Flow<AppSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { p ->
            AppSettings(
                geminiModel = p[MODEL] ?: AppSettings.DEFAULT_MODEL,
                verificationPrompt = p[PROMPT] ?: AppSettings.DEFAULT_VERIFICATION_PROMPT,
                allowedApps = p[ALLOWED_APPS] ?: emptySet(),
                hasApiKey = p[API_KEY] != null,
                monitoringEnabled = p[MONITORING] ?: false,
                testMode = p[TEST_MODE] ?: false,
                acknowledgedSteps = p[ACKNOWLEDGED] ?: emptySet(),
                lastJudgeError = p[JUDGE_ERROR],
            )
        }

    suspend fun setModel(model: String) = store.edit { it[MODEL] = model }

    suspend fun setVerificationPrompt(prompt: String) = store.edit { it[PROMPT] = prompt }

    suspend fun setAllowedApps(packages: Set<String>) = store.edit { it[ALLOWED_APPS] = packages }

    suspend fun setLastJudgeError(message: String?) = store.edit {
        if (message == null) it.remove(JUDGE_ERROR) else it[JUDGE_ERROR] = message
    }

    suspend fun setTestMode(enabled: Boolean) = store.edit { it[TEST_MODE] = enabled }

    suspend fun setMonitoringEnabled(enabled: Boolean) = store.edit { it[MONITORING] = enabled }

    suspend fun setStepAcknowledged(step: String, done: Boolean) = store.edit {
        val current = it[ACKNOWLEDGED] ?: emptySet()
        it[ACKNOWLEDGED] = if (done) current + step else current - step
    }

    /** Blank clears the key. */
    suspend fun setApiKey(key: String) = store.edit {
        if (key.isBlank()) it.remove(API_KEY) else it[API_KEY] = cipher.encrypt(key.trim())
    }

    /** Everything the judge needs, or null while no API key is set. */
    suspend fun geminiConfig(): GeminiConfig? {
        val key = apiKey() ?: return null
        val s = settings.first()
        return GeminiConfig(key, s.geminiModel, s.verificationPrompt)
    }

    suspend fun apiKey(): String? = store.data.first()[API_KEY]?.let(cipher::decrypt)

    private companion object {
        val MODEL = stringPreferencesKey("gemini_model")
        val PROMPT = stringPreferencesKey("verification_prompt")
        val ALLOWED_APPS = stringSetPreferencesKey("allowed_apps")
        val JUDGE_ERROR = stringPreferencesKey("last_judge_error")
        val MONITORING = booleanPreferencesKey("monitoring_enabled")
        val TEST_MODE = booleanPreferencesKey("test_mode")
        val ACKNOWLEDGED = stringSetPreferencesKey("acknowledged_steps")
        val API_KEY = stringPreferencesKey("gemini_api_key_enc")
    }
}

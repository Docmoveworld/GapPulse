package com.gappulse.app.data.local

import android.content.Context
import com.gappulse.app.domain.model.ContrastMode
import com.gappulse.app.domain.model.ReadingMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Small key-value settings: display modes, best combo, last sync, optional API key. */
class UserPrefs(context: Context) {

    private val prefs = context.getSharedPreferences("gappulse_prefs", Context.MODE_PRIVATE)

    private val _contrast = MutableStateFlow(readEnum(KEY_CONTRAST, ContrastMode.CALM))
    val contrast: StateFlow<ContrastMode> = _contrast.asStateFlow()

    private val _reading = MutableStateFlow(readEnum(KEY_READING, ReadingMode.SCANNABLE))
    val reading: StateFlow<ReadingMode> = _reading.asStateFlow()

    private val _bestCombo = MutableStateFlow(prefs.getInt(KEY_BEST_COMBO, 0))
    val bestCombo: StateFlow<Int> = _bestCombo.asStateFlow()

    private val _patentsKey = MutableStateFlow(prefs.getString(KEY_PATENTS, "").orEmpty())
    /** Free PatentsView PatentSearch API key. Empty = patents connector is skipped. */
    val patentsApiKey: StateFlow<String> = _patentsKey.asStateFlow()

    private val _openAlexKey = MutableStateFlow(prefs.getString(KEY_OPENALEX, "").orEmpty())
    /** Optional free OpenAlex key. Works without it, on a small daily budget. */
    val openAlexApiKey: StateFlow<String> = _openAlexKey.asStateFlow()

    fun setOpenAlexApiKey(key: String) {
        val clean = key.trim()
        prefs.edit().putString(KEY_OPENALEX, clean).apply()
        _openAlexKey.value = clean
    }

    private val _groqKey = MutableStateFlow(prefs.getString(KEY_GROQ, "").orEmpty())
    /** Free Groq API key. Empty = AI mode off, the offline rules are used. */
    val groqApiKey: StateFlow<String> = _groqKey.asStateFlow()

    private val _groqModel = MutableStateFlow(prefs.getString(KEY_GROQ_MODEL, "").orEmpty())
    /** Optional model override. Empty = the app's default with automatic fallbacks. */
    val groqModel: StateFlow<String> = _groqModel.asStateFlow()

    fun setGroq(key: String, model: String) {
        val k = key.trim()
        val m = model.trim()
        prefs.edit().putString(KEY_GROQ, k).putString(KEY_GROQ_MODEL, m).apply()
        _groqKey.value = k
        _groqModel.value = m
    }

    /** Last sync where at least one source succeeded. */
    var lastSyncAt: Long
        get() = prefs.getLong(KEY_LAST_SYNC, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_SYNC, value).apply()

    var seeded: Boolean
        get() = prefs.getBoolean(KEY_SEEDED, false)
        set(value) = prefs.edit().putBoolean(KEY_SEEDED, value).apply()

    fun setContrast(mode: ContrastMode) {
        prefs.edit().putString(KEY_CONTRAST, mode.name).apply()
        _contrast.value = mode
    }

    fun setReading(mode: ReadingMode) {
        prefs.edit().putString(KEY_READING, mode.name).apply()
        _reading.value = mode
    }

    fun setPatentsApiKey(key: String) {
        val clean = key.trim()
        prefs.edit().putString(KEY_PATENTS, clean).apply()
        _patentsKey.value = clean
    }

    @Synchronized
    fun reportCombo(combo: Int) {
        if (combo > _bestCombo.value) {
            prefs.edit().putInt(KEY_BEST_COMBO, combo).apply()
            _bestCombo.value = combo
        }
    }

    private inline fun <reified T : Enum<T>> readEnum(key: String, fallback: T): T =
        prefs.getString(key, null)
            ?.let { name -> runCatching { enumValueOf<T>(name) }.getOrNull() }
            ?: fallback

    private companion object {
        const val KEY_LAST_SYNC = "last_sync_at"
        const val KEY_SEEDED = "seeded_v1"
        const val KEY_CONTRAST = "contrast_mode"
        const val KEY_READING = "reading_mode"
        const val KEY_BEST_COMBO = "best_combo"
        const val KEY_PATENTS = "patentsview_api_key"
        const val KEY_OPENALEX = "openalex_api_key"
        const val KEY_GROQ = "groq_api_key"
        const val KEY_GROQ_MODEL = "groq_model"
    }
}

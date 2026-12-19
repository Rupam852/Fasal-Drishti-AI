package com.fasaldrishti.app.data.local

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class AppLanguage(
    val code: String,
    val nativeName: String,
    val englishName: String,
    val flag: String = "🇮🇳"
) {
    ENGLISH("en", "English", "English", "🌐"),
    HINDI("hi", "हिन्दी", "Hindi"),
    BENGALI("bn", "বাংলা", "Bengali"),
    PUNJABI("pa", "ਪੰਜਾਬੀ", "Punjabi"),
    MARATHI("mr", "मराठी", "Marathi"),
    TELUGU("te", "తెలుగు", "Telugu"),
    TAMIL("ta", "தமிழ்", "Tamil"),
    GUJARATI("gu", "ગુજરાતી", "Gujarati"),
    KANNADA("kn", "ಕನ್ನಡ", "Kannada"),
    ODIA("or", "ଓଡ଼ିଆ", "Odia");

    companion object {
        fun fromCode(code: String): AppLanguage {
            return entries.find { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
        }
    }
}

enum class LanguageArea {
    APP_UI,
    DIAGNOSIS,
    AI_CHAT,
    VOICE,
    PDF_REPORT
}

class LanguageManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("fasal_drishti_language_prefs", Context.MODE_PRIVATE)

    private val _currentLanguage = MutableStateFlow(loadCode(KEY_APP_UI))
    val currentLanguage: StateFlow<AppLanguage> = _currentLanguage.asStateFlow()

    private val _diagnosisLanguage = MutableStateFlow(loadCode(KEY_DIAGNOSIS))
    val diagnosisLanguage: StateFlow<AppLanguage> = _diagnosisLanguage.asStateFlow()

    private val _chatLanguage = MutableStateFlow(loadCode(KEY_AI_CHAT))
    val chatLanguage: StateFlow<AppLanguage> = _chatLanguage.asStateFlow()

    private val _voiceLanguage = MutableStateFlow(loadCode(KEY_VOICE))
    val voiceLanguage: StateFlow<AppLanguage> = _voiceLanguage.asStateFlow()

    private val _pdfLanguage = MutableStateFlow(loadCode(KEY_PDF_REPORT))
    val pdfLanguage: StateFlow<AppLanguage> = _pdfLanguage.asStateFlow()

    private val _globalLanguage = MutableStateFlow(computeGlobalLanguage())
    /**
     * Non-null when all 5 areas share the same language; null when user customized any area ("Custom Mix").
     */
    val globalLanguage: StateFlow<AppLanguage?> = _globalLanguage.asStateFlow()

    private fun loadCode(key: String): AppLanguage {
        val fallback = prefs.getString(KEY_APP_UI, AppLanguage.ENGLISH.code) ?: AppLanguage.ENGLISH.code
        val savedCode = prefs.getString(key, fallback) ?: fallback
        return AppLanguage.fromCode(savedCode)
    }

    private fun computeGlobalLanguage(): AppLanguage? {
        val ui = _currentLanguage.value
        val allMatch =
            _diagnosisLanguage.value == ui &&
                _chatLanguage.value == ui &&
                _voiceLanguage.value == ui &&
                _pdfLanguage.value == ui
        return if (allMatch) ui else null
    }

    /**
     * Backward-compatible setter: applies globally so existing single-language callers keep syncing everything.
     */
    fun setLanguage(language: AppLanguage) {
        setGlobalLanguage(language)
    }

    fun setGlobalLanguage(language: AppLanguage) {
        prefs.edit()
            .putString(KEY_APP_UI, language.code)
            .putString(KEY_DIAGNOSIS, language.code)
            .putString(KEY_AI_CHAT, language.code)
            .putString(KEY_VOICE, language.code)
            .putString(KEY_PDF_REPORT, language.code)
            .apply()
        _currentLanguage.value = language
        _diagnosisLanguage.value = language
        _chatLanguage.value = language
        _voiceLanguage.value = language
        _pdfLanguage.value = language
        _globalLanguage.value = language
    }

    fun setAreaLanguage(area: LanguageArea, language: AppLanguage) {
        val key = when (area) {
            LanguageArea.APP_UI -> KEY_APP_UI
            LanguageArea.DIAGNOSIS -> KEY_DIAGNOSIS
            LanguageArea.AI_CHAT -> KEY_AI_CHAT
            LanguageArea.VOICE -> KEY_VOICE
            LanguageArea.PDF_REPORT -> KEY_PDF_REPORT
        }
        prefs.edit().putString(key, language.code).apply()
        when (area) {
            LanguageArea.APP_UI -> _currentLanguage.value = language
            LanguageArea.DIAGNOSIS -> _diagnosisLanguage.value = language
            LanguageArea.AI_CHAT -> _chatLanguage.value = language
            LanguageArea.VOICE -> _voiceLanguage.value = language
            LanguageArea.PDF_REPORT -> _pdfLanguage.value = language
        }
        _globalLanguage.value = computeGlobalLanguage()
    }

    fun matchSystemLanguage(): AppLanguage {
        val sysCode = Locale.getDefault().language
        val matched = AppLanguage.fromCode(sysCode)
        setGlobalLanguage(matched)
        return matched
    }

    fun hasSeenLanguagePrompt(): Boolean {
        return prefs.getBoolean(KEY_LANG_PROMPT_SEEN, false)
    }

    fun markLanguagePromptSeen() {
        prefs.edit().putBoolean(KEY_LANG_PROMPT_SEEN, true).apply()
    }

    companion object {
        private const val KEY_APP_UI = "selected_app_language_code"
        private const val KEY_DIAGNOSIS = "selected_diagnosis_language_code"
        private const val KEY_AI_CHAT = "selected_ai_chat_language_code"
        private const val KEY_VOICE = "selected_voice_language_code"
        private const val KEY_PDF_REPORT = "selected_pdf_language_code"
        private const val KEY_LANG_PROMPT_SEEN = "has_seen_language_onboarding_prompt"
    }
}

package com.expensetracker.saviour.data.stores

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class Personality(val id: String, val displayName: String, val description: String) {
    FRIENDLY("friendly", "Friendly", "Warm, encouraging, and easy to understand."),
    MUMBAI("mumbai", "Hinglish 🇮🇳", "Fun Hinglish replies, full desi vibes.");

    companion object {
        fun fromId(id: String) = entries.firstOrNull { it.id == id } ?: FRIENDLY
    }
}

enum class AppTheme(val id: String, val displayName: String, val description: String) {
    CLASSIC("classic", "Classic", "Premium black & gold."),
    GENZ("genz", "Gen Z", "Fresh, expressive, and vibrant."),
    LIGHT("light", "Light", "Clean white & indigo.");

    companion object {
        fun fromId(id: String) = entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

class PersonalizationStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(
        AppTheme.fromId(prefs.getString(KEY_THEME, AppTheme.CLASSIC.id) ?: AppTheme.CLASSIC.id)
    )
    val theme: StateFlow<AppTheme> = _theme

    // Personality is always derived from theme — Classic → Friendly, Gen Z → Hinglish
    private val _personality = MutableStateFlow(personalityFor(_theme.value))
    val personality: StateFlow<Personality> = _personality

    fun setTheme(t: AppTheme) {
        prefs.edit().putString(KEY_THEME, t.id).apply()
        _theme.value = t
        _personality.value = personalityFor(t)
    }

    companion object {
        private const val PREFS_NAME = "saviour_personalization"
        private const val KEY_THEME  = "theme"

        fun personalityFor(theme: AppTheme): Personality =
            if (theme == AppTheme.GENZ) Personality.MUMBAI else Personality.FRIENDLY

    }
}

package com.suppenterrine.murmel

import android.content.Context
import android.content.SharedPreferences
import java.util.Locale

enum class Theme { SYSTEM, LIGHT, DARK }

/** Akzentfarben, je ein Ton für hellen und dunklen Grund. */
enum class Accent(val light: Int, val dark: Int) {
    RUST(0xFFC45C4A.toInt(), 0xFFD4705A.toInt()), // --accent der Desktop-App
    OCHRE(0xFFA8701F.toInt(), 0xFFD9A441.toInt()),
    MOSS(0xFF5F7A45.toInt(), 0xFF8FAE70.toInt()),
    LAKE(0xFF3F7382.toInt(), 0xFF6FA6B5.toInt()),
    PLUM(0xFF84527A.toInt(), 0xFFB47FA9.toInt()),
}

enum class ButtonSize(val dp: Int) { SMALL(42), MEDIUM(50), LARGE(62) }

/** Alle Einstellungen. Tastatur, Knopf und App lesen dieselben Werte. */
data class Settings(
    val model: String = SpeechModel.default.id,
    val live: Boolean = true,
    /** Sprachkürzel oder [AUTO]. */
    val language: String = AUTO,
    val unloadMinutes: Int = 5,
    val vibrate: Boolean = true,
    val buttonSize: ButtonSize = ButtonSize.MEDIUM,
    val colorfulButton: Boolean = false,
    val theme: Theme = Theme.SYSTEM,
    val accent: Accent = Accent.RUST,
) {
    /** Die Sprache für [model], oder null, wenn es selbst erkennen soll. */
    fun languageFor(model: SpeechModel): String? {
        if (language in model.languages) return language
        if (model.kind != SpeechModel.Kind.CANARY) return null
        // Canary kann nicht selbst erkennen: Dann gilt die Sprache des Handys.
        return Locale.getDefault().language.takeIf { it in model.languages } ?: "en"
    }

    fun save(context: Context) {
        prefs(context).edit()
            .putString("model", model)
            .putBoolean("live", live)
            .putString("language", language)
            .putInt("unloadMinutes", unloadMinutes)
            .putBoolean("vibrate", vibrate)
            .putString("buttonSize", buttonSize.name)
            .putBoolean("colorfulButton", colorfulButton)
            .putString("theme", theme.name)
            .putString("accent", accent.name)
            .apply()
    }

    companion object {
        const val AUTO = "auto"

        fun prefs(context: Context): SharedPreferences =
            context.getSharedPreferences("settings", Context.MODE_PRIVATE)

        fun load(context: Context): Settings {
            val prefs = prefs(context)
            val fallback = Settings()
            return Settings(
                model = prefs.getString("model", null) ?: fallback.model,
                live = prefs.getBoolean("live", fallback.live),
                language = prefs.getString("language", null) ?: fallback.language,
                unloadMinutes = prefs.getInt("unloadMinutes", fallback.unloadMinutes),
                vibrate = prefs.getBoolean("vibrate", fallback.vibrate),
                buttonSize = prefs.enum("buttonSize", fallback.buttonSize),
                colorfulButton = prefs.getBoolean("colorfulButton", fallback.colorfulButton),
                theme = prefs.enum("theme", fallback.theme),
                accent = prefs.enum("accent", fallback.accent),
            )
        }

        /** Unbekannte Werte aus einer anderen Version fallen auf den Standard zurück. */
        private inline fun <reified T : Enum<T>> SharedPreferences.enum(key: String, fallback: T): T =
            enumValues<T>().find { it.name == getString(key, null) } ?: fallback
    }
}

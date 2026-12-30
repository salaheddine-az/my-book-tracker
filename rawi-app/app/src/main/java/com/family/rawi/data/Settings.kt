package com.family.rawi.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** How the library shows its books. */
enum class LibraryView { Large, Medium, Small, List }

data class Settings(
    val roots: List<String> = emptyList(),
    val lastBook: String? = null,
    val skipBack: Int = 10,
    val skipForward: Int = 30,
    val autoRewind: Boolean = true,
    val soundPerBook: Boolean = true,
    val sound: Sound = Sound(),
    /** 0 means "end of chapter". */
    val sleepMinutes: Int = 30,
    val shake: Boolean = true,
    val markSleep: Boolean = true,
    val view: LibraryView = LibraryView.Medium,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val flow: StateFlow<Settings> = state
    val now get() = state.value

    fun update(change: (Settings) -> Settings) {
        val s = change(state.value)
        state.value = s
        prefs.edit {
            putString("roots", s.roots.joinToString("\n"))
            putString("last", s.lastBook)
            putInt("back", s.skipBack)
            putInt("forward", s.skipForward)
            putBoolean("rewind", s.autoRewind)
            putBoolean("perBook", s.soundPerBook)
            putFloat("speed", s.sound.speed)
            putBoolean("silence", s.sound.skipSilence)
            putBoolean("boost", s.sound.boost)
            putInt("sleep", s.sleepMinutes)
            putBoolean("shake", s.shake)
            putBoolean("markSleep", s.markSleep)
            putString("view", s.view.name)
        }
    }

    private fun read(): Settings {
        val d = Settings()
        return Settings(
            prefs.getString("roots", "").orEmpty().lines().filter { it.isNotBlank() },
            prefs.getString("last", null),
            prefs.getInt("back", d.skipBack), prefs.getInt("forward", d.skipForward),
            prefs.getBoolean("rewind", true), prefs.getBoolean("perBook", true),
            Sound(prefs.getFloat("speed", 1f), prefs.getBoolean("silence", false), prefs.getBoolean("boost", false)),
            prefs.getInt("sleep", d.sleepMinutes), prefs.getBoolean("shake", true), prefs.getBoolean("markSleep", true),
            LibraryView.entries.firstOrNull { it.name == prefs.getString("view", null) } ?: d.view,
        )
    }
}

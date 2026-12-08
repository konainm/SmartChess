package com.example.stockfishchess.utils

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

enum class ThemeMode(val label: String) {
    SYSTEM("System Default"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class BoardStyle(
    val label: String,
    val lightColor: Long,
    val darkColor: Long,
    val darkThemeLightColor: Long = lightColor,
    val darkThemeDarkColor: Long = darkColor
) {
    GREEN("Green", 0xFFEBECD0, 0xFF739552),
    BLUE("Blue", 0xFFdee3e6, 0xFF8ca2ad),
    WOOD("Wood", 0xFFf0d9b5, 0xFFb58863),
    BROWN("Brown", 0xFFEFE9E1, 0xFF9E7C65),
    PURPLE("Purple", 0xFFDED0F1, 0xFF9C7CC6),
    BLACK_WHITE(
        label = "Black & White",
        lightColor = 0xFFF2F3F5,
        darkColor = 0xFF7D828A,
        darkThemeLightColor = 0xFFE4E6EA,
        darkThemeDarkColor = 0xFF6B7078
    );

    fun resolvedLightColor(isDarkTheme: Boolean): Long =
        if (isDarkTheme) darkThemeLightColor else lightColor

    fun resolvedDarkColor(isDarkTheme: Boolean): Long =
        if (isDarkTheme) darkThemeDarkColor else darkColor
}

class SettingsManager(private val context: Context) {
    companion object {
        val SOUND_FEEDBACK_ENABLED = booleanPreferencesKey("sound_feedback_enabled")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val SHOW_CPU_USAGE = booleanPreferencesKey("show_cpu_usage")
        val PRE_MOVE_ENABLED = booleanPreferencesKey("pre_move_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BOARD_STYLE = stringPreferencesKey("board_style")
        val NEARBY_DISPLAY_NAME = stringPreferencesKey("nearby_display_name")
    }

    val soundFeedbackEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[SOUND_FEEDBACK_ENABLED] ?: true
        }

    val hapticsEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[HAPTICS_ENABLED] ?: true
        }

    val showCpuUsageFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[SHOW_CPU_USAGE] ?: true
        }

    val preMoveEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PRE_MOVE_ENABLED] ?: false
        }

    val themeModeFlow: Flow<ThemeMode> = context.dataStore.data
        .map { preferences ->
            val raw = preferences[THEME_MODE]
            ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
        }

    val boardStyleFlow: Flow<BoardStyle> = context.dataStore.data
        .map { preferences ->
            val raw = preferences[BOARD_STYLE]
            BoardStyle.entries.firstOrNull { it.name == raw } ?: BoardStyle.GREEN
        }

    val nearbyDisplayNameFlow: Flow<String?> = context.dataStore.data
        .map { preferences ->
            preferences[NEARBY_DISPLAY_NAME]
        }

    suspend fun setNearbyDisplayName(name: String) {
        val sanitized = PipeCodec.sanitizeLabel(name, 24)
        if (sanitized.isNotEmpty()) {
            context.dataStore.edit { preferences ->
                preferences[NEARBY_DISPLAY_NAME] = sanitized
            }
        }
    }

    suspend fun updateAll(
        soundFeedbackEnabled: Boolean,
        hapticsEnabled: Boolean,
        showCpuUsage: Boolean,
        preMoveEnabled: Boolean,
        themeMode: ThemeMode,
        boardStyle: BoardStyle
    ) {
        context.dataStore.edit { preferences ->
            preferences[SOUND_FEEDBACK_ENABLED] = soundFeedbackEnabled
            preferences[HAPTICS_ENABLED] = hapticsEnabled
            preferences[SHOW_CPU_USAGE] = showCpuUsage
            preferences[PRE_MOVE_ENABLED] = preMoveEnabled
            preferences[THEME_MODE] = themeMode.name
            preferences[BOARD_STYLE] = boardStyle.name
        }
    }
}

package com.ytmusic.fork.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeId(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val isLightweight: Boolean = false
) {
    AMOLED_BLACK(
        id = "amoled_black",
        displayName = "Чёрная AMOLED",
        subtitle = "Без анимаций • минимум нагрузки",
        isLightweight = true
    ),
    YT_CLASSIC(
        id = "yt_classic",
        displayName = "YT Классика",
        subtitle = "Обсидиан и красный акцент"
    ),
    NEON_WAVE(
        id = "neon_wave",
        displayName = "Неоновая Волна",
        subtitle = "Глубокий индиго и фиолетовый"
    ),
    EMERALD_NIGHT(
        id = "emerald_night",
        displayName = "Изумрудная Ночь",
        subtitle = "Тёмный графит и изумруд"
    ),
    AMBER_STUDIO(
        id = "amber_studio",
        displayName = "Янтарный Закат",
        subtitle = "Тёплый обсидиан и золото"
    );

    companion object {
        fun fromId(id: String?): AppThemeId {
            return entries.firstOrNull { it.id == id } ?: YT_CLASSIC
        }
    }
}

enum class PlaybackVisualId(
    val id: String,
    val numberLabel: String,
    val displayName: String,
    val subtitle: String
) {
    FERRO_MESH(
        id = "ferro_mesh",
        numberLabel = "#10",
        displayName = "Ферро-шипы",
        subtitle = "3D-сетка с шипами под ритм"
    ),
    ORBITAL_PULSE(
        id = "orbital_pulse",
        numberLabel = "#07",
        displayName = "Круговая волна",
        subtitle = "Живые кольца вокруг центра"
    ),
    SILK_RIBBONS(
        id = "silk_ribbons",
        numberLabel = "#01",
        displayName = "Шёлковые нити",
        subtitle = "Плавные линии в такт музыке"
    ),
    LIQUID_GLASS(
        id = "liquid_glass",
        numberLabel = "#12",
        displayName = "Жидкое стекло",
        subtitle = "Перетекающие стеклянные формы"
    ),
    CHLADNI_CYMATICS(
        id = "chladni_cymatics",
        numberLabel = "#09",
        displayName = "Киматика Хладни",
        subtitle = "Резонансные узоры частот"
    ),
    HARMONIC_HELIX(
        id = "harmonic_helix",
        numberLabel = "#12b",
        displayName = "3D Спираль ДНК",
        subtitle = "Двойная спираль в такт биту"
    ),
    LASER_SEISMOGRAPH(
        id = "laser_seismograph",
        numberLabel = "#13",
        displayName = "Сейсмограф",
        subtitle = "Лазерный импульс каждого баса"
    ),
    MONOLITH_CUBE(
        id = "monolith_cube",
        numberLabel = "#14",
        displayName = "3D Монолит",
        subtitle = "Вращающиеся 3D-кубы света"
    ),
    OFF(
        id = "off",
        numberLabel = "ЭКО",
        displayName = "Выключен",
        subtitle = "Статичный фон без нагрузки"
    );

    companion object {
        fun fromId(id: String?): PlaybackVisualId {
            return entries.firstOrNull { it.id == id } ?: FERRO_MESH
        }
    }
}

class ThemeManager(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _selectedTheme = MutableStateFlow(
        AppThemeId.fromId(prefs.getString(KEY_THEME, AppThemeId.YT_CLASSIC.id))
    )
    val selectedTheme: StateFlow<AppThemeId> = _selectedTheme.asStateFlow()

    private val _selectedVisual = MutableStateFlow(
        PlaybackVisualId.fromId(prefs.getString(KEY_VISUAL, PlaybackVisualId.FERRO_MESH.id))
    )
    val selectedVisual: StateFlow<PlaybackVisualId> = _selectedVisual.asStateFlow()

    fun setTheme(theme: AppThemeId) {
        prefs.edit().putString(KEY_THEME, theme.id).apply()
        _selectedTheme.value = theme
    }

    fun setVisual(visual: PlaybackVisualId) {
        prefs.edit().putString(KEY_VISUAL, visual.id).apply()
        _selectedVisual.value = visual
    }

    companion object {
        private const val PREFS_NAME = "ytm_appearance_prefs"
        private const val KEY_THEME = "selected_theme"
        private const val KEY_VISUAL = "selected_visual"
    }
}

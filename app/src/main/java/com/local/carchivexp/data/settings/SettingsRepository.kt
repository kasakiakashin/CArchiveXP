package com.local.carchivexp.data.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) {
    SYSTEM("Seguir o sistema"),
    LIGHT("Claro"),
    DARK("Escuro"),
    AMOLED("Preto (AMOLED)"),
}

/** Paletas de destaque. DYNAMIC usa as cores do papel de parede (Material You, Android 12+). */
enum class AccentPalette(val label: String, val seed: Long) {
    DYNAMIC("Do papel de parede", 0xFF6750A4),
    OCEAN("Oceano", 0xFF3B82F6),
    TEAL("Turquesa", 0xFF14B8A6),
    FOREST("Floresta", 0xFF4CAF50),
    AMBER("Âmbar", 0xFFF59E0B),
    CORAL("Coral", 0xFFF97362),
    ROSE("Rosa", 0xFFEC4899),
    LAVENDER("Lavanda", 0xFF8B7CF6),
    GRAPHITE("Grafite", 0xFF94A3B8),
}

enum class Density(val label: String) { COMFORTABLE("Confortável"), COMPACT("Compacta") }

enum class SortKey(val label: String) { NAME("Nome"), SIZE("Tamanho"), DATE("Data"), TYPE("Tipo") }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val palette: AccentPalette = AccentPalette.OCEAN,
    val density: Density = Density.COMFORTABLE,
    val showThumbnails: Boolean = true,
    val showHidden: Boolean = false,
    val foldersFirst: Boolean = true,
    val sortKey: SortKey = SortKey.NAME,
    val ascending: Boolean = true,
)

/** Preferências persistidas em SharedPreferences e expostas como StateFlow. */
object SettingsRepository {
    private lateinit var prefs: SharedPreferences
    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val d = AppSettings()
        _settings.value = AppSettings(
            themeMode = enumOr(prefs.getString("themeMode", null), d.themeMode),
            palette = enumOr(prefs.getString("palette", null), d.palette),
            density = enumOr(prefs.getString("density", null), d.density),
            showThumbnails = prefs.getBoolean("showThumbnails", d.showThumbnails),
            showHidden = prefs.getBoolean("showHidden", d.showHidden),
            foldersFirst = prefs.getBoolean("foldersFirst", d.foldersFirst),
            sortKey = enumOr(prefs.getString("sortKey", null), d.sortKey),
            ascending = prefs.getBoolean("ascending", d.ascending),
        )
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        val s = transform(_settings.value)
        _settings.value = s
        if (!::prefs.isInitialized) return
        prefs.edit()
            .putString("themeMode", s.themeMode.name)
            .putString("palette", s.palette.name)
            .putString("density", s.density.name)
            .putBoolean("showThumbnails", s.showThumbnails)
            .putBoolean("showHidden", s.showHidden)
            .putBoolean("foldersFirst", s.foldersFirst)
            .putString("sortKey", s.sortKey.name)
            .putBoolean("ascending", s.ascending)
            .apply()
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
}

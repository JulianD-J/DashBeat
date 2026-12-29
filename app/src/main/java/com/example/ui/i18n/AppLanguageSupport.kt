package com.example.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.ui.CockpitTab
import com.example.ui.LibraryFilter

enum class AppLanguage(val code: String, val label: String, val shortBadge: String) {
    ES("es", "Español", "ES"),
    EN("en", "English", "EN");

    companion object {
        fun fromCode(code: String?): AppLanguage = when (code?.lowercase()) {
            "en" -> EN
            else -> ES
        }
    }
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ES }

@Composable
fun tr(es: String, en: String): String = if (LocalAppLanguage.current == AppLanguage.ES) es else en

fun tr(language: AppLanguage, es: String, en: String): String =
    if (language == AppLanguage.ES) es else en

fun CockpitTab.localizedLabel(language: AppLanguage): String = when (this) {
    CockpitTab.PLAYER -> tr(language, "Reproductor", "Player")
    CockpitTab.LIBRARY -> tr(language, "Biblioteca", "Library")
    CockpitTab.PLAYLISTS -> tr(language, "Listas", "Playlists")
    CockpitTab.FAVORITES -> tr(language, "Favoritos", "Favourites")
    CockpitTab.PROFILES -> tr(language, "Perfiles", "Profiles")
    CockpitTab.SETTINGS -> tr(language, "Ajustes", "Settings")
}

fun CockpitTab.localizedCompactLabel(language: AppLanguage): String = when (this) {
    CockpitTab.PLAYER -> tr(language, "Inicio", "Play")
    CockpitTab.LIBRARY -> tr(language, "Música", "Library")
    CockpitTab.PLAYLISTS -> tr(language, "Listas", "Mixes")
    CockpitTab.FAVORITES -> tr(language, "Favs", "Favs")
    CockpitTab.PROFILES -> tr(language, "Perfil", "Profile")
    CockpitTab.SETTINGS -> tr(language, "Ajustes", "Setup")
}

fun LibraryFilter.localizedLabel(language: AppLanguage): String = when (this) {
    LibraryFilter.TRACKS -> tr(language, "Canciones", "Tracks")
    LibraryFilter.ALBUMS -> tr(language, "Álbumes", "Albums")
    LibraryFilter.ARTISTS -> tr(language, "Artistas", "Artists")
    LibraryFilter.FOLDERS -> tr(language, "Carpetas", "Folders")
}

/**
 * Simple local parental/elder-care UI lock preventing accidental changes on car screens.
 * Not used for authentication or storing sensitive secrets.
 */
object SettingsPinGuard {
    const val REQUIRED_PIN = "2048"
    const val PIN_LENGTH = 4

    fun verify(input: String): Boolean = input == REQUIRED_PIN
}

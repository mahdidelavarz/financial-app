package com.mahdidelavarz.finance.ui.theme

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

private val Context.settings by preferencesDataStore("settings")

/** Remembers the chosen palette and mode on this device. */
class ThemeStore(private val context: Context) {
    private val palette = stringPreferencesKey("palette")
    private val mode = stringPreferencesKey("theme_mode")

    val choice = context.settings.data.map { saved ->
        ThemeChoice(
            palette = Palettes.byId(saved[palette]),
            mode = ThemeMode.entries.find { it.name == saved[mode] } ?: ThemeMode.SYSTEM,
        )
    }

    suspend fun save(choice: ThemeChoice) {
        context.settings.edit {
            it[palette] = choice.palette.id
            it[mode] = choice.mode.name
        }
    }
}

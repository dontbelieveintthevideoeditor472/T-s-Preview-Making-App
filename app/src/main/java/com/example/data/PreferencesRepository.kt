package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "preview_maker_prefs")

data class StudioPreferences(
    val trimStartSec: Float = 0f,
    val trimDurationSec: Float = 1.2f,
    val tvSimMode: TvSimSourceMode = TvSimSourceMode.BUNDLED_MAP,
    /** Exact FFmpeg `linesync` parameter: eq contrast = (1 - linesync) * 3. Default 0.75 per Preview 1280 spec. */
    val tvSimLineSync: Float = 0.75f,
    val tvSimScanlines: Boolean = false,
    val tvSimChromaShift: Boolean = false,
    val includeAudioPitch: Boolean = true,
) {
    val eqContrast: Float
        get() = ((1f - tvSimLineSync) * 3f).coerceIn(0f, 3f)
}

class PreferencesRepository(private val context: Context) {

    val preferences: Flow<StudioPreferences> = context.studioDataStore.data.map { prefs ->
        val modeName = prefs[KEY_TVSIM_MODE] ?: TvSimSourceMode.BUNDLED_MAP.name
        val mode = runCatching { TvSimSourceMode.valueOf(modeName) }
            .getOrDefault(TvSimSourceMode.BUNDLED_MAP)
        StudioPreferences(
            trimStartSec = prefs[KEY_TRIM_START] ?: 0f,
            trimDurationSec = (prefs[KEY_TRIM_DURATION] ?: 1.2f).coerceIn(0.2f, 10f),
            tvSimMode = mode,
            tvSimLineSync = (prefs[KEY_TVSIM_LINESYNC] ?: 0.75f).coerceIn(0f, 1f),
            tvSimScanlines = prefs[KEY_TVSIM_SCANLINES] ?: false,
            tvSimChromaShift = prefs[KEY_TVSIM_CHROMA] ?: false,
            includeAudioPitch = prefs[KEY_AUDIO_PITCH] ?: true,
        )
    }

    suspend fun update(transform: (StudioPreferences) -> StudioPreferences) {
        context.studioDataStore.edit { prefs ->
            val currentMode = runCatching {
                TvSimSourceMode.valueOf(prefs[KEY_TVSIM_MODE] ?: TvSimSourceMode.BUNDLED_MAP.name)
            }.getOrDefault(TvSimSourceMode.BUNDLED_MAP)
            val current = StudioPreferences(
                trimStartSec = prefs[KEY_TRIM_START] ?: 0f,
                trimDurationSec = prefs[KEY_TRIM_DURATION] ?: 1.2f,
                tvSimMode = currentMode,
                tvSimLineSync = prefs[KEY_TVSIM_LINESYNC] ?: 0.75f,
                tvSimScanlines = prefs[KEY_TVSIM_SCANLINES] ?: false,
                tvSimChromaShift = prefs[KEY_TVSIM_CHROMA] ?: false,
                includeAudioPitch = prefs[KEY_AUDIO_PITCH] ?: true,
            )
            val next = transform(current)
            prefs[KEY_TRIM_START] = next.trimStartSec
            prefs[KEY_TRIM_DURATION] = next.trimDurationSec
            prefs[KEY_TVSIM_MODE] = next.tvSimMode.name
            prefs[KEY_TVSIM_LINESYNC] = next.tvSimLineSync
            prefs[KEY_TVSIM_SCANLINES] = next.tvSimScanlines
            prefs[KEY_TVSIM_CHROMA] = next.tvSimChromaShift
            prefs[KEY_AUDIO_PITCH] = next.includeAudioPitch
        }
    }

    companion object {
        private val KEY_TRIM_START = floatPreferencesKey("trim_start_sec")
        private val KEY_TRIM_DURATION = floatPreferencesKey("trim_duration_sec")
        private val KEY_TVSIM_MODE = stringPreferencesKey("tvsim_mode")
        private val KEY_TVSIM_LINESYNC = floatPreferencesKey("tvsim_linesync")
        private val KEY_TVSIM_SCANLINES = booleanPreferencesKey("tvsim_scanlines")
        private val KEY_TVSIM_CHROMA = booleanPreferencesKey("tvsim_chroma")
        private val KEY_AUDIO_PITCH = booleanPreferencesKey("include_audio_pitch")
    }
}

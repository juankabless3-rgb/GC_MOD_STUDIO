package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "gc_mod_studio_prefs")

data class StudioSettings(
    val autoHashOnImport: Boolean = true,
    val strictOriginalByteCheck: Boolean = true,
    val uppercaseHex: Boolean = true,
    val bufferSizeKb: Int = 256,
    val cacheFstInDatabase: Boolean = true
)

class StudioPreferences(private val context: Context) {
    private object Keys {
        val AUTO_HASH = booleanPreferencesKey("auto_hash_on_import")
        val STRICT_CHECK = booleanPreferencesKey("strict_original_byte_check")
        val UPPERCASE_HEX = booleanPreferencesKey("uppercase_hex")
        val BUFFER_SIZE_KB = intPreferencesKey("buffer_size_kb")
        val CACHE_FST = booleanPreferencesKey("cache_fst_in_database")
    }

    val settings: Flow<StudioSettings> = context.studioDataStore.data.map { prefs ->
        StudioSettings(
            autoHashOnImport = prefs[Keys.AUTO_HASH] ?: true,
            strictOriginalByteCheck = prefs[Keys.STRICT_CHECK] ?: true,
            uppercaseHex = prefs[Keys.UPPERCASE_HEX] ?: true,
            bufferSizeKb = prefs[Keys.BUFFER_SIZE_KB] ?: 256,
            cacheFstInDatabase = prefs[Keys.CACHE_FST] ?: true
        )
    }

    suspend fun setAutoHash(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.AUTO_HASH] = enabled }
    }

    suspend fun setStrictOriginalByteCheck(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.STRICT_CHECK] = enabled }
    }

    suspend fun setUppercaseHex(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.UPPERCASE_HEX] = enabled }
    }

    suspend fun setBufferSizeKb(sizeKb: Int) {
        context.studioDataStore.edit { it[Keys.BUFFER_SIZE_KB] = sizeKb }
    }

    suspend fun setCacheFst(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.CACHE_FST] = enabled }
    }
}

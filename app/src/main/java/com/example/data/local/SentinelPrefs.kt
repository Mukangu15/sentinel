package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sentinelDataStore by preferencesDataStore(name = "sentinel_preferences")

class SentinelPrefs(private val context: Context) {
    private val keyLegalAccepted = booleanPreferencesKey("legal_disclaimer_accepted")

    val legalAccepted: Flow<Boolean> = context.sentinelDataStore.data.map { prefs ->
        prefs[keyLegalAccepted] ?: false
    }

    suspend fun setLegalAccepted(accepted: Boolean) {
        context.sentinelDataStore.edit { prefs ->
            prefs[keyLegalAccepted] = accepted
        }
    }
}

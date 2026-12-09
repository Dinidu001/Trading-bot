package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BotConfig
import com.example.model.BybitAccountConfig
import com.example.model.TradeRecord
import com.example.model.XmAccountConfig
import com.example.ui.theme.ThemePreference
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "gold_pulse_prefs")

class AppPreferencesRepository(private val context: Context) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val xmAdapter = moshi.adapter(XmAccountConfig::class.java)
    private val bybitAdapter = moshi.adapter(BybitAccountConfig::class.java)
    private val botAdapter = moshi.adapter(BotConfig::class.java)
    private val tradeListType = Types.newParameterizedType(List::class.java, TradeRecord::class.java)
    private val tradesAdapter = moshi.adapter<List<TradeRecord>>(tradeListType)

    private object Keys {
        val XM_CONFIG = stringPreferencesKey("xm_config_json")
        val BYBIT_CONFIG = stringPreferencesKey("bybit_config_json")
        val BOT_CONFIG = stringPreferencesKey("bot_config_json")
        val TRADE_HISTORY = stringPreferencesKey("trade_history_json")
        val THEME_PREF = stringPreferencesKey("theme_preference")
    }

    val xmConfigFlow: Flow<XmAccountConfig> = context.dataStore.data.map { prefs ->
        prefs[Keys.XM_CONFIG]?.let { json ->
            runCatching { xmAdapter.fromJson(json) }.getOrNull()
        } ?: XmAccountConfig()
    }

    val bybitConfigFlow: Flow<BybitAccountConfig> = context.dataStore.data.map { prefs ->
        prefs[Keys.BYBIT_CONFIG]?.let { json ->
            runCatching { bybitAdapter.fromJson(json) }.getOrNull()
        } ?: BybitAccountConfig()
    }

    val botConfigFlow: Flow<BotConfig> = context.dataStore.data.map { prefs ->
        prefs[Keys.BOT_CONFIG]?.let { json ->
            runCatching { botAdapter.fromJson(json) }.getOrNull()
        } ?: BotConfig()
    }

    val tradeHistoryFlow: Flow<List<TradeRecord>> = context.dataStore.data.map { prefs ->
        prefs[Keys.TRADE_HISTORY]?.let { json ->
            runCatching { tradesAdapter.fromJson(json) }.getOrNull()
        } ?: emptyList()
    }

    val themePreferenceFlow: Flow<ThemePreference> = context.dataStore.data.map { prefs ->
        prefs[Keys.THEME_PREF]?.let { name ->
            runCatching { ThemePreference.valueOf(name) }.getOrNull()
        } ?: ThemePreference.SYSTEM
    }

    suspend fun saveXmConfig(config: XmAccountConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.XM_CONFIG] = xmAdapter.toJson(config)
        }
    }

    suspend fun saveBybitConfig(config: BybitAccountConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BYBIT_CONFIG] = bybitAdapter.toJson(config)
        }
    }

    suspend fun saveBotConfig(config: BotConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BOT_CONFIG] = botAdapter.toJson(config)
        }
    }

    suspend fun saveTradeHistory(trades: List<TradeRecord>) {
        val capped = trades.take(80)
        context.dataStore.edit { prefs ->
            prefs[Keys.TRADE_HISTORY] = tradesAdapter.toJson(capped)
        }
    }

    suspend fun saveThemePreference(theme: ThemePreference) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_PREF] = theme.name
        }
    }
}

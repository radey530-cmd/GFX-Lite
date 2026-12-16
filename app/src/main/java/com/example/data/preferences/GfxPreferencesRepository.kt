package com.example.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.example.domain.model.GameSettings
import com.example.domain.model.SessionReport
import com.example.ui.theme.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class SettingsExportBundle(
    val schemaVersion: Int = 1,
    val exportedAtMs: Long = 0L,
    val languageCode: String = AppLanguage.ARABIC.code,
    val selectedPackage: String? = null,
    val customPackages: Set<String> = emptySet(),
    val gameSettings: Map<String, GameSettings> = emptyMap(),
    val boosterDndEnabled: Boolean = false,
    val thermalAutoDownscaleEnabled: Boolean = true,
    val overlayHudEnabled: Boolean = false
)

data class StoredAppState(
    val language: AppLanguage = AppLanguage.ARABIC,
    val selectedPackage: String? = null,
    val customPackages: Set<String> = emptySet(),
    val gameSettings: Map<String, GameSettings> = emptyMap(),
    val playTimeMs: Map<String, Long> = emptyMap(),
    val firstRunTimestampMs: Long = 0L,
    val lastUsageScanMs: Long = 0L,
    val benchmarkBaselineScore: Double? = null,
    val textureConsentAccepted: Boolean = false,
    val boosterDndEnabled: Boolean = false,
    val thermalAutoDownscaleEnabled: Boolean = true,
    val overlayHudEnabled: Boolean = false,
    val lastSessionReport: SessionReport? = null
)

@Singleton
class GfxPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val json: Json
) {
    private object Keys {
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val SELECTED_PACKAGE = stringPreferencesKey("selected_package")
        val CUSTOM_PACKAGES = stringSetPreferencesKey("custom_packages")
        val GAME_SETTINGS_JSON = stringPreferencesKey("game_settings_json")
        val PLAY_TIME_JSON = stringPreferencesKey("play_time_json")
        val FIRST_RUN_TS = longPreferencesKey("first_run_ts")
        val LAST_USAGE_SCAN_TS = longPreferencesKey("last_usage_scan_ts")
        val BENCHMARK_BASELINE = doublePreferencesKey("benchmark_baseline")
        val TEXTURE_CONSENT = booleanPreferencesKey("texture_consent_accepted")
        val BOOSTER_DND = booleanPreferencesKey("booster_dnd_enabled")
        val BOOSTER_THERMAL_GUARD = booleanPreferencesKey("booster_thermal_guard")
        val BOOSTER_OVERLAY = booleanPreferencesKey("booster_overlay_enabled")
        val LAST_SESSION_REPORT_JSON = stringPreferencesKey("last_session_report_json")
    }

    val stateFlow: Flow<StoredAppState> = dataStore.data.map { prefs ->
        val lang = if (prefs[Keys.LANGUAGE_CODE] == AppLanguage.ENGLISH.code) {
            AppLanguage.ENGLISH
        } else {
            AppLanguage.ARABIC
        }
        val settingsMap = decodeSettingsMap(prefs[Keys.GAME_SETTINGS_JSON])
        val playTimeMap = decodePlayTimeMap(prefs[Keys.PLAY_TIME_JSON])
        StoredAppState(
            language = lang,
            selectedPackage = prefs[Keys.SELECTED_PACKAGE],
            customPackages = prefs[Keys.CUSTOM_PACKAGES] ?: emptySet(),
            gameSettings = settingsMap,
            playTimeMs = playTimeMap,
            firstRunTimestampMs = prefs[Keys.FIRST_RUN_TS] ?: 0L,
            lastUsageScanMs = prefs[Keys.LAST_USAGE_SCAN_TS] ?: 0L,
            benchmarkBaselineScore = prefs[Keys.BENCHMARK_BASELINE],
            textureConsentAccepted = prefs[Keys.TEXTURE_CONSENT] ?: false,
            boosterDndEnabled = prefs[Keys.BOOSTER_DND] ?: false,
            thermalAutoDownscaleEnabled = prefs[Keys.BOOSTER_THERMAL_GUARD] ?: true,
            overlayHudEnabled = prefs[Keys.BOOSTER_OVERLAY] ?: false,
            lastSessionReport = decodeSessionReport(prefs[Keys.LAST_SESSION_REPORT_JSON])
        )
    }

    suspend fun ensureFirstRunTimestamp(nowMs: Long): Long {
        val current = dataStore.data.first()[Keys.FIRST_RUN_TS]
        if (current != null && current > 0L) return current
        dataStore.edit { prefs ->
            val existing = prefs[Keys.FIRST_RUN_TS]
            if (existing == null || existing <= 0L) {
                prefs[Keys.FIRST_RUN_TS] = nowMs
                prefs[Keys.LAST_USAGE_SCAN_TS] = nowMs
            }
        }
        return dataStore.data.first()[Keys.FIRST_RUN_TS] ?: nowMs
    }

    suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE_CODE] = language.code
        }
    }

    suspend fun setSelectedPackage(packageName: String) {
        dataStore.edit { prefs ->
            prefs[Keys.SELECTED_PACKAGE] = packageName
        }
    }

    suspend fun addCustomPackage(packageName: String) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_PACKAGES] ?: emptySet()
            prefs[Keys.CUSTOM_PACKAGES] = current + packageName
            prefs[Keys.SELECTED_PACKAGE] = packageName
        }
    }

    suspend fun removeCustomPackage(packageName: String) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_PACKAGES] ?: emptySet()
            prefs[Keys.CUSTOM_PACKAGES] = current - packageName
            if (prefs[Keys.SELECTED_PACKAGE] == packageName) {
                prefs.remove(Keys.SELECTED_PACKAGE)
            }
        }
    }

    suspend fun saveGameSettings(settings: GameSettings) {
        dataStore.edit { prefs ->
            val map = decodeSettingsMap(prefs[Keys.GAME_SETTINGS_JSON]).toMutableMap()
            map[settings.packageName] = settings
            prefs[Keys.GAME_SETTINGS_JSON] = json.encodeToString(map)
        }
    }

    suspend fun getOrSetBenchmarkBaseline(newScoreIfMissing: Double): Double {
        val existing = dataStore.data.first()[Keys.BENCHMARK_BASELINE]
        if (existing != null && existing > 0.0) return existing
        dataStore.edit { prefs ->
            val current = prefs[Keys.BENCHMARK_BASELINE]
            if (current == null || current <= 0.0) {
                prefs[Keys.BENCHMARK_BASELINE] = newScoreIfMissing
            }
        }
        return dataStore.data.first()[Keys.BENCHMARK_BASELINE] ?: newScoreIfMissing
    }

    suspend fun resetBenchmarkBaseline(newBaselineScore: Double) {
        dataStore.edit { prefs ->
            prefs[Keys.BENCHMARK_BASELINE] = newBaselineScore
        }
    }

    suspend fun updatePlayTime(deltasMs: Map<String, Long>, scanEndMs: Long) {
        dataStore.edit { prefs ->
            val current = decodePlayTimeMap(prefs[Keys.PLAY_TIME_JSON]).toMutableMap()
            deltasMs.forEach { (pkg, delta) ->
                if (delta > 0L) {
                    current[pkg] = (current[pkg] ?: 0L) + delta
                }
            }
            prefs[Keys.PLAY_TIME_JSON] = json.encodeToString(current)
            prefs[Keys.LAST_USAGE_SCAN_TS] = scanEndMs
        }
    }

    suspend fun setTextureConsentAccepted(accepted: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.TEXTURE_CONSENT] = accepted
        }
    }

    suspend fun setBoosterDndEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.BOOSTER_DND] = enabled
        }
    }

    suspend fun setThermalAutoDownscaleEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.BOOSTER_THERMAL_GUARD] = enabled
        }
    }

    suspend fun setOverlayHudEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.BOOSTER_OVERLAY] = enabled
        }
    }

    suspend fun saveLastSessionReport(report: SessionReport) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_SESSION_REPORT_JSON] = json.encodeToString(report)
        }
    }

    suspend fun exportSettingsJson(): Pair<String, Int> {
        val current = stateFlow.first()
        val bundle = SettingsExportBundle(
            schemaVersion = 1,
            exportedAtMs = System.currentTimeMillis(),
            languageCode = current.language.code,
            selectedPackage = current.selectedPackage,
            customPackages = current.customPackages,
            gameSettings = current.gameSettings,
            boosterDndEnabled = current.boosterDndEnabled,
            thermalAutoDownscaleEnabled = current.thermalAutoDownscaleEnabled,
            overlayHudEnabled = current.overlayHudEnabled
        )
        val prettyJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }
        return prettyJson.encodeToString(bundle) to current.gameSettings.size
    }

    suspend fun importSettingsJson(rawJson: String): Result<Int> = runCatching {
        val decoded = json.decodeFromString<SettingsExportBundle>(rawJson)
        val safePackageRegex = Regex("^[a-zA-Z0-9._]+$")
        val filteredCustom = decoded.customPackages.filter { safePackageRegex.matches(it) }.toSet()
        val filteredSettings = decoded.gameSettings.filterKeys { safePackageRegex.matches(it) }

        dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE_CODE] = if (decoded.languageCode == AppLanguage.ENGLISH.code) {
                AppLanguage.ENGLISH.code
            } else {
                AppLanguage.ARABIC.code
            }
            val selected = decoded.selectedPackage?.takeIf { safePackageRegex.matches(it) }
            if (selected != null) {
                prefs[Keys.SELECTED_PACKAGE] = selected
            }
            val existingCustom = prefs[Keys.CUSTOM_PACKAGES] ?: emptySet()
            prefs[Keys.CUSTOM_PACKAGES] = existingCustom + filteredCustom

            val existingSettings = decodeSettingsMap(prefs[Keys.GAME_SETTINGS_JSON]).toMutableMap()
            filteredSettings.forEach { (pkg, cfg) ->
                existingSettings[pkg] = cfg.copy(
                    packageName = pkg,
                    resolutionPercent = cfg.resolutionPercent.coerceIn(50, 90),
                    textureLevel = cfg.textureLevel.coerceIn(0, 4)
                )
            }
            prefs[Keys.GAME_SETTINGS_JSON] = json.encodeToString(existingSettings)
            prefs[Keys.BOOSTER_DND] = decoded.boosterDndEnabled
            prefs[Keys.BOOSTER_THERMAL_GUARD] = decoded.thermalAutoDownscaleEnabled
            prefs[Keys.BOOSTER_OVERLAY] = decoded.overlayHudEnabled
        }
        filteredSettings.size
    }

    private fun decodeSettingsMap(raw: String?): Map<String, GameSettings> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, GameSettings>>(raw)
        }.getOrDefault(emptyMap())
    }

    private fun decodePlayTimeMap(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, Long>>(raw)
        }.getOrDefault(emptyMap())
    }

    private fun decodeSessionReport(raw: String?): SessionReport? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            json.decodeFromString<SessionReport>(raw)
        }.getOrNull()
    }
}

package com.auraedge.app.model

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single source of truth for all AuraEdge preferences, backed by SharedPreferences
 * and exposed reactively via StateFlow so the UI, live preview, and AccessibilityService
 * stay synchronized instantaneously.
 */
class PrefsRepository(context: Context) {

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)

    private val _edgeConfig = MutableStateFlow(readEdgeConfig())
    val edgeConfig: StateFlow<EdgeConfig> = _edgeConfig.asStateFlow()

    private val _whiteBarConfig = MutableStateFlow(readWhiteBarConfig())
    val whiteBarConfig: StateFlow<WhiteBarConfig> = _whiteBarConfig.asStateFlow()

    private val _uiConfig = MutableStateFlow(readUiConfig())
    val uiConfig: StateFlow<AppUiConfig> = _uiConfig.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        _edgeConfig.value = readEdgeConfig()
        _whiteBarConfig.value = readWhiteBarConfig()
        _uiConfig.value = readUiConfig()
    }

    init {
        sp.registerOnSharedPreferenceChangeListener(listener)
    }

    fun currentEdgeConfig(): EdgeConfig = readEdgeConfig()
    fun currentWhiteBarConfig(): WhiteBarConfig = readWhiteBarConfig()
    fun currentUiConfig(): AppUiConfig = readUiConfig()

    fun updateEdge(transform: (EdgeConfig) -> EdgeConfig) {
        val next = transform(readEdgeConfig())
        writeEdgeConfig(next)
        _edgeConfig.value = next
    }

    fun updateWhiteBar(transform: (WhiteBarConfig) -> WhiteBarConfig) {
        val next = transform(readWhiteBarConfig())
        writeWhiteBarConfig(next)
        _whiteBarConfig.value = next
    }

    fun updateUi(transform: (AppUiConfig) -> AppUiConfig) {
        val next = transform(readUiConfig())
        sp.edit()
            .putString(KEY_THEME_MODE, next.themeMode.key)
            .putBoolean(KEY_DYNAMIC_COLOR, next.dynamicColor)
            .apply()
        _uiConfig.value = next
    }

    fun resetAll() {
        sp.edit().clear().apply()
        _edgeConfig.value = readEdgeConfig()
        _whiteBarConfig.value = readWhiteBarConfig()
        _uiConfig.value = readUiConfig()
    }

    private fun readEdgeConfig(): EdgeConfig = EdgeConfig(
        enabled = sp.getBoolean(KEY_ENABLED, true),
        touchPassthroughSafe = sp.getBoolean(KEY_TOUCH_SAFE, true),
        paletteKey = AuraPalette.find(sp.getString(KEY_PALETTE, null)).key,
        introStyle = IntroStyle.fromKey(sp.getString(KEY_INTRO_STYLE, null)),
        originEdge = OriginEdge.fromKey(sp.getString(KEY_ORIGIN_EDGE, null)),
        originPosition = sp.getFloat(KEY_ORIGIN_POS, 0.45f).coerceIn(0f, 1f),
        originLineCm = sp.getFloat(KEY_ORIGIN_LINE_CM, 1.1f).coerceIn(0.2f, 3.0f),
        cornerAuto = sp.getBoolean(KEY_CORNER_AUTO, true),
        cornerRadiusDp = sp.getFloat(KEY_CORNER_RADIUS_DP, 38f).coerceIn(0f, 72f),
        widthScale = sp.getFloat(KEY_WIDTH_SCALE, 1.0f).coerceIn(0.45f, 2.2f),
        rimVivid = sp.getFloat(KEY_RIM_VIVID, 1.15f).coerceIn(0.5f, 1.8f),
        prismDispersion = sp.getFloat(KEY_PRISM_DISPERSION, 0.65f).coerceIn(0f, 1.5f),
        flowSpeed = sp.getFloat(KEY_FLOW_SPEED, 1.0f).coerceIn(0.25f, 2.5f),
        waveStrength = sp.getFloat(KEY_WAVE_STRENGTH, 1.0f).coerceIn(0f, 1.8f),
        filmVivid = sp.getFloat(KEY_FILM_VIVID, 1.10f).coerceIn(0.5f, 1.8f),
        waveDurationSec = sp.getFloat(KEY_WAVE_DURATION_SEC, 1.15f).coerceIn(0.45f, 2.8f),
        durationSec = sp.getInt(KEY_DURATION_SEC, 8).coerceIn(2, 30),
        voiceGain = sp.getFloat(KEY_VOICE_GAIN, 1.6f).coerceIn(0f, 3.0f),
        useMicrophone = sp.getBoolean(KEY_USE_MIC, false),
        soundEnabled = sp.getBoolean(KEY_SOUND_ENABLED, true),
        chimePreset = ChimePreset.fromKey(sp.getString(KEY_CHIME_PRESET, null)),
        customSoundName = sp.getString(KEY_CUSTOM_SOUND_NAME, "") ?: "",
        soundDelayMs = sp.getInt(KEY_SOUND_DELAY_MS, 0).coerceIn(0, 300),
        preferredAssistantPackage = sp.getString(KEY_PREFERRED_ASSISTANT, "") ?: "",
        customAssistantPackage = sp.getString(KEY_CUSTOM_ASSISTANT, "") ?: ""
    )

    private fun writeEdgeConfig(c: EdgeConfig) {
        sp.edit()
            .putBoolean(KEY_ENABLED, c.enabled)
            .putBoolean(KEY_TOUCH_SAFE, c.touchPassthroughSafe)
            .putString(KEY_PALETTE, c.paletteKey)
            .putString(KEY_INTRO_STYLE, c.introStyle.key)
            .putString(KEY_ORIGIN_EDGE, c.originEdge.key)
            .putFloat(KEY_ORIGIN_POS, c.originPosition)
            .putFloat(KEY_ORIGIN_LINE_CM, c.originLineCm)
            .putBoolean(KEY_CORNER_AUTO, c.cornerAuto)
            .putFloat(KEY_CORNER_RADIUS_DP, c.cornerRadiusDp)
            .putFloat(KEY_WIDTH_SCALE, c.widthScale)
            .putFloat(KEY_RIM_VIVID, c.rimVivid)
            .putFloat(KEY_PRISM_DISPERSION, c.prismDispersion)
            .putFloat(KEY_FLOW_SPEED, c.flowSpeed)
            .putFloat(KEY_WAVE_STRENGTH, c.waveStrength)
            .putFloat(KEY_FILM_VIVID, c.filmVivid)
            .putFloat(KEY_WAVE_DURATION_SEC, c.waveDurationSec)
            .putInt(KEY_DURATION_SEC, c.durationSec)
            .putFloat(KEY_VOICE_GAIN, c.voiceGain)
            .putBoolean(KEY_USE_MIC, c.useMicrophone)
            .putBoolean(KEY_SOUND_ENABLED, c.soundEnabled)
            .putString(KEY_CHIME_PRESET, c.chimePreset.key)
            .putString(KEY_CUSTOM_SOUND_NAME, c.customSoundName)
            .putInt(KEY_SOUND_DELAY_MS, c.soundDelayMs)
            .putString(KEY_PREFERRED_ASSISTANT, c.preferredAssistantPackage)
            .putString(KEY_CUSTOM_ASSISTANT, c.customAssistantPackage)
            .apply()
    }

    private fun readWhiteBarConfig(): WhiteBarConfig = WhiteBarConfig(
        enabled = sp.getBoolean(KEY_WB_ENABLED, false),
        hideLandscape = sp.getBoolean(KEY_WB_HIDE_LAND, true),
        widthPct = sp.getFloat(KEY_WB_WIDTH_PCT, 0.37f).coerceIn(0.18f, 0.65f),
        heightDp = sp.getFloat(KEY_WB_HEIGHT_DP, 5.0f).coerceIn(2.5f, 10f),
        bottomMarginDp = sp.getFloat(KEY_WB_BOTTOM_DP, 11.0f).coerceIn(2f, 32f),
        opacity = sp.getFloat(KEY_WB_OPACITY, 0.88f).coerceIn(0.2f, 1.0f),
        strokeDp = sp.getFloat(KEY_WB_STROKE_DP, 0.6f).coerceIn(0f, 2.5f),
        shadowDp = sp.getFloat(KEY_WB_SHADOW_DP, 3.0f).coerceIn(0f, 10f),
        color = sp.getInt(KEY_WB_COLOR, 0xFFFFFFFF.toInt()),
        longPressMs = sp.getInt(KEY_WB_LONGPRESS_MS, 480).coerceIn(220, 1000)
    )

    private fun writeWhiteBarConfig(c: WhiteBarConfig) {
        sp.edit()
            .putBoolean(KEY_WB_ENABLED, c.enabled)
            .putBoolean(KEY_WB_HIDE_LAND, c.hideLandscape)
            .putFloat(KEY_WB_WIDTH_PCT, c.widthPct)
            .putFloat(KEY_WB_HEIGHT_DP, c.heightDp)
            .putFloat(KEY_WB_BOTTOM_DP, c.bottomMarginDp)
            .putFloat(KEY_WB_OPACITY, c.opacity)
            .putFloat(KEY_WB_STROKE_DP, c.strokeDp)
            .putFloat(KEY_WB_SHADOW_DP, c.shadowDp)
            .putInt(KEY_WB_COLOR, c.color)
            .putInt(KEY_WB_LONGPRESS_MS, c.longPressMs)
            .apply()
    }

    private fun readUiConfig(): AppUiConfig = AppUiConfig(
        themeMode = ThemeMode.fromKey(sp.getString(KEY_THEME_MODE, null)),
        dynamicColor = sp.getBoolean(KEY_DYNAMIC_COLOR, true)
    )

    companion object {
        private const val PREFS_FILE = "auraedge_prefs"

        private const val KEY_ENABLED = "enabled"
        private const val KEY_TOUCH_SAFE = "touch_passthrough_safe"
        private const val KEY_PALETTE = "palette"
        private const val KEY_INTRO_STYLE = "intro_style"
        private const val KEY_ORIGIN_EDGE = "origin_edge"
        private const val KEY_ORIGIN_POS = "origin_pos"
        private const val KEY_ORIGIN_LINE_CM = "origin_line_cm"
        private const val KEY_CORNER_AUTO = "corner_auto"
        private const val KEY_CORNER_RADIUS_DP = "corner_radius_dp"
        private const val KEY_WIDTH_SCALE = "width_scale"
        private const val KEY_RIM_VIVID = "rim_vivid"
        private const val KEY_PRISM_DISPERSION = "prism_dispersion"
        private const val KEY_FLOW_SPEED = "flow_speed"
        private const val KEY_WAVE_STRENGTH = "wave_strength"
        private const val KEY_FILM_VIVID = "film_vivid"
        private const val KEY_WAVE_DURATION_SEC = "wave_duration_sec"
        private const val KEY_DURATION_SEC = "duration_sec"
        private const val KEY_VOICE_GAIN = "voice_gain"
        private const val KEY_USE_MIC = "use_mic"
        private const val KEY_SOUND_ENABLED = "sound_enabled"
        private const val KEY_CHIME_PRESET = "chime_preset"
        private const val KEY_CUSTOM_SOUND_NAME = "custom_sound_name"
        private const val KEY_SOUND_DELAY_MS = "sound_delay_ms"
        private const val KEY_PREFERRED_ASSISTANT = "preferred_assistant"
        private const val KEY_CUSTOM_ASSISTANT = "custom_assistant"

        private const val KEY_WB_ENABLED = "wb_enabled"
        private const val KEY_WB_HIDE_LAND = "wb_hide_land"
        private const val KEY_WB_WIDTH_PCT = "wb_width_pct"
        private const val KEY_WB_HEIGHT_DP = "wb_height_dp"
        private const val KEY_WB_BOTTOM_DP = "wb_bottom_dp"
        private const val KEY_WB_OPACITY = "wb_opacity"
        private const val KEY_WB_STROKE_DP = "wb_stroke_dp"
        private const val KEY_WB_SHADOW_DP = "wb_shadow_dp"
        private const val KEY_WB_COLOR = "wb_color"
        private const val KEY_WB_LONGPRESS_MS = "wb_longpress_ms"

        private const val KEY_THEME_MODE = "ui_theme_mode"
        private const val KEY_DYNAMIC_COLOR = "ui_dynamic_color"

        @Volatile
        private var instance: PrefsRepository? = null

        fun get(context: Context): PrefsRepository =
            instance ?: synchronized(this) {
                instance ?: PrefsRepository(context.applicationContext).also { instance = it }
            }
    }
}

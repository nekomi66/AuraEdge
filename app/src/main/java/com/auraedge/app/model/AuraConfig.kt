package com.auraedge.app.model

enum class IntroStyle(val key: String) {
    EXTEND("extend"),
    FADE("fade"),
    ORBIT("orbit");

    companion object {
        fun fromKey(key: String?): IntroStyle =
            entries.firstOrNull { it.key == key } ?: EXTEND
    }
}

enum class OriginEdge(val key: String) {
    AUTO("auto"),
    RIGHT("right"),
    LEFT("left"),
    BOTTOM("bottom"),
    TOP("top");

    companion object {
        fun fromKey(key: String?): OriginEdge =
            entries.firstOrNull { it.key == key } ?: AUTO
    }
}

enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    DARK("dark"),
    LIGHT("light");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: DARK
    }
}

enum class ChimePreset(val key: String, val labelEn: String, val labelZh: String) {
    PRISM("prism", "Prism Chime", "棱镜清音"),
    AURORA("aurora", "Aurora Bloom", "极光和弦"),
    CRYSTAL("crystal", "Crystal Bell", "水晶铃音"),
    PULSE("pulse", "Soft Pulse", "柔波轻鸣"),
    CUSTOM("custom", "Custom Audio", "自定义音频");

    fun localizedLabel(isChinese: Boolean): String = if (isChinese) labelZh else labelEn

    companion object {
        fun fromKey(key: String?): ChimePreset =
            entries.firstOrNull { it.key == key } ?: PRISM
    }
}

data class ResolvedOrigin(
    val edge: OriginEdge,
    val position: Float
)

data class EdgeConfig(
    val enabled: Boolean = true,
    val touchPassthroughSafe: Boolean = true,
    val paletteKey: String = AuraPalette.APPLE_INTELLIGENCE.key,
    val introStyle: IntroStyle = IntroStyle.EXTEND,
    val originEdge: OriginEdge = OriginEdge.AUTO,
    val originPosition: Float = 0.45f,
    val originLineCm: Float = 1.1f,
    val cornerAuto: Boolean = true,
    val cornerRadiusDp: Float = 38f,
    val widthScale: Float = 1.0f,
    val rimVivid: Float = 1.15f,
    val prismDispersion: Float = 0.65f,
    val flowSpeed: Float = 1.0f,
    val waveStrength: Float = 1.0f,
    val filmVivid: Float = 1.10f,
    val waveDurationSec: Float = 1.15f,
    val durationSec: Int = 8,
    val voiceGain: Float = 1.6f,
    val useMicrophone: Boolean = false,
    val soundEnabled: Boolean = true,
    val chimePreset: ChimePreset = ChimePreset.PRISM,
    val customSoundName: String = "",
    val soundDelayMs: Int = 0,
    val preferredAssistantPackage: String = "",
    val customAssistantPackage: String = ""
) {
    val palette: AuraPalette
        get() = AuraPalette.find(paletteKey)

    fun resolveOrigin(forceBottom: Boolean, isVoiceTrigger: Boolean): ResolvedOrigin {
        if (forceBottom) {
            return ResolvedOrigin(OriginEdge.BOTTOM, 0.50f)
        }
        return when (originEdge) {
            OriginEdge.AUTO -> {
                if (isVoiceTrigger) ResolvedOrigin(OriginEdge.BOTTOM, 0.50f)
                else ResolvedOrigin(OriginEdge.RIGHT, 0.45f)
            }
            else -> ResolvedOrigin(originEdge, originPosition.coerceIn(0f, 1f))
        }
    }
}

data class WhiteBarConfig(
    val enabled: Boolean = false,
    val hideLandscape: Boolean = true,
    val widthPct: Float = 0.37f,
    val heightDp: Float = 5.0f,
    val bottomMarginDp: Float = 11.0f,
    val opacity: Float = 0.88f,
    val strokeDp: Float = 0.6f,
    val shadowDp: Float = 3.0f,
    val color: Int = 0xFFFFFFFF.toInt(),
    val longPressMs: Int = 480
)

data class AppUiConfig(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = true
)

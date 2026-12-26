package com.auraedge.app.model

/**
 * Curated 8-stop harmonic color palettes for the edge glow shader.
 * Every palette is tuned for optical vibrancy and smooth cyclic wrapping.
 */
data class AuraPalette(
    val key: String,
    val labelEn: String,
    val labelZh: String,
    val colors: IntArray
) {
    fun localizedLabel(isChinese: Boolean): String = if (isChinese) labelZh else labelEn

    /** Normalized linear-friendly RGB floats (24 floats = 8 * RGB) for GPU uniforms. */
    fun toFloatRgbArray(): FloatArray {
        val out = FloatArray(24)
        for (i in 0 until 8) {
            val c = colors[i % colors.size]
            out[i * 3] = ((c ushr 16) and 0xFF) / 255f
            out[i * 3 + 1] = ((c ushr 8) and 0xFF) / 255f
            out[i * 3 + 2] = (c and 0xFF) / 255f
        }
        return out
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AuraPalette) return false
        return key == other.key
    }

    override fun hashCode(): Int = key.hashCode()

    companion object {
        val APPLE_INTELLIGENCE = AuraPalette(
            key = "apple_intelligence",
            labelEn = "Apple Prism",
            labelZh = "灵动虹彩",
            colors = intArrayOf(
                0xFFFF4D9E.toInt(), // Vivid Magenta
                0xFFBC54FF.toInt(), // Electric Orchid
                0xFF6B66FF.toInt(), // Indigo Violet
                0xFF2EA8FF.toInt(), // Sapphire Blue
                0xFF3CE8FF.toInt(), // Luminous Cyan
                0xFFFF9659.toInt(), // Warm Apricot
                0xFFFF5E7E.toInt(), // Coral Rose
                0xFFE04EFF.toInt()  // Prism Fuchsia
            )
        )

        val PRISM_SPECTRUM = AuraPalette(
            key = "prism",
            labelEn = "Prism Spectrum",
            labelZh = "全彩光谱",
            colors = intArrayOf(
                0xFF6F4CFF.toInt(),
                0xFFC13CFF.toInt(),
                0xFFFF2F65.toInt(),
                0xFFFF4E3A.toInt(),
                0xFFFF8A2B.toInt(),
                0xFFFFC62B.toInt(),
                0xFF16D5F2.toInt(),
                0xFF3478F6.toInt()
            )
        )

        val NORTHERN_AURORA = AuraPalette(
            key = "aurora",
            labelEn = "Northern Aurora",
            labelZh = "北境极光",
            colors = intArrayOf(
                0xFF28F0B2.toInt(),
                0xFF36D9FF.toInt(),
                0xFF5C7CFF.toInt(),
                0xFF9E5CFF.toInt(),
                0xFFDC55FF.toInt(),
                0xFF665CFF.toInt(),
                0xFF25C8F5.toInt(),
                0xFF45E3A2.toInt()
            )
        )

        val SOLAR_CORAL = AuraPalette(
            key = "sunset",
            labelEn = "Solar Coral",
            labelZh = "日落珊瑚",
            colors = intArrayOf(
                0xFFFF3B5C.toInt(),
                0xFFFF6A3D.toInt(),
                0xFFFFA53B.toInt(),
                0xFFFFD15C.toInt(),
                0xFFFF7A90.toInt(),
                0xFFFF3E9D.toInt(),
                0xFFD63CFF.toInt(),
                0xFFFF4B6E.toInt()
            )
        )

        val DEEP_OCEAN = AuraPalette(
            key = "ocean",
            labelEn = "Deep Ocean",
            labelZh = "深海蔚蓝",
            colors = intArrayOf(
                0xFF1CE8FF.toInt(),
                0xFF2FA8FF.toInt(),
                0xFF3B66FF.toInt(),
                0xFF6854FF.toInt(),
                0xFF3F8BFF.toInt(),
                0xFF22D3EE.toInt(),
                0xFF4DF2D8.toInt(),
                0xFF26B8FF.toInt()
            )
        )

        val CYBER_NEON = AuraPalette(
            key = "cyber",
            labelEn = "Cyber Neon",
            labelZh = "赛博霓虹",
            colors = intArrayOf(
                0xFFFF2E97.toInt(),
                0xFFBF40FF.toInt(),
                0xFF00E5FF.toInt(),
                0xFF00FF9D.toInt(),
                0xFF8CFF2E.toInt(),
                0xFF00D4FF.toInt(),
                0xFFFF48CB.toInt(),
                0xFFFF2A6D.toInt()
            )
        )

        val LIQUID_SILVER = AuraPalette(
            key = "monochrome",
            labelEn = "Liquid Silver",
            labelZh = "液态钛银",
            colors = intArrayOf(
                0xFFEAF3FF.toInt(),
                0xFFB8D4FF.toInt(),
                0xFFD8E6FF.toInt(),
                0xFFF5F8FF.toInt(),
                0xFFC4CEFF.toInt(),
                0xFFA4D8F8.toInt(),
                0xFFE4EEFF.toInt(),
                0xFFD0DEFF.toInt()
            )
        )

        val BIOLUMINESCENT = AuraPalette(
            key = "emerald",
            labelEn = "Bioluminescent",
            labelZh = "荧光翡翠",
            colors = intArrayOf(
                0xFF00FF7B.toInt(),
                0xFF00FFA8.toInt(),
                0xFF29F0D4.toInt(),
                0xFF7DFF00.toInt(),
                0xFFD9FF00.toInt(),
                0xFF39FF88.toInt(),
                0xFF00E6A8.toInt(),
                0xFF22FF66.toInt()
            )
        )

        val ALL: List<AuraPalette> = listOf(
            APPLE_INTELLIGENCE,
            PRISM_SPECTRUM,
            NORTHERN_AURORA,
            SOLAR_CORAL,
            DEEP_OCEAN,
            CYBER_NEON,
            LIQUID_SILVER,
            BIOLUMINESCENT
        )

        fun find(key: String?): AuraPalette =
            ALL.firstOrNull { it.key == key } ?: APPLE_INTELLIGENCE
    }
}

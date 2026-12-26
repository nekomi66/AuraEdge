package com.auraedge.app.model

/**
 * Curated 8-stop color palettes tuned for the edge glow shader.
 * Default Rainbow matches the classic Apple Intelligence / HarmonyOS luminous spectrum.
 */
data class AuraPalette(
    val key: String,
    val labelEn: String,
    val labelZh: String,
    val colors: IntArray
) {
    fun localizedLabel(isChinese: Boolean): String = if (isChinese) labelZh else labelEn

    /** Normalized RGB floats (24 floats = 8 * RGB) for GPU uniforms. */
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
        private fun mixColor(a: Int, b: Int, t: Float): Int {
            val r = (((a ushr 16) and 0xFF) * (1f - t) + ((b ushr 16) and 0xFF) * t).toInt().coerceIn(0, 255)
            val g = (((a ushr 8) and 0xFF) * (1f - t) + ((b ushr 8) and 0xFF) * t).toInt().coerceIn(0, 255)
            val bl = ((a and 0xFF) * (1f - t) + (b and 0xFF) * t).toInt().coerceIn(0, 255)
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
        }

        private fun expandAnchors(anchors: IntArray): IntArray {
            val out = IntArray(8)
            for (i in 0 until 4) {
                val c0 = anchors[i]
                val c1 = anchors[(i + 1) % 4]
                out[i * 2] = c0
                out[i * 2 + 1] = mixColor(c0, c1, 0.5f)
            }
            return out
        }

        val RAINBOW = AuraPalette(
            key = "rainbow",
            labelEn = "Prism Rainbow",
            labelZh = "默认彩虹",
            colors = intArrayOf(
                0xFFFF5CB3.toInt(),
                0xFFFF5785.toInt(),
                0xFF4D8CFF.toInt(),
                0xFF40E0FF.toInt(),
                0xFF299EFF.toInt(),
                0xFFFFC229.toInt(),
                0xFFFF9938.toInt(),
                0xFFFF6652.toInt()
            )
        )

        val AURORA = AuraPalette(
            key = "aurora",
            labelEn = "Northern Aurora",
            labelZh = "极光多彩",
            colors = expandAnchors(
                intArrayOf(
                    0xFF28F0B2.toInt(),
                    0xFF36D9FF.toInt(),
                    0xFF665CFF.toInt(),
                    0xFFDC55FF.toInt()
                )
            )
        )

        val MAGENTA = AuraPalette(
            key = "magenta",
            labelEn = "Neon Prism",
            labelZh = "霓虹多彩",
            colors = expandAnchors(
                intArrayOf(
                    0xFFFF48CB.toInt(),
                    0xFFB45CFF.toInt(),
                    0xFF36D9FF.toInt(),
                    0xFF45E3A2.toInt()
                )
            )
        )

        val COOL = AuraPalette(
            key = "cool",
            labelEn = "Deep Violet",
            labelZh = "蓝紫冷色",
            colors = expandAnchors(
                intArrayOf(
                    0xFF16D5F2.toInt(),
                    0xFF3478F6.toInt(),
                    0xFF6F4CFF.toInt(),
                    0xFFC13CFF.toInt()
                )
            )
        )

        val WARM = AuraPalette(
            key = "warm",
            labelEn = "Solar Coral",
            labelZh = "橙红暖色",
            colors = expandAnchors(
                intArrayOf(
                    0xFFFFC62B.toInt(),
                    0xFFFF8A2B.toInt(),
                    0xFFFF4E3A.toInt(),
                    0xFFFF2F65.toInt()
                )
            )
        )

        val ICE = AuraPalette(
            key = "ice",
            labelEn = "Bioluminescent",
            labelZh = "荧光绿色",
            colors = expandAnchors(
                intArrayOf(
                    0xFF00FF5A.toInt(),
                    0xFF00FFA8.toInt(),
                    0xFFD9FF00.toInt(),
                    0xFF7DFF00.toInt()
                )
            )
        )

        val SILVER = AuraPalette(
            key = "silver",
            labelEn = "Liquid Silver",
            labelZh = "液态钛银",
            colors = expandAnchors(
                intArrayOf(
                    0xFFEAF3FF.toInt(),
                    0xFFB8D4FF.toInt(),
                    0xFFF5F8FF.toInt(),
                    0xFFA4D8F8.toInt()
                )
            )
        )

        val ALL: List<AuraPalette> = listOf(
            RAINBOW,
            AURORA,
            MAGENTA,
            COOL,
            WARM,
            ICE,
            SILVER
        )

        fun find(key: String?): AuraPalette =
            ALL.firstOrNull { it.key == key } ?: RAINBOW
    }
}

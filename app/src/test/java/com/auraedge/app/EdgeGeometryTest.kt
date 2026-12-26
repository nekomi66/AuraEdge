package com.auraedge.app

import com.auraedge.app.model.EdgeConfig
import com.auraedge.app.model.IntroStyle
import com.auraedge.app.model.OriginEdge
import com.auraedge.app.render.AuraAnimationState
import com.auraedge.app.render.EdgeGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class EdgeGeometryTest {

    @Test
    fun totalPerimeter_matchesZeroRadiusRectangle() {
        val radii = floatArrayOf(0f, 0f, 0f, 0f)
        val p = EdgeGeometry.totalPerimeter(1000f, 2000f, radii)
        assertEquals(6000f, p, 0.01f)
    }

    @Test
    fun totalPerimeter_accountsForRoundedCorners() {
        val r = 100f
        val radii = floatArrayOf(r, r, r, r)
        val expected = (1000f - 200f) * 2f + (2000f - 200f) * 2f + (2.0 * PI * r).toFloat()
        val p = EdgeGeometry.totalPerimeter(1000f, 2000f, radii)
        assertEquals(expected, p, 0.05f)
    }

    @Test
    fun originCoordinate_staysNormalizedInUnitInterval() {
        val radii = floatArrayOf(110f, 110f, 110f, 110f)
        for (edge in OriginEdge.entries) {
            for (pos in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                val u = EdgeGeometry.originCoordinate(edge, pos, 1080f, 2400f, radii)
                assertTrue("Expected u in [0,1), got $u", u in 0f..1f)
            }
        }
    }

    @Test
    fun animationState_completesAllIntroModesAndExitCleanly() {
        for (style in IntroStyle.entries) {
            val cfg = EdgeConfig(introStyle = style, waveDurationSec = 1.0f)
            val anim = AuraAnimationState(cfg, preview = false)
            anim.setViewport(1080f, 2400f, 3f)
            anim.start(nowNanos = 1_000_000_000L)

            val early = anim.step(nowNanos = 1_200_000_000L, rawVoiceLevel = 0.4f)
            assertTrue("Alpha should fade in quickly", early.alpha > 0.8f)

            val settled = anim.step(nowNanos = 2_500_000_000L, rawVoiceLevel = 0.5f)
            assertTrue("Whole ring should be active after intro for $style", settled.wholeRing > 0.9f)
            assertFalse(anim.isDismissedAndDone(2_500_000_000L))

            anim.dismiss(nowNanos = 3_000_000_000L)
            val exiting = anim.step(nowNanos = 3_210_000_000L, rawVoiceLevel = 0.2f)
            assertTrue("Exit progress should advance", exiting.exitProgress > 0.2f)
            assertTrue("Should complete after EXIT_DURATION_SEC", anim.isDismissedAndDone(3_500_000_000L))
        }
    }
}

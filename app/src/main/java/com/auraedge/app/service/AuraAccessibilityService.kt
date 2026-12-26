package com.auraedge.app.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.hardware.input.InputManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.auraedge.app.audio.ChimePlayer
import com.auraedge.app.model.EdgeConfig
import com.auraedge.app.model.PrefsRepository
import com.auraedge.app.render.AuraGlowSurface
import com.auraedge.app.whitebar.HomeBarView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Core AccessibilityService managing:
 * 1) Full-screen GPU edge glow overlay with 100% guaranteed touch passthrough.
 * 2) Voice assistant window detection & hardware power/assist key origin tracking.
 * 3) Optional floating Apple-style Home Bar overlay with system gestures.
 */
class AuraAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var prefs: PrefsRepository
    private var windowManager: WindowManager? = null

    private var glowOverlay: AuraGlowSurface? = null
    private var homeBarView: HomeBarView? = null

    private var activeTrigger = TRIGGER_NONE
    private var lastPowerKeyAt = 0L
    private var lastAssistantSignalAt = 0L
    private var voiceMissingChecks = 0
    private var whiteBarGraceUntil = 0L

    private var currentForegroundPkg: String? = null
    private val recentAppHistory = ArrayList<String>()
    private var homePackage: String? = null
    private var receiverRegistered = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    forceRemoveGlow()
                }
                Intent.ACTION_SCREEN_ON -> {
                    handler.postDelayed({
                        val cfg = prefs.currentEdgeConfig()
                        if (cfg.enabled) {
                            val pkg = findActiveAssistantWindow(cfg)
                            if (pkg != null) onAssistantDetected(cfg)
                        }
                    }, 180L)
                }
            }
        }
    }

    private val voiceWatchRunnable = object : Runnable {
        override fun run() {
            if (glowOverlay == null || !isAssistantTrigger(activeTrigger)) return
            val cfg = prefs.currentEdgeConfig()
            val now = System.currentTimeMillis()
            val found = findActiveAssistantWindow(cfg)
            if (found != null) {
                lastAssistantSignalAt = now
                voiceMissingChecks = 0
                handler.postDelayed(this, VOICE_POLL_MS)
                return
            }
            if (activeTrigger == TRIGGER_WHITE_BAR && now < whiteBarGraceUntil) {
                handler.postDelayed(this, VOICE_POLL_MS)
                return
            }
            voiceMissingChecks++
            if (voiceMissingChecks >= 3) {
                glowOverlay?.dismiss()
            } else {
                handler.postDelayed(this, VOICE_POLL_MS)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        prefs = PrefsRepository.get(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        homePackage = resolveHomePackage()
        ChimePlayer.preload(this)
        registerScreenReceiver()
        _isConnected.value = true
        refreshHomeBar()
        Log.i(TAG, "AuraAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()
        if (!pkg.isNullOrBlank()) {
            noteForegroundPackage(pkg)
        }

        val cfg = prefs.currentEdgeConfig()
        if (!cfg.enabled) return

        val assistantPkg = when {
            AssistantRegistry.isAssistantPackage(pkg, cfg) -> pkg
            event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED -> findActiveAssistantWindow(cfg)
            else -> null
        }

        if (assistantPkg != null) {
            onAssistantDetected(cfg)
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (code == KeyEvent.KEYCODE_ASSIST ||
                code == KeyEvent.KEYCODE_VOICE_ASSIST ||
                code == KeyEvent.KEYCODE_POWER
            ) {
                lastPowerKeyAt = System.currentTimeMillis()
            }
        }
        // Never consume hardware keys
        return false
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshHomeBar()
        // Update overlay dimensions if active during rotation
        val overlay = glowOverlay ?: return
        val wm = windowManager ?: return
        try {
            val lp = buildTouchThroughLayoutParams(prefs.currentEdgeConfig())
            overlay.setWindowAlphaCompensation(lp.alpha)
            wm.updateViewLayout(overlay, lp)
        } catch (_: Throwable) {
        }
    }

    override fun onInterrupt() {
        forceRemoveGlow()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    private fun teardown() {
        handler.removeCallbacksAndMessages(null)
        forceRemoveGlow()
        removeHomeBar()
        if (receiverRegistered) {
            try {
                unregisterReceiver(screenReceiver)
            } catch (_: Throwable) {
            }
            receiverRegistered = false
        }
        _isConnected.value = false
        if (instance === this) {
            instance = null
        }
    }

    private fun registerScreenReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenReceiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(screenReceiver, filter)
            }
            receiverRegistered = true
        } catch (_: Throwable) {
        }
    }

    private fun onAssistantDetected(cfg: EdgeConfig) {
        val now = System.currentTimeMillis()
        lastAssistantSignalAt = now
        voiceMissingChecks = 0

        val triggeredByPower = (now - lastPowerKeyAt) <= POWER_GESTURE_WINDOW_MS
        val trig = if (triggeredByPower) TRIGGER_POWER else TRIGGER_VOICE

        if (glowOverlay != null && isAssistantTrigger(activeTrigger)) {
            glowOverlay?.updateConfig(cfg)
            return
        }
        startGlowOverlay(cfg, trig, autoDismissMs = 0L)
    }

    private fun startGlowOverlay(cfg: EdgeConfig, triggerType: Int, autoDismissMs: Long): Boolean {
        val wm = windowManager ?: return false
        handler.removeCallbacks(voiceWatchRunnable)
        forceRemoveGlow()

        val lp = buildTouchThroughLayoutParams(cfg)
        val overlay = AuraGlowSurface(
            context = this,
            initialConfig = cfg,
            preview = false,
            allowMicrophone = true
        ).apply {
            setForceBottom(triggerType == TRIGGER_WHITE_BAR)
            setVoiceTrigger(triggerType == TRIGGER_VOICE)
            setWindowAlphaCompensation(lp.alpha)
            setListener(object : AuraGlowSurface.Listener {
                override fun onFinished() {
                    handler.post { forceRemoveGlow() }
                }
            })
        }

        return try {
            wm.addView(overlay, lp)
            glowOverlay = overlay
            activeTrigger = triggerType
            _isOverlayActive.value = true
            overlay.start(autoDismissMs)
            ChimePlayer.play(this, cfg)

            if (isAssistantTrigger(triggerType)) {
                handler.postDelayed(voiceWatchRunnable, VOICE_POLL_MS)
            }
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to add edge glow overlay", t)
            overlay.stopImmediately()
            false
        }
    }

    /**
     * Constructs WindowManager.LayoutParams engineered for 100% click-through on Android 8–16,
     * including Xiaomi HyperOS, OPPO ColorOS, vivo OriginOS, Huawei HarmonyOS, and AOSP Android 12+.
     */
    private fun buildTouchThroughLayoutParams(cfg: EdgeConfig): WindowManager.LayoutParams {
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        )

        // Exact full physical display bounds (covering status bar, cutout, and navigation bar)
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager?.defaultDisplay?.getRealMetrics(dm)
        if (dm.widthPixels > 0 && dm.heightPixels > 0) {
            lp.width = dm.widthPixels
            lp.height = dm.heightPixels
        }

        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = 0
        lp.y = 0

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            lp.fitInsetsTypes = 0
        }

        // CRITICAL FIX for Android 12+ Untrusted Touch Protection:
        // Android drops touches passing through overlays whose window alpha exceeds
        // InputManager.maximumObscuringOpacityForTouch (typically 0.8f).
        // Keeping lp.alpha strictly below that limit guarantees 100% click-through,
        // while our shader applies luminance compensation so brightness stays vibrant.
        if (cfg.touchPassthroughSafe && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val im = getSystemService(InputManager::class.java)
            val maxAllowed = im?.maximumObscuringOpacityForTouch ?: 0.8f
            lp.alpha = (maxAllowed - 0.01f).coerceIn(0.50f, 0.79f)
        } else {
            lp.alpha = 1.0f
        }

        return lp
    }

    private fun forceRemoveGlow() {
        handler.removeCallbacks(voiceWatchRunnable)
        val overlay = glowOverlay
        glowOverlay = null
        activeTrigger = TRIGGER_NONE
        _isOverlayActive.value = false
        if (overlay != null) {
            overlay.stopImmediately()
            try {
                windowManager?.removeViewImmediate(overlay)
            } catch (_: Throwable) {
                try {
                    windowManager?.removeView(overlay)
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun refreshGlowConfig() {
        val cfg = prefs.currentEdgeConfig()
        glowOverlay?.let { overlay ->
            overlay.updateConfig(cfg)
            val wm = windowManager ?: return
            try {
                val lp = buildTouchThroughLayoutParams(cfg)
                overlay.setWindowAlphaCompensation(lp.alpha)
                wm.updateViewLayout(overlay, lp)
            } catch (_: Throwable) {
            }
        }
    }

    fun refreshHomeBar() {
        val cfg = prefs.currentWhiteBarConfig()
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (!cfg.enabled || (cfg.hideLandscape && isLandscape)) {
            removeHomeBar()
            return
        }

        val wm = windowManager ?: return
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay?.getRealMetrics(dm)
        val screenW = dm.widthPixels.coerceAtLeast(360)

        val existing = homeBarView
        if (existing != null) {
            existing.updateConfig(cfg, screenW)
            try {
                wm.updateViewLayout(existing, buildHomeBarLayoutParams(existing))
            } catch (_: Throwable) {
            }
            return
        }

        val bar = HomeBarView(this).apply {
            updateConfig(cfg, screenW)
            setListener(object : HomeBarView.Listener {
                override fun onSwipeHome() {
                    performGlobalAction(GLOBAL_ACTION_HOME)
                }

                override fun onSwipeRecents() {
                    performGlobalAction(GLOBAL_ACTION_RECENTS)
                }

                override fun onSwipeSwitchApp(next: Boolean) {
                    switchRecentApp(next)
                }

                override fun onLongPressTrigger() {
                    onHomeBarLongPress()
                }
            })
        }

        try {
            wm.addView(bar, buildHomeBarLayoutParams(bar))
            homeBarView = bar
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to add Home Bar overlay", t)
        }
    }

    private fun buildHomeBarLayoutParams(bar: HomeBarView): WindowManager.LayoutParams {
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

        return WindowManager.LayoutParams(
            bar.desiredWindowWidth(),
            bar.desiredWindowHeight(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = bar.desiredBottomMarginPx()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
            }
        }
    }

    private fun removeHomeBar() {
        val bar = homeBarView ?: return
        homeBarView = null
        try {
            windowManager?.removeViewImmediate(bar)
        } catch (_: Throwable) {
            try {
                windowManager?.removeView(bar)
            } catch (_: Throwable) {
            }
        }
    }

    private fun onHomeBarLongPress() {
        val cfg = prefs.currentEdgeConfig()
        whiteBarGraceUntil = System.currentTimeMillis() + 3500L
        startGlowOverlay(cfg, TRIGGER_WHITE_BAR, autoDismissMs = (cfg.durationSec * 1000L).coerceAtLeast(4000L))
        handler.postDelayed({ launchPreferredAssistant(cfg) }, 140L)
    }

    private fun launchPreferredAssistant(cfg: EdgeConfig) {
        val candidates = buildList {
            if (cfg.preferredAssistantPackage.isNotBlank()) add(cfg.preferredAssistantPackage.trim())
            if (cfg.customAssistantPackage.isNotBlank()) add(cfg.customAssistantPackage.trim())
            addAll(AssistantRegistry.KNOWN_PACKAGES)
        }.distinct()

        for (pkg in candidates) {
            if (tryLaunchPackage(pkg)) return
        }

        // Generic system ASSIST fallback
        try {
            val intent = Intent(Intent.ACTION_ASSIST).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (_: Throwable) {
        }
    }

    private fun tryLaunchPackage(pkg: String): Boolean {
        // Huawei Celia deeplink support
        if (pkg.startsWith("com.huawei.") && pkg.contains("vassistant")) {
            try {
                val uriIntent = Intent(Intent.ACTION_VIEW, Uri.parse("hw://vassistant/recognize")).apply {
                    setPackage(pkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(uriIntent)
                return true
            } catch (_: Throwable) {
            }
        }
        return try {
            val launch = packageManager.getLaunchIntentForPackage(pkg) ?: return false
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launch)
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun findActiveAssistantWindow(cfg: EdgeConfig): String? {
        return try {
            val allWindows = windows ?: return null
            for (win in allWindows) {
                val root = win.root ?: continue
                val pkg = root.packageName?.toString()
                if (AssistantRegistry.isAssistantPackage(pkg, cfg)) {
                    return pkg
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    private fun noteForegroundPackage(pkg: String) {
        if (pkg == packageName || pkg == "com.android.systemui" || pkg == homePackage || pkg.contains("inputmethod")) {
            return
        }
        currentForegroundPkg = pkg
        recentAppHistory.remove(pkg)
        recentAppHistory.add(0, pkg)
        while (recentAppHistory.size > 8) {
            recentAppHistory.removeAt(recentAppHistory.lastIndex)
        }
    }

    private fun switchRecentApp(next: Boolean) {
        if (recentAppHistory.size < 2) {
            performGlobalAction(GLOBAL_ACTION_RECENTS)
            return
        }
        val target = if (next) recentAppHistory[1] else recentAppHistory.last()
        try {
            val intent = packageManager.getLaunchIntentForPackage(target)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                startActivity(intent)
            }
        } catch (_: Throwable) {
            performGlobalAction(GLOBAL_ACTION_RECENTS)
        }
    }

    private fun resolveHomePackage(): String? {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
        } catch (_: Throwable) {
            null
        }
    }

    private fun isAssistantTrigger(trig: Int): Boolean =
        trig == TRIGGER_VOICE || trig == TRIGGER_POWER || trig == TRIGGER_WHITE_BAR

    companion object {
        private const val TAG = "AuraAccessibility"
        private const val TRIGGER_NONE = 0
        private const val TRIGGER_MANUAL = 1
        private const val TRIGGER_VOICE = 2
        private const val TRIGGER_POWER = 3
        private const val TRIGGER_WHITE_BAR = 4

        private const val POWER_GESTURE_WINDOW_MS = 2200L
        private const val VOICE_POLL_MS = 350L

        @Volatile
        private var instance: AuraAccessibilityService? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _isOverlayActive = MutableStateFlow(false)
        val isOverlayActive: StateFlow<Boolean> = _isOverlayActive.asStateFlow()

        fun isEnabledInSystemSettings(context: Context): Boolean {
            return try {
                val enabled = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ) ?: return false
                val target = "${context.packageName}/${AuraAccessibilityService::class.java.name}"
                val shortTarget = "${context.packageName}/.service.AuraAccessibilityService"
                enabled.split(':').any {
                    it.equals(target, ignoreCase = true) || it.equals(shortTarget, ignoreCase = true)
                }
            } catch (_: Throwable) {
                false
            }
        }

        fun showManualDemo(context: Context): Boolean {
            val svc = instance ?: return false
            val cfg = PrefsRepository.get(context).currentEdgeConfig()
            val durationMs = cfg.durationSec.coerceIn(2, 30) * 1000L
            return svc.startGlowOverlay(cfg, TRIGGER_MANUAL, durationMs)
        }

        fun dismissActiveOverlay() {
            instance?.glowOverlay?.dismiss()
        }

        fun notifyConfigChanged() {
            instance?.let { svc ->
                svc.handler.post {
                    svc.refreshGlowConfig()
                    svc.refreshHomeBar()
                }
            }
        }
    }
}

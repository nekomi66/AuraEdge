package com.auraedge.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.auraedge.app.audio.ChimePlayer
import com.auraedge.app.model.ChimePreset
import com.auraedge.app.model.PrefsRepository
import com.auraedge.app.service.AssistantRegistry
import com.auraedge.app.service.AuraAccessibilityService
import com.auraedge.app.ui.screens.GlowScreen
import com.auraedge.app.ui.screens.HomeBarScreen
import com.auraedge.app.ui.screens.SettingsScreen
import com.auraedge.app.ui.theme.AuraEdgeTheme
import com.auraedge.app.util.SystemIntents
import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var prefs: PrefsRepository

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        prefs.updateEdge { it.copy(useMicrophone = granted) }
        AuraAccessibilityService.notifyConfigChanged()
        val msg = if (granted) R.string.toast_mic_granted else R.string.toast_mic_denied
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private val audioPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val imported = ChimePlayer.importCustomAudio(this, uri)
        if (imported != null) {
            prefs.updateEdge {
                it.copy(
                    chimePreset = ChimePreset.CUSTOM,
                    customSoundName = imported
                )
            }
            ChimePlayer.previewPreset(this, ChimePreset.CUSTOM)
            Toast.makeText(
                this,
                getString(R.string.toast_custom_sound_saved, imported),
                Toast.LENGTH_SHORT
            ).show()
        } else {
            Toast.makeText(this, R.string.toast_custom_sound_failed, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        prefs = PrefsRepository.get(this)
        ChimePlayer.preload(this)

        setContent {
            AuraEdgeApp(
                prefs = prefs,
                onRequestMicToggle = ::handleMicToggle,
                onPickCustomAudio = {
                    try {
                        audioPickerLauncher.launch(arrayOf("audio/*"))
                    } catch (_: Throwable) {
                        Toast.makeText(this, R.string.toast_custom_sound_failed, Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }
    }

    private fun handleMicToggle(enable: Boolean) {
        if (!enable) {
            prefs.updateEdge { it.copy(useMicrophone = false) }
            AuraAccessibilityService.notifyConfigChanged()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            prefs.updateEdge { it.copy(useMicrophone = true) }
            AuraAccessibilityService.notifyConfigChanged()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuraEdgeApp(
    prefs: PrefsRepository,
    onRequestMicToggle: (Boolean) -> Unit,
    onPickCustomAudio: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val edgeConfig by prefs.edgeConfig.collectAsState()
    val whiteBarConfig by prefs.whiteBarConfig.collectAsState()
    val uiConfig by prefs.uiConfig.collectAsState()
    val isServiceConnected by AuraAccessibilityService.isConnected.collectAsState()
    val isOverlayActive by AuraAccessibilityService.isOverlayActive.collectAsState()

    var isEnabledInSettings by remember {
        mutableStateOf(AuraAccessibilityService.isEnabledInSystemSettings(context))
    }
    var isBatteryIgnored by remember {
        mutableStateOf(SystemIntents.isBatteryOptimizationIgnored(context))
    }
    val installedAssistants = remember {
        AssistantRegistry.findInstalledAssistants(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isEnabledInSettings = AuraAccessibilityService.isEnabledInSystemSettings(context)
                isBatteryIgnored = SystemIntents.isBatteryOptimizationIgnored(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isChinese = remember {
        Locale.getDefault().language.startsWith("zh", ignoreCase = true)
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    AuraEdgeTheme(
        themeMode = uiConfig.themeMode,
        dynamicColor = uiConfig.dynamicColor
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = when (selectedTab) {
                                0 -> "AuraEdge"
                                1 -> stringResource(R.string.nav_homebar)
                                else -> stringResource(R.string.nav_settings)
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.92f)
                    )
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_glow)) }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Rounded.DragHandle, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_homebar)) }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_settings)) }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Crossfade(targetState = selectedTab, label = "tabCrossfade") { tab ->
                    when (tab) {
                        0 -> GlowScreen(
                            config = edgeConfig,
                            isServiceConnected = isServiceConnected,
                            isServiceEnabledInSettings = isEnabledInSettings,
                            isOverlayActive = isOverlayActive,
                            isChinese = isChinese,
                            onUpdateConfig = { transform ->
                                prefs.updateEdge(transform)
                                AuraAccessibilityService.notifyConfigChanged()
                            },
                            onRequestMicToggle = onRequestMicToggle,
                            onOpenAccessibility = { SystemIntents.openAccessibilitySettings(context) },
                            onTriggerDemo = {
                                if (AuraAccessibilityService.showManualDemo(context)) {
                                    Toast.makeText(
                                        context,
                                        R.string.toast_demo_started,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    Toast.makeText(
                                        context,
                                        R.string.toast_enable_accessibility,
                                        Toast.LENGTH_LONG
                                    ).show()
                                    SystemIntents.openAccessibilitySettings(context)
                                }
                            },
                            onDismissOverlay = { AuraAccessibilityService.dismissActiveOverlay() }
                        )

                        1 -> HomeBarScreen(
                            config = whiteBarConfig,
                            onUpdate = { transform ->
                                prefs.updateWhiteBar(transform)
                                AuraAccessibilityService.notifyConfigChanged()
                            }
                        )

                        else -> SettingsScreen(
                            edgeConfig = edgeConfig,
                            uiConfig = uiConfig,
                            isServiceConnected = isServiceConnected,
                            isServiceEnabledInSettings = isEnabledInSettings,
                            isBatteryIgnored = isBatteryIgnored,
                            installedAssistants = installedAssistants,
                            isChinese = isChinese,
                            onUpdateEdge = { transform ->
                                prefs.updateEdge(transform)
                                AuraAccessibilityService.notifyConfigChanged()
                            },
                            onUpdateUi = { transform -> prefs.updateUi(transform) },
                            onOpenAccessibility = { SystemIntents.openAccessibilitySettings(context) },
                            onOpenBattery = { SystemIntents.openBatteryOptimizationSettings(context) },
                            onOpenAutoStart = { SystemIntents.openOemAutoStartSettings(context) },
                            onPreviewChime = { preset -> ChimePlayer.previewPreset(context, preset) },
                            onPickCustomAudio = onPickCustomAudio,
                            onResetAll = {
                                prefs.resetAll()
                                AuraAccessibilityService.notifyConfigChanged()
                                Toast.makeText(
                                    context,
                                    R.string.toast_reset_done,
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }
                }
            }
        }
    }
}

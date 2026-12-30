package com.clockapp

import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.clockapp.audio.PlaybackState
import com.clockapp.domain.hijri.OccasionTone
import com.clockapp.domain.model.ThemePaletteId
import com.clockapp.ui.dashboard.ClockDashboardController
import com.clockapp.ui.dashboard.ClockDashboardScreen
import com.clockapp.ui.dashboard.DashboardActions
import com.clockapp.ui.dashboard.rememberFadedSkyScene
import com.clockapp.ui.orientation.OrientationContainer
import com.clockapp.ui.settings.OnboardingWizardScreen
import com.clockapp.ui.settings.SettingsScreen
import com.clockapp.ui.theme.ClockAppTheme
import com.clockapp.ui.theme.ClockPalettes
import com.clockapp.ui.theme.withOccasionTone

class MainActivity : ComponentActivity() {

    private var lastBackPressedMs: Long = 0L
    private lateinit var dashboardController: ClockDashboardController

    private var dockVisibleState = mutableStateOf(false)
    private var readerVisibleState = mutableStateOf(false)
    private var settingsOpenState = mutableStateOf(false)

    override fun onStart() {
        super.onStart()
        (application as ClockApp).container.isForegroundActivityVisible = true
    }

    override fun onStop() {
        (application as ClockApp).container.isForegroundActivityVisible = false
        super.onStop()
    }

    override fun onDestroy() {
        if (::dashboardController.isInitialized) {
            dashboardController.dispose()
        }
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val container = (application as ClockApp).container
        dashboardController = ClockDashboardController(applicationContext, container)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    when {
                        settingsOpenState.value -> settingsOpenState.value = false
                        dashboardController.isAdhanActive -> dashboardController.dismissAdhan()
                        readerVisibleState.value -> readerVisibleState.value = false
                        dockVisibleState.value -> dockVisibleState.value = false
                        else -> {
                            val now = System.currentTimeMillis()
                            if (now - lastBackPressedMs <= EXIT_CONFIRM_WINDOW_MS) {
                                finish()
                            } else {
                                lastBackPressedMs = now
                                Toast.makeText(
                                    this@MainActivity,
                                    getString(R.string.exit_confirm_toast),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                }
            }
        )

        setContent {
            val uiState by dashboardController.uiState.collectAsState()
            val settings = uiState.settings
            val activeTone = uiState.liturgicalContext?.activeVisualTone ?: OccasionTone.NEUTRAL
            val skyScene = rememberFadedSkyScene(
                uiState.skyScene
                    .takeIf { settings.paletteId == ThemePaletteId.DYNAMIC_SKY }
                    ?.withOccasionTone(activeTone, settings.occasionTintEnabled)
            )
            val effectivePalette = skyScene?.palette ?: ClockPalettes.resolve(
                paletteId = settings.paletteId,
                occasionTone = activeTone,
                occasionTintEnabled = settings.occasionTintEnabled
            )

            // Automatically close Du'a Text Reader whenever playback leaves active Du'a state
            LaunchedEffect(uiState.playbackState) {
                if (uiState.playbackState !is PlaybackState.Dua) {
                    readerVisibleState.value = false
                }
            }

            val dashboardActions = remember(dashboardController) {
                DashboardActions(
                    onShowDock = { dockVisibleState.value = true },
                    onHideDock = { dockVisibleState.value = false },
                    onOpenReader = { readerVisibleState.value = true },
                    onCloseReader = { readerVisibleState.value = false },
                    onOpenSettings = {
                        dashboardController.refreshCacheUsage()
                        settingsOpenState.value = true
                    },
                    onToggleScreenLayout = dashboardController::toggleScreenLayout,
                    onCycleOrientation = dashboardController::cycleOrientation,
                    onToggleNumeralScript = dashboardController::toggleNumeralScript,
                    onHijriMinus = { dashboardController.adjustHijriOffset(-1) },
                    onHijriPlus = { dashboardController.adjustHijriOffset(1) },
                    onToggleDuaPlay = dashboardController::togglePlayOrStartDua,
                    onSkipDua = dashboardController::skipDua,
                    onToggleMute = dashboardController::toggleMute,
                    onDismissAdhan = dashboardController::dismissAdhan
                )
            }

            ClockAppTheme(palette = effectivePalette) {
                OrientationContainer(orientation = settings.displayOrientation) {
                    when {
                        !uiState.settingsLoaded -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(effectivePalette.background)
                            )
                        }

                        !settings.onboardingCompleted -> {
                            OnboardingWizardScreen(
                                settings = settings,
                                onUpdateSettings = dashboardController::updateSettings,
                                onFinish = {
                                    settingsOpenState.value = false
                                    dockVisibleState.value = false
                                }
                            )
                        }

                        settingsOpenState.value -> {
                            SettingsScreen(
                                uiState = uiState,
                                canScheduleExactAlarms = { dashboardController.canScheduleExactAlarms },
                                onUpdateSettings = dashboardController::updateSettings,
                                onSaveAndRefreshCatalog = dashboardController::saveAndRefreshStreamCatalog,
                                onClearCatalog = dashboardController::resetStreamCatalogUrl,
                                onClearAudioCache = dashboardController::clearAudioCache,
                                onTestAdhan = {
                                    settingsOpenState.value = false
                                    dashboardController.triggerTestAdhan()
                                },
                                onPreviewAdhan = { milestone ->
                                    settingsOpenState.value = false
                                    dashboardController.triggerTestAdhan(milestone)
                                },
                                availableRecitersFor = dashboardController::availableRecitersFor,
                                onPreviewDua = { duaId ->
                                    settingsOpenState.value = false
                                    dashboardController.previewDua(duaId)
                                },
                                onPreviewNightDimming = {
                                    settingsOpenState.value = false
                                    dashboardController.previewNightDimming()
                                },
                                onPreviewDaySky = {
                                    settingsOpenState.value = false
                                    dashboardController.previewDaySky()
                                },
                                onRerunOnboarding = {
                                    settingsOpenState.value = false
                                    dashboardController.updateSettings { it.copy(onboardingCompleted = false) }
                                },
                                onClose = { settingsOpenState.value = false }
                            )
                        }

                        else -> {
                            ClockDashboardScreen(
                                uiState = uiState,
                                skyScene = skyScene,
                                dockVisible = dockVisibleState.value,
                                readerVisible = readerVisibleState.value,
                                actions = dashboardActions
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val EXIT_CONFIRM_WINDOW_MS = 2_000L
    }
}

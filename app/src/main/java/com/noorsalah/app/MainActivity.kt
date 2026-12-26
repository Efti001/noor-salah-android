package com.noorsalah.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noorsalah.app.sensors.LocationHelper
import com.noorsalah.app.ui.AccountSyncSheet
import com.noorsalah.app.ui.AdhanSoundSheet
import com.noorsalah.app.ui.LocationPickerSheet
import com.noorsalah.app.ui.QiblaScreen
import com.noorsalah.app.ui.SalahViewModel
import com.noorsalah.app.ui.TodayScreen
import com.noorsalah.app.ui.TrackerScreen
import com.noorsalah.app.ui.theme.NoorSalahTheme
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NoorSalahTheme {
                NoorSalahApp()
            }
        }
    }
}

@Composable
private fun NoorSalahApp(viewModel: SalahViewModel = viewModel()) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    var currentTab by remember { mutableIntStateOf(0) }
    var showLocationSheet by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showAdhanSoundSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val locationGranted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (locationGranted && state.settings.useAutoGps) {
            viewModel.refreshLocationFromGps(showFailureBanner = false)
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackupToUri(uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBackupFromUri(uri)
        }
    }

    LaunchedEffect(Unit) {
        if (LocationHelper.hasLocationPermission(context)) {
            if (state.settings.useAutoGps) {
                viewModel.refreshLocationFromGps(showFailureBanner = false)
            }
        }
        val perms = mutableListOf(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    LaunchedEffect(state.statusBannerMessage) {
        val msg = state.statusBannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.dismissBanner()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentTab == 0,
                    onClick = { currentTab = 0 },
                    icon = { Icon(Icons.Outlined.WbSunny, contentDescription = "Today") },
                    label = { Text("Today") }
                )
                NavigationBarItem(
                    selected = currentTab == 1,
                    onClick = { currentTab = 1 },
                    icon = { Icon(Icons.Outlined.Explore, contentDescription = "Qibla") },
                    label = { Text("Qibla") }
                )
                NavigationBarItem(
                    selected = currentTab == 2,
                    onClick = { currentTab = 2 },
                    icon = { Icon(Icons.Outlined.BarChart, contentDescription = "Tracker") },
                    label = { Text("Tracker") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (currentTab) {
                0 -> TodayScreen(
                    state = state,
                    onCyclePrayer = { prayer -> viewModel.cyclePrayerStatus(state.today, prayer) },
                    onToggleAdhan = viewModel::toggleAdhan,
                    onOpenLocationPicker = { showLocationSheet = true },
                    onOpenAccountSync = { showAccountSheet = true },
                    onOpenAdhanPicker = { showAdhanSoundSheet = true },
                    onTestAdhan = viewModel::sendTestAdhanNotification,
                    onNextDua = viewModel::nextDua,
                    onSelectMethod = viewModel::updateCalculationMethod,
                    onSelectAsrSchool = viewModel::updateAsrSchool,
                    onToggleWeeklyDigest = viewModel::toggleWeeklyDigest
                )
                1 -> QiblaScreen(
                    state = state,
                    onOpenLocationPicker = { showLocationSheet = true }
                )
                2 -> TrackerScreen(
                    state = state,
                    onCycleCell = viewModel::cyclePrayerStatus,
                    onPrevMonth = viewModel::prevMonth,
                    onNextMonth = viewModel::nextMonth,
                    onSendWeeklyAlertNow = viewModel::sendWeeklyReflectionNow
                )
            }
        }
    }

    if (showLocationSheet) {
        LocationPickerSheet(
            state = state,
            onDismiss = { showLocationSheet = false },
            onUseGps = {
                if (LocationHelper.hasLocationPermission(context)) {
                    viewModel.refreshLocationFromGps(showFailureBanner = true)
                } else {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        )
                    )
                }
            },
            onToggleAutoGps = viewModel::setUseAutoGps,
            onSelectCity = viewModel::selectCityPreset,
            onSearchLocation = viewModel::searchAndSelectLocation
        )
    }

    if (showAccountSheet) {
        AccountSyncSheet(
            state = state,
            onDismiss = { showAccountSheet = false },
            onSignInWithGoogle = { viewModel.signInWithGoogle(context) },
            onSyncNow = viewModel::syncCloudNow,
            onSignOut = { viewModel.signOutGoogle(context) },
            onExportBackup = {
                exportBackupLauncher.launch("noor-salah-backup-${LocalDate.now()}.json")
            },
            onImportBackup = {
                importBackupLauncher.launch(arrayOf("application/json", "*/*"))
            }
        )
    }

    if (showAdhanSoundSheet) {
        AdhanSoundSheet(
            selectedSound = state.settings.adhanSound,
            onSelectSound = viewModel::updateAdhanSound,
            onDismiss = { showAdhanSoundSheet = false }
        )
    }
}

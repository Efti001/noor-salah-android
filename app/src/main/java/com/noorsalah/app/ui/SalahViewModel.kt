package com.noorsalah.app.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noorsalah.app.data.AdhanSound
import com.noorsalah.app.data.AsrSchool
import com.noorsalah.app.data.CalculationMethod
import com.noorsalah.app.data.CityPreset
import com.noorsalah.app.data.DailyPrayerTimes
import com.noorsalah.app.data.DuaItem
import com.noorsalah.app.data.DuaRepository
import com.noorsalah.app.data.PrayerName
import com.noorsalah.app.data.PrayerStatus
import com.noorsalah.app.data.SalahRepository
import com.noorsalah.app.data.SyncAccountState
import com.noorsalah.app.data.UserSettings
import com.noorsalah.app.data.WeeklyReflection
import com.noorsalah.app.engine.PrayerTimeCalculator
import com.noorsalah.app.engine.QiblaCalculator
import com.noorsalah.app.engine.WeeklyReflectionEngine
import com.noorsalah.app.notifications.AdhanPlayerService
import com.noorsalah.app.notifications.AdhanScheduler
import com.noorsalah.app.notifications.NotificationHelper
import com.noorsalah.app.notifications.WeeklyReflectionScheduler
import com.noorsalah.app.sensors.LocationHelper
import com.noorsalah.app.sync.CloudSyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

data class SalahUiState(
    val settings: UserSettings = UserSettings(),
    val today: LocalDate = LocalDate.now(),
    val currentTime: LocalTime = LocalTime.now(),
    val todayTimes: DailyPrayerTimes = PrayerTimeCalculator.calculate(LocalDate.now(), 40.7128, -74.0060),
    val nextPrayer: PrayerName = PrayerName.FAJR,
    val nextPrayerTime: LocalTime = LocalTime.of(5, 30),
    val countdownText: String = "",
    val todayStatuses: Map<PrayerName, PrayerStatus> = emptyMap(),
    val weekDates: List<LocalDate> = emptyList(),
    val weekLogs: Map<LocalDate, Map<PrayerName, PrayerStatus>> = emptyMap(),
    val weeklyReflection: WeeklyReflection = WeeklyReflection(0, 0, 0, 0, 0, "", "", null, null),
    val selectedMonth: YearMonth = YearMonth.now(),
    val monthLogs: Map<LocalDate, Map<PrayerName, PrayerStatus>> = emptyMap(),
    val monthlyPrayerPercentages: Map<PrayerName, Int> = emptyMap(),
    val monthlyOverallPercent: Int = 0,
    val qiblaBearingDeg: Double = 58.0,
    val qiblaDistanceKm: Int = 10300,
    val duaIndex: Int = 0,
    val currentDua: DuaItem = DuaRepository.duaForDate(),
    val isUpdatingLocation: Boolean = false,
    val isAdhanPlaying: Boolean = false,
    val accountState: SyncAccountState = SyncAccountState(),
    val statusBannerMessage: String? = null
)

class SalahViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = SalahRepository.getInstance(application)
    private val cloudSync = CloudSyncManager.getInstance(application)
    private val selectedMonth = MutableStateFlow(YearMonth.now())
    private val duaOffset = MutableStateFlow(0)
    private val clockTick = MutableStateFlow(0L)
    private val isUpdatingLocation = MutableStateFlow(false)
    private val bannerMessage = MutableStateFlow<String?>(null)

    private val _uiState = MutableStateFlow(SalahUiState())
    val uiState: StateFlow<SalahUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            while (true) {
                delay(30_000L)
                clockTick.value = clockTick.value + 1
            }
        }

        viewModelScope.launch {
            combine(
                repo.settings,
                repo.logRevision,
                selectedMonth,
                duaOffset,
                clockTick
            ) { settings, _, month, dOffset, _ ->
                buildState(settings, month, dOffset)
            }.combine(isUpdatingLocation) { state, loading ->
                state.copy(isUpdatingLocation = loading)
            }.combine(AdhanPlayerService.isPlaying) { state, playing ->
                state.copy(isAdhanPlaying = playing)
            }.combine(cloudSync.accountState) { state, account ->
                state.copy(accountState = account)
            }.combine(bannerMessage) { state, msg ->
                state.copy(statusBannerMessage = msg)
            }.collect { newState ->
                _uiState.value = newState
            }
        }
    }

    private fun buildState(
        settings: UserSettings,
        month: YearMonth,
        dOffset: Int
    ): SalahUiState {
        val zone = settings.resolvedZoneId()
        val today = LocalDate.now(zone)
        val now = LocalTime.now(zone)

        val todayTimes = PrayerTimeCalculator.calculate(
            date = today,
            latitude = settings.latitude,
            longitude = settings.longitude,
            zoneId = zone,
            method = settings.calculationMethod,
            asrSchool = settings.asrSchool
        )
        val tomorrowTimes = PrayerTimeCalculator.calculate(
            date = today.plusDays(1),
            latitude = settings.latitude,
            longitude = settings.longitude,
            zoneId = zone,
            method = settings.calculationMethod,
            asrSchool = settings.asrSchool
        )

        val upcoming = todayTimes.orderedEntries().firstOrNull { (_, time) -> time.isAfter(now) }
        val nextPrayer = upcoming?.first ?: PrayerName.FAJR
        val nextTime = upcoming?.second ?: tomorrowTimes.fajr
        val targetDateTime = if (upcoming != null) {
            LocalDateTime.of(today, nextTime)
        } else {
            LocalDateTime.of(today.plusDays(1), nextTime)
        }
        val duration = Duration.between(LocalDateTime.of(today, now), targetDateTime).coerceAtLeast(Duration.ZERO)
        val hours = duration.toHours()
        val mins = duration.toMinutes() % 60
        val countdown = if (hours > 0) "in ${hours}h ${mins}m" else "in ${mins}m"

        // Current week Monday..Sunday
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekDates = (0L..6L).map { monday.plusDays(it) }
        val weekLogs = repo.getLogs(weekDates.first(), weekDates.last())

        val todayStatuses = PrayerName.entries.associateWith { prayer ->
            weekLogs[today]?.get(prayer) ?: PrayerStatus.UNLOGGED
        }

        val reflection = WeeklyReflectionEngine.evaluate(
            dates = weekDates,
            logsByDate = weekLogs,
            today = today,
            now = now,
            todayPrayerTimes = todayTimes.orderedEntries().toMap()
        )

        // Monthly stats
        val monthStart = month.atDay(1)
        val monthEnd = month.atEndOfMonth()
        val monthLogs = repo.getLogs(monthStart, monthEnd)
        val lastCountedDay = when {
            month.isAfter(YearMonth.from(today)) -> 0
            month == YearMonth.from(today) -> today.dayOfMonth
            else -> month.lengthOfMonth()
        }

        val perPrayerCounts = PrayerName.entries.associateWith { prayer ->
            if (lastCountedDay == 0) 0
            else {
                var prayed = 0
                for (day in 1..lastCountedDay) {
                    val status = monthLogs[month.atDay(day)]?.get(prayer)
                    if (status == PrayerStatus.ON_TIME || status == PrayerStatus.LATE) {
                        prayed++
                    }
                }
                ((prayed * 100.0) / lastCountedDay).toInt()
            }
        }

        val monthlyOverall = if (perPrayerCounts.isEmpty() || lastCountedDay == 0) {
            0
        } else {
            perPrayerCounts.values.sum() / perPrayerCounts.size
        }

        val baseIndex = Math.floorMod(today.dayOfYear - 1 + dOffset, DuaRepository.allDuas.size)

        return SalahUiState(
            settings = settings,
            today = today,
            currentTime = now,
            todayTimes = todayTimes,
            nextPrayer = nextPrayer,
            nextPrayerTime = nextTime,
            countdownText = countdown,
            todayStatuses = todayStatuses,
            weekDates = weekDates,
            weekLogs = weekLogs,
            weeklyReflection = reflection,
            selectedMonth = month,
            monthLogs = monthLogs,
            monthlyPrayerPercentages = perPrayerCounts,
            monthlyOverallPercent = monthlyOverall,
            qiblaBearingDeg = QiblaCalculator.bearingDegrees(settings.latitude, settings.longitude),
            qiblaDistanceKm = QiblaCalculator.distanceKm(settings.latitude, settings.longitude),
            duaIndex = baseIndex,
            currentDua = DuaRepository.allDuas[baseIndex]
        )
    }

    fun cyclePrayerStatus(date: LocalDate, prayer: PrayerName) {
        val state = _uiState.value
        val zone = state.settings.resolvedZoneId()
        val today = LocalDate.now(zone)
        val now = LocalTime.now(zone)
        val prayerTime = if (date == state.today) {
            state.todayTimes.timeFor(prayer)
        } else {
            PrayerTimeCalculator.calculate(
                date = date,
                latitude = state.settings.latitude,
                longitude = state.settings.longitude,
                zoneId = zone,
                method = state.settings.calculationMethod,
                asrSchool = state.settings.asrSchool
            ).timeFor(prayer)
        }

        if (PrayerTimeCalculator.isFuturePrayer(date, prayerTime, today, now)) {
            val msg = if (date.isAfter(today)) {
                "You can't log prayers for future dates."
            } else {
                val fmt = DateTimeFormatter.ofPattern("h:mm a")
                "${prayer.displayName} hasn't started yet (${prayerTime.format(fmt)})."
            }
            showBanner(msg)
            return
        }

        val current = repo.getLogs(date, date)[date]?.get(prayer) ?: PrayerStatus.UNLOGGED
        repo.setPrayerStatus(date, prayer, current.next())
    }

    fun toggleAdhan(prayer: PrayerName) {
        repo.toggleAdhan(prayer)
        AdhanScheduler.scheduleUpcomingAdhans(getApplication())
    }

    fun updateCalculationMethod(method: CalculationMethod) {
        repo.updateCalculationMethod(method)
        AdhanScheduler.scheduleUpcomingAdhans(getApplication())
    }

    fun updateAsrSchool(school: AsrSchool) {
        repo.updateAsrSchool(school)
        AdhanScheduler.scheduleUpcomingAdhans(getApplication())
    }

    fun updateAdhanSound(sound: AdhanSound) {
        repo.updateAdhanSound(sound)
        showBanner("Adhan sound set to ${sound.displayName}")
    }

    fun toggleWeeklyDigest(enabled: Boolean) {
        repo.setWeeklyDigestEnabled(enabled)
        WeeklyReflectionScheduler.syncSchedule(getApplication())
    }

    fun setUseAutoGps(enabled: Boolean) {
        repo.setUseAutoGps(enabled)
        if (enabled) {
            refreshLocationFromGps(showFailureBanner = false)
        }
    }

    fun refreshLocationFromGps(showFailureBanner: Boolean = true) {
        if (isUpdatingLocation.value) return
        viewModelScope.launch {
            isUpdatingLocation.value = true
            try {
                val ctx = getApplication<Application>()
                val resolved = LocationHelper.fetchCurrentLocation(ctx)
                if (resolved != null) {
                    repo.updateLocation(
                        latitude = resolved.latitude,
                        longitude = resolved.longitude,
                        label = resolved.label,
                        zoneId = resolved.zoneId,
                        useAutoGps = true,
                        recommendedMethod = resolved.recommendedMethod
                    )
                    AdhanScheduler.scheduleUpcomingAdhans(ctx)
                    showBanner("Salah times updated for ${resolved.label}")
                } else if (showFailureBanner) {
                    showBanner("Could not get GPS fix — enable Location or pick a city manually.")
                }
            } finally {
                isUpdatingLocation.value = false
            }
        }
    }

    fun selectCityPreset(city: CityPreset) {
        val ctx = getApplication<Application>()
        repo.updateLocation(
            latitude = city.latitude,
            longitude = city.longitude,
            label = city.label,
            zoneId = city.zoneId,
            useAutoGps = false,
            recommendedMethod = city.recommendedMethod
        )
        AdhanScheduler.scheduleUpcomingAdhans(ctx)
        showBanner("Salah times set to ${city.label}")
    }

    fun searchAndSelectLocation(query: String, onDone: (Boolean) -> Unit = {}) {
        if (query.isBlank() || isUpdatingLocation.value) return
        viewModelScope.launch {
            isUpdatingLocation.value = true
            try {
                val ctx = getApplication<Application>()
                val resolved = LocationHelper.searchLocationByName(ctx, query)
                if (resolved != null) {
                    repo.updateLocation(
                        latitude = resolved.latitude,
                        longitude = resolved.longitude,
                        label = resolved.label,
                        zoneId = resolved.zoneId,
                        useAutoGps = false,
                        recommendedMethod = resolved.recommendedMethod
                    )
                    AdhanScheduler.scheduleUpcomingAdhans(ctx)
                    showBanner("Salah times updated for ${resolved.label}")
                    onDone(true)
                } else {
                    showBanner("Couldn't find \"$query\". Try a nearby city name.")
                    onDone(false)
                }
            } finally {
                isUpdatingLocation.value = false
            }
        }
    }

    fun nextDua() {
        duaOffset.value = duaOffset.value + 1
    }

    fun prevMonth() {
        selectedMonth.value = selectedMonth.value.minusMonths(1)
    }

    fun nextMonth() {
        selectedMonth.value = selectedMonth.value.plusMonths(1)
    }

    fun sendTestAdhanNotification() {
        val ctx = getApplication<Application>()
        if (AdhanPlayerService.isPlaying.value) {
            AdhanPlayerService.stop(ctx)
            showBanner("Stopped Adhan playback")
            return
        }
        val state = _uiState.value
        NotificationHelper.createChannels(ctx)
        if (!NotificationHelper.hasNotificationPermission(ctx)) {
            showBanner("Please allow notifications in Android settings to hear Adhan alerts.")
            return
        }
        NotificationHelper.triggerAdhanAlert(
            context = ctx,
            prayer = state.nextPrayer,
            prayerTime = state.nextPrayerTime,
            date = state.today,
            sound = state.settings.adhanSound
        )
        val label = if (state.settings.adhanSound.hasFullAdhanAudio) {
            "Playing ${state.settings.adhanSound.displayName}"
        } else {
            "Sent ${state.settings.adhanSound.displayName.lowercase()} for ${state.nextPrayer.displayName}"
        }
        showBanner(label)
    }

    fun stopAdhanPlayback() {
        AdhanPlayerService.stop(getApplication())
    }

    fun sendWeeklyReflectionNow() {
        val ctx = getApplication<Application>()
        NotificationHelper.createChannels(ctx)
        if (!NotificationHelper.hasNotificationPermission(ctx)) {
            showBanner("Please allow notifications in Android settings to view weekly summaries.")
            return
        }
        NotificationHelper.showWeeklyReflectionNotification(ctx, _uiState.value.weeklyReflection)
        showBanner("Sent weekly reflection notification")
    }

    fun signInWithGoogle(activityContext: Context) {
        viewModelScope.launch {
            val result = cloudSync.signInWithGoogle(activityContext)
            result.onSuccess { msg -> showBanner(msg) }
                .onFailure { err ->
                    val msg = err.localizedMessage
                    if (!msg.isNullOrBlank()) showBanner(msg)
                }
        }
    }

    fun syncCloudNow() {
        viewModelScope.launch {
            val result = cloudSync.syncNow()
            result.onSuccess { msg -> showBanner(msg) }
                .onFailure { err -> showBanner(err.localizedMessage ?: "Sync failed.") }
        }
    }

    fun signOutGoogle(activityContext: Context) {
        viewModelScope.launch {
            cloudSync.signOut(activityContext)
            showBanner("Signed out. Local Salah logs remain safely on this device.")
        }
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = repo.exportBackupJson()
                    ctx.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open file for writing.")
                }
            }
            result.onSuccess { showBanner("Exported Noor Salah backup successfully.") }
                .onFailure { showBanner("Backup export failed: ${it.localizedMessage}") }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = ctx.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.bufferedReader(Charsets.UTF_8).readText()
                    } ?: error("Could not read selected backup file.")
                    repo.importBackupJson(raw)
                }
            }
            result.onSuccess { mergedCount ->
                AdhanScheduler.scheduleUpcomingAdhans(ctx)
                WeeklyReflectionScheduler.syncSchedule(ctx)
                if (cloudSync.accountState.value.isSignedIn) {
                    cloudSync.syncNow()
                }
                showBanner("Imported backup ($mergedCount Salah records merged).")
            }.onFailure {
                showBanner("Backup import failed: ${it.localizedMessage}")
            }
        }
    }

    fun dismissBanner() {
        bannerMessage.value = null
    }

    private fun showBanner(message: String) {
        bannerMessage.value = message
    }
}

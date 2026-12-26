package com.noorsalah.app.sync

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.noorsalah.app.data.AdhanSound
import com.noorsalah.app.data.AsrSchool
import com.noorsalah.app.data.CalculationMethod
import com.noorsalah.app.data.PrayerLogRecord
import com.noorsalah.app.data.PrayerName
import com.noorsalah.app.data.PrayerStatus
import com.noorsalah.app.data.SalahRepository
import com.noorsalah.app.data.SyncAccountState
import com.noorsalah.app.data.UserSettings
import com.noorsalah.app.notifications.AdhanScheduler
import com.noorsalah.app.notifications.WeeklyReflectionScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/**
 * Handles Google Sign-In (Android Credential Manager + Firebase Auth) and
 * bi-directional, offline-first Cloud Firestore sync across devices.
 *
 * Compiles and degrades gracefully before app/google-services.json is configured.
 */
class CloudSyncManager private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val repo = SalahRepository.getInstance(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var logsListener: ListenerRegistration? = null
    private var settingsListener: ListenerRegistration? = null

    private val _accountState = MutableStateFlow(readInitialState())
    val accountState: StateFlow<SyncAccountState> = _accountState.asStateFlow()

    init {
        repo.onLocalLogWritten = { record ->
            scope.launch { pushSingleLog(record) }
        }
        repo.onLocalSettingsWritten = { settings ->
            scope.launch { pushSettings(settings) }
        }

        if (_accountState.value.isSignedIn) {
            attachRealtimeListeners()
            scope.launch { syncNow() }
        }
    }

    private fun isFirebaseConfigured(): Boolean {
        return runCatching {
            FirebaseApp.getApps(appContext).isNotEmpty() && getWebClientId() != null
        }.getOrDefault(false)
    }

    private fun getWebClientId(): String? {
        val resId = appContext.resources.getIdentifier(
            "default_web_client_id",
            "string",
            appContext.packageName
        )
        if (resId == 0) return null
        return runCatching { appContext.getString(resId) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun readInitialState(): SyncAccountState {
        val configured = isFirebaseConfigured()
        if (!configured) {
            return SyncAccountState(
                isFirebaseConfigured = false,
                lastSyncedAt = repo.getLastSyncedAt()
            )
        }
        val user = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
        return SyncAccountState(
            isFirebaseConfigured = true,
            isSignedIn = user != null,
            uid = user?.uid,
            displayName = user?.displayName,
            email = user?.email,
            lastSyncedAt = repo.getLastSyncedAt()
        )
    }

    /**
     * Starts native Android Google Sign-In and immediately merges/syncs all data.
     * Pass an Activity context so Credential Manager can show the Google account picker.
     */
    suspend fun signInWithGoogle(activityContext: Context): Result<String> {
        val webClientId = getWebClientId()
        if (!isFirebaseConfigured() || webClientId == null) {
            val msg = "Add app/google-services.json from Firebase Console (with Google Sign-In enabled) to activate cloud sync."
            _accountState.value = _accountState.value.copy(errorMessage = msg)
            return Result.failure(IllegalStateException(msg))
        }

        _accountState.value = _accountState.value.copy(isSyncing = true, errorMessage = null)
        return try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(true)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val credentialManager = CredentialManager.create(activityContext)
            val response = credentialManager.getCredential(activityContext, request)
            val credential = response.credential

            if (credential !is CustomCredential ||
                credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                throw IllegalStateException("Unexpected credential type returned by Google Sign-In.")
            }

            val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            val firebaseCred = GoogleAuthProvider.getCredential(googleIdToken, null)
            val authResult = FirebaseAuth.getInstance().signInWithCredential(firebaseCred).await()
            val user = authResult.user ?: throw IllegalStateException("Google Sign-In did not return a user.")

            _accountState.value = SyncAccountState(
                isFirebaseConfigured = true,
                isSignedIn = true,
                uid = user.uid,
                displayName = user.displayName,
                email = user.email,
                isSyncing = true,
                lastSyncedAt = repo.getLastSyncedAt()
            )

            attachRealtimeListeners()
            val summary = syncNow().getOrElse { "Signed in as ${user.email ?: "Google user"}" }
            Result.success(summary)
        } catch (cancelled: GetCredentialCancellationException) {
            _accountState.value = _accountState.value.copy(isSyncing = false)
            Result.failure(cancelled)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Google Sign-In failed."
            _accountState.value = _accountState.value.copy(isSyncing = false, errorMessage = msg)
            Result.failure(e)
        }
    }

    /**
     * Full bi-directional sync between local SQLite/SharedPreferences and Cloud Firestore.
     * Ideal for migrating onto a new phone or reconciling offline logs from multiple devices.
     */
    suspend fun syncNow(): Result<String> {
        if (!isFirebaseConfigured()) {
            return Result.failure(IllegalStateException("Firebase is not configured yet."))
        }
        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
            ?: return Result.failure(IllegalStateException("Sign in with Google first."))

        _accountState.value = _accountState.value.copy(isSyncing = true, errorMessage = null)
        return try {
            val firestore = FirebaseFirestore.getInstance()
            val userDoc = firestore.collection("users").document(uid)

            // 1. Pull remote prayer logs & merge into local SQLite (last-write-wins)
            val remoteLogsSnap = userDoc.collection("prayer_logs").get().await()
            val remoteById = mutableMapOf<String, PrayerLogRecord>()
            for (doc in remoteLogsSnap.documents) {
                parseLogDocument(doc)?.let { remoteById[it.docId] = it }
            }

            val pulledApplied = repo.mergeRemoteRecords(remoteById.values.toList())

            // 2. Push local records that are missing or newer than cloud
            val allLocal = repo.getAllRecords()
            val toUpload = allLocal.filter { local ->
                val remote = remoteById[local.docId]
                remote == null || local.updatedAt > remote.updatedAt
            }

            // Firestore limits WriteBatch to 500 operations; chunk safely at 400
            for (chunk in toUpload.chunked(400)) {
                val batch = firestore.batch()
                for (rec in chunk) {
                    val docRef = userDoc.collection("prayer_logs").document(rec.docId)
                    batch.set(docRef, recordToMap(rec), SetOptions.merge())
                }
                batch.commit().await()
            }

            // 3. Reconcile settings (last-write-wins)
            val settingsRef = userDoc.collection("meta").document("settings")
            val remoteSettingsDoc = settingsRef.get().await()
            val remoteSettings = parseSettingsDocument(remoteSettingsDoc)
            val localSettings = repo.settings.value

            if (remoteSettings != null && remoteSettings.settingsUpdatedAt > localSettings.settingsUpdatedAt) {
                if (repo.applyRemoteSettingsIfNewer(remoteSettings)) {
                    AdhanScheduler.scheduleUpcomingAdhans(appContext)
                    WeeklyReflectionScheduler.syncSchedule(appContext)
                }
            } else if (localSettings.settingsUpdatedAt > 0L &&
                (remoteSettings == null || localSettings.settingsUpdatedAt > remoteSettings.settingsUpdatedAt)
            ) {
                settingsRef.set(settingsToMap(localSettings), SetOptions.merge()).await()
            }

            val now = System.currentTimeMillis()
            repo.setLastSyncedAt(now)
            _accountState.value = _accountState.value.copy(
                isSyncing = false,
                lastSyncedAt = now,
                errorMessage = null
            )

            val summary = "Synced! Pulled $pulledApplied updates, uploaded ${toUpload.size}."
            Result.success(summary)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Cloud sync failed."
            _accountState.value = _accountState.value.copy(isSyncing = false, errorMessage = msg)
            Result.failure(e)
        }
    }

    suspend fun signOut(activityContext: Context) {
        detachRealtimeListeners()
        if (isFirebaseConfigured()) {
            runCatching { FirebaseAuth.getInstance().signOut() }
        }
        runCatching {
            CredentialManager.create(activityContext).clearCredentialState(ClearCredentialStateRequest())
        }
        _accountState.value = SyncAccountState(
            isFirebaseConfigured = isFirebaseConfigured(),
            isSignedIn = false,
            lastSyncedAt = repo.getLastSyncedAt()
        )
    }

    private fun attachRealtimeListeners() {
        detachRealtimeListeners()
        if (!isFirebaseConfigured()) return
        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() ?: return
        val userDoc = FirebaseFirestore.getInstance().collection("users").document(uid)

        logsListener = userDoc.collection("prayer_logs").addSnapshotListener { snapshot, _ ->
            if (snapshot == null) return@addSnapshotListener
            val records = snapshot.documents.mapNotNull { parseLogDocument(it) }
            if (records.isNotEmpty()) {
                repo.mergeRemoteRecords(records)
                val now = System.currentTimeMillis()
                repo.setLastSyncedAt(now)
                _accountState.value = _accountState.value.copy(lastSyncedAt = now)
            }
        }

        settingsListener = userDoc.collection("meta").document("settings")
            .addSnapshotListener { doc, _ ->
                if (doc == null || !doc.exists()) return@addSnapshotListener
                val remote = parseSettingsDocument(doc) ?: return@addSnapshotListener
                if (repo.applyRemoteSettingsIfNewer(remote)) {
                    AdhanScheduler.scheduleUpcomingAdhans(appContext)
                    WeeklyReflectionScheduler.syncSchedule(appContext)
                }
            }
    }

    private fun detachRealtimeListeners() {
        logsListener?.remove()
        logsListener = null
        settingsListener?.remove()
        settingsListener = null
    }

    private suspend fun pushSingleLog(record: PrayerLogRecord) {
        if (!isFirebaseConfigured()) return
        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() ?: return
        runCatching {
            FirebaseFirestore.getInstance()
                .collection("users").document(uid)
                .collection("prayer_logs").document(record.docId)
                .set(recordToMap(record), SetOptions.merge())
                .await()
            val now = System.currentTimeMillis()
            repo.setLastSyncedAt(now)
            _accountState.value = _accountState.value.copy(lastSyncedAt = now)
        }
    }

    private suspend fun pushSettings(settings: UserSettings) {
        if (!isFirebaseConfigured()) return
        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() ?: return
        runCatching {
            FirebaseFirestore.getInstance()
                .collection("users").document(uid)
                .collection("meta").document("settings")
                .set(settingsToMap(settings), SetOptions.merge())
                .await()
        }
    }

    private fun recordToMap(record: PrayerLogRecord): Map<String, Any> = mapOf(
        "date" to record.date.toString(),
        "prayer" to record.prayer.name,
        "status" to record.status.name,
        "updatedAt" to record.updatedAt
    )

    private fun parseLogDocument(doc: DocumentSnapshot): PrayerLogRecord? {
        val date = runCatching { LocalDate.parse(doc.getString("date")) }.getOrNull() ?: return null
        val prayer = PrayerName.fromKey(doc.getString("prayer")) ?: return null
        val status = PrayerStatus.fromKey(doc.getString("status"))
        val updatedAt = doc.getLong("updatedAt") ?: 0L
        return PrayerLogRecord(date, prayer, status, updatedAt)
    }

    private fun settingsToMap(s: UserSettings): Map<String, Any> = mapOf(
        "latitude" to s.latitude,
        "longitude" to s.longitude,
        "locationLabel" to s.locationLabel,
        "timeZoneId" to s.timeZoneId,
        "useAutoGps" to s.useAutoGps,
        "hasResolvedLocation" to s.hasResolvedLocation,
        "calculationMethod" to s.calculationMethod.name,
        "asrSchool" to s.asrSchool.name,
        "adhanSound" to s.adhanSound.name,
        "adhanEnabled" to s.adhanEnabled.mapKeys { it.key.name },
        "weeklyDigestEnabled" to s.weeklyDigestEnabled,
        "weeklyDigestDay" to s.weeklyDigestDay.value,
        "weeklyDigestHour" to s.weeklyDigestHour,
        "settingsUpdatedAt" to s.settingsUpdatedAt
    )

    @Suppress("UNCHECKED_CAST")
    private fun parseSettingsDocument(doc: DocumentSnapshot): UserSettings? {
        if (!doc.exists()) return null
        val updatedAt = doc.getLong("settingsUpdatedAt") ?: return null
        val rawAdhan = doc.get("adhanEnabled") as? Map<String, Boolean>
        val adhanMap = PrayerName.entries.associateWith { p -> rawAdhan?.get(p.name) ?: true }
        val dayVal = (doc.getLong("weeklyDigestDay") ?: DayOfWeek.SUNDAY.value.toLong()).toInt()

        return UserSettings(
            latitude = doc.getDouble("latitude") ?: 40.7128,
            longitude = doc.getDouble("longitude") ?: -74.0060,
            locationLabel = doc.getString("locationLabel") ?: "Set Location",
            timeZoneId = doc.getString("timeZoneId") ?: ZoneId.systemDefault().id,
            useAutoGps = doc.getBoolean("useAutoGps") ?: true,
            hasResolvedLocation = doc.getBoolean("hasResolvedLocation") ?: false,
            calculationMethod = CalculationMethod.fromKey(doc.getString("calculationMethod")),
            asrSchool = AsrSchool.fromKey(doc.getString("asrSchool")),
            adhanSound = AdhanSound.fromKey(doc.getString("adhanSound")),
            adhanEnabled = adhanMap,
            weeklyDigestEnabled = doc.getBoolean("weeklyDigestEnabled") ?: true,
            weeklyDigestDay = runCatching { DayOfWeek.of(dayVal) }.getOrDefault(DayOfWeek.SUNDAY),
            weeklyDigestHour = (doc.getLong("weeklyDigestHour") ?: 19L).toInt(),
            settingsUpdatedAt = updatedAt
        )
    }

    companion object {
        @Volatile
        private var instance: CloudSyncManager? = null

        fun getInstance(context: Context): CloudSyncManager {
            return instance ?: synchronized(this) {
                instance ?: CloudSyncManager(context).also { instance = it }
            }
        }
    }
}

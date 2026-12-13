package com.example.data.notifications

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.remote.HttpClients
import com.example.data.repository.MusicRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

class AppNotificationManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var tokenUploadJob: Job? = null
    @Volatile
    private var activeUploadKey: String? = null
    private var streamJob: Job? = null

    @Volatile
    private var uiForeground: Boolean = false

    @Volatile
    private var playbackServiceActive: Boolean = false

    @Volatile
    private var streamUserId: Int? = null

    @Volatile
    private var streamServerUrl: String = ""

    private val streamClient: OkHttpClient by lazy {
        HttpClients.api(appContext).newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    init {
        ensureChannelCreated()
    }

    fun ensureChannelCreated() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Broadcast updates and direct announcements from Alaktra"
                enableVibration(true)
                enableLights(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun hasPostNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun areNotificationsEnabled(): Boolean {
        if (!hasPostNotificationPermission()) return false
        val compatEnabled = runCatching {
            NotificationManagerCompat.from(appContext).areNotificationsEnabled()
        }.getOrDefault(true)
        if (!compatEnabled) return false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = manager.getNotificationChannel(CHANNEL_ID)
            if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) {
                return false
            }
        }
        return true
    }

    fun canRequestSystemPermission(activity: Activity): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        if (hasPostNotificationPermission()) return false
        return !hasPromptedPermissionBefore() ||
            ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.POST_NOTIFICATIONS
            )
    }

    fun hasPromptedPermissionBefore(): Boolean =
        prefs.getBoolean(KEY_PERMISSION_PROMPTED, false)

    fun markPermissionPrompted() {
        prefs.edit().putBoolean(KEY_PERMISSION_PROMPTED, true).apply()
    }

    fun hasDismissedPermissionDialog(): Boolean =
        prefs.getBoolean(KEY_PERMISSION_DIALOG_DISMISSED, false)

    fun setPermissionDialogDismissed(dismissed: Boolean) {
        prefs.edit().putBoolean(KEY_PERMISSION_DIALOG_DISMISSED, dismissed).apply()
    }

    fun openNotificationSettings(activityContext: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, appContext.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", appContext.packageName, null)
            }
        }
        if (activityContext !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            activityContext.startActivity(intent)
        }.onFailure {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", appContext.packageName, null)
                if (activityContext !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            runCatching { activityContext.startActivity(fallback) }
        }
    }

    fun needsBackgroundWhitelistHint(): Boolean {
        val m = Build.MANUFACTURER.lowercase()
        val b = Build.BRAND.lowercase()
        return listOf(
            "vivo", "iqoo", "xiaomi", "redmi", "poco",
            "oppo", "realme", "oneplus", "huawei", "honor",
            "tecno", "infinix", "itel"
        ).any { oem -> m.contains(oem) || b.contains(oem) }
    }

    fun getBackgroundDeliveryInstructions(): String {
        val m = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        return when {
            m.contains("vivo") || m.contains("iqoo") ->
                "On Vivo / Funtouch OS, swiping an app away stops background push unless allowed:\n\n" +
                    "1. Settings → More settings / Permissions → Autostart → Turn ON for Alaktra.\n" +
                    "2. Settings → Battery → High background power consumption → Allow Alaktra.\n" +
                    "3. Settings → Status bar & notification → Alaktra → Turn ON Floating & Lock screen alerts."
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") ->
                "On Xiaomi / MIUI / HyperOS:\n\n" +
                    "1. App info → Autostart → Turn ON.\n" +
                    "2. App info → Battery saver → Choose No restrictions."
            m.contains("oppo") || m.contains("realme") || m.contains("oneplus") ->
                "On OPPO / Realme / OnePlus:\n\n" +
                    "1. App info → Battery usage → Allow background activity & Auto-launch.\n" +
                    "2. Lock the app in Recents if needed."
            else ->
                "To make sure notifications arrive immediately even when the app is swiped closed:\n\n" +
                    "1. Open App info → Battery → Select Unrestricted / Don't optimize.\n" +
                    "2. Ensure Autostart / Background data are enabled in system settings."
        }
    }

    fun openBackgroundDeliverySettings(activityContext: Context): Boolean {
        val candidates = listOf(
            // Vivo / iQOO Funtouch OS Autostart & Permission Manager screens
            Intent().setComponent(ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity")),
            Intent().setComponent(ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")),
            Intent().setComponent(ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.PurviewTabActivity")),
            Intent().setComponent(ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager")),
            // Xiaomi / MIUI / HyperOS
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            // OPPO / ColorOS / Realme
            Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")),
            Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity")),
            Intent().setComponent(ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity")),
            // Huawei / Honor
            Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"))
        )

        for (intent in candidates) {
            if (activityContext !is Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val launched = runCatching {
                activityContext.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return true
        }

        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", appContext.packageName, null)
            if (activityContext !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return runCatching {
            activityContext.startActivity(fallback)
            true
        }.getOrDefault(false)
    }

    private fun isFirebaseInitialized(): Boolean {
        return try {
            FirebaseApp.getApps(appContext).isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    fun registerDeviceTokenWithServer(userId: Int? = null) {
        if (!isFirebaseInitialized()) {
            Log.w(TAG, "Firebase not initialized (google-services.json missing); skipping FCM token registration")
            return
        }
        try {
            FirebaseMessaging.getInstance().token
                .addOnSuccessListener { token ->
                    if (!token.isNullOrBlank()) {
                        saveAndUploadToken(token = token.trim(), userId = userId, clearUser = false)
                    }
                }
                .addOnFailureListener { e ->
                    Log.w(TAG, "Failed to fetch FCM token: ${e.message}")
                    val cached = prefs.getString(KEY_LAST_FCM_TOKEN, null)
                    if (!cached.isNullOrBlank()) {
                        saveAndUploadToken(token = cached, userId = userId, clearUser = false)
                    }
                }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to query FCM token: ${e.message}")
        }
    }

    fun onFcmTokenRefreshed(token: String) {
        val clean = token.trim()
        if (clean.isEmpty()) return
        val currentUserId = runCatching {
            MusicRepository.getInstance(appContext).authPreferences.getUser()?.id
        }.getOrNull()
        saveAndUploadToken(token = clean, userId = currentUserId, clearUser = false)
    }

    fun onServerUrlChanged(userId: Int?) {
        registerDeviceTokenWithServer(userId)
        refreshRealtimeStream(userId)
    }

    fun clearUserFromDeviceToken() {
        setUiForeground(uiForeground, null)
        val cached = prefs.getString(KEY_LAST_FCM_TOKEN, null)
        if (!cached.isNullOrBlank()) {
            saveAndUploadToken(token = cached, userId = null, clearUser = true)
            return
        }
        if (!isFirebaseInitialized()) return
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                if (!token.isNullOrBlank()) {
                    saveAndUploadToken(token = token.trim(), userId = null, clearUser = true)
                }
            }
        }
    }

    private fun saveAndUploadToken(token: String, userId: Int?, clearUser: Boolean) {
        prefs.edit().putString(KEY_LAST_FCM_TOKEN, token).apply()
        val repository = MusicRepository.getInstance(appContext)
        val serverBase = runCatching { repository.authPreferences.getServerBaseUrl() }.getOrDefault("")
        val uploadKey = "$serverBase|$token|${userId ?: -1}|$clearUser"
        if (activeUploadKey == uploadKey && tokenUploadJob?.isActive == true) {
            return
        }
        val deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"
        activeUploadKey = uploadKey
        tokenUploadJob?.cancel()
        tokenUploadJob = ioScope.launch {
            try {
                val retryDelays = longArrayOf(0L, 2_500L, 7_500L, 15_000L)
                for (delayMs in retryDelays) {
                    if (delayMs > 0L) delay(delayMs)
                    if (!isActive) return@launch
                    val ok = repository.registerDeviceToken(
                        userId = userId,
                        token = token,
                        deviceInfo = deviceInfo,
                        clearUser = clearUser
                    )
                    if (ok) return@launch
                }
                Log.w(TAG, "Exhausted retries uploading FCM token to server")
            } finally {
                if (activeUploadKey == uploadKey) {
                    activeUploadKey = null
                }
            }
        }
    }

    private fun getActiveUserId(): Int? {
        return streamUserId ?: runCatching {
            MusicRepository.getInstance(appContext).authPreferences.getUser()?.id
        }.getOrNull()
    }

    private fun userScopeKey(userId: Int?): String =
        if (userId != null && userId > 0) "u_$userId" else "guest"

    fun handleNotificationIntent(intent: Intent?) {
        val extras = intent?.extras ?: return
        val fromString = extras.getString("notification_id")?.toIntOrNull()
        val fromInt = if (extras.containsKey("notification_id")) extras.getInt("notification_id", 0) else 0
        val notifId = fromString ?: fromInt
        if (notifId > 0) {
            markNotificationShown(notifId, getActiveUserId())
        }
    }

    fun markNotificationShown(notificationId: Int, userId: Int? = getActiveUserId()) {
        if (notificationId <= 0) return
        val scope = userScopeKey(userId)
        synchronized(shownLock) {
            val shownIds = getShownIdsLocked(scope)
            val idStr = notificationId.toString()
            if (shownIds.add(idStr)) {
                saveShownIdsLocked(scope, shownIds)
            }
            updateHighestNotifIdLocked(scope, notificationId)
        }
    }

    fun handleIncomingPush(
        notificationId: Int,
        title: String,
        message: String,
        userId: Int? = getActiveUserId()
    ) {
        val cleanTitle = title.ifBlank { "Alaktra" }
        val cleanMessage = message.trim()
        if (cleanMessage.isEmpty() && title.isBlank()) return
        if (!areNotificationsEnabled()) {
            Log.w(TAG, "Notification permission disabled; skipping notification #$notificationId")
            return
        }

        val effectiveUid = userId ?: getActiveUserId()
        val scope = userScopeKey(effectiveUid)

        if (notificationId > 0) {
            synchronized(shownLock) {
                val shownIds = getShownIdsLocked(scope)
                val idStr = notificationId.toString()
                if (shownIds.contains(idStr)) {
                    return
                }
                if (showSystemNotification(notificationId, cleanTitle, cleanMessage)) {
                    shownIds.add(idStr)
                    saveShownIdsLocked(scope, shownIds)
                    updateHighestNotifIdLocked(scope, notificationId)
                }
            }
        } else {
            val fallbackId = (System.currentTimeMillis() and 0x7FFF_FFFF).toInt().coerceAtLeast(1)
            showSystemNotification(fallbackId, cleanTitle, cleanMessage)
        }
    }

    fun setUiForeground(active: Boolean, userId: Int?) {
        uiForeground = active
        if (active) {
            streamUserId = userId
        }
        reconcileRealtimeStream()
    }

    fun setPlaybackServiceActive(active: Boolean, userId: Int? = null) {
        playbackServiceActive = active
        if (active && userId != null) {
            streamUserId = userId
        } else if (active && streamUserId == null) {
            streamUserId = runCatching {
                MusicRepository.getInstance(appContext).authPreferences.getUser()?.id
            }.getOrNull()
        }
        reconcileRealtimeStream()
    }

    fun refreshRealtimeStream(userId: Int?) {
        streamUserId = userId
        reconcileRealtimeStream(forceRestart = true)
    }

    private fun reconcileRealtimeStream(forceRestart: Boolean = false) {
        val shouldRun = uiForeground || playbackServiceActive
        if (!shouldRun) {
            streamJob?.cancel()
            streamJob = null
            return
        }
        val currentBaseUrl = runCatching {
            MusicRepository.getInstance(appContext).authPreferences.getServerBaseUrl()
        }.getOrDefault("")
        val existing = streamJob
        if (!forceRestart && existing != null && existing.isActive && currentBaseUrl == streamServerUrl) {
            return
        }
        streamJob?.cancel()
        streamServerUrl = currentBaseUrl
        streamJob = ioScope.launch {
            runRealtimeStreamLoop()
        }
    }

    private suspend fun runRealtimeStreamLoop() {
        val backoffMs = longArrayOf(3_000L, 6_000L, 12_000L, 25_000L)
        var attempt = 0
        var sessionCursorId: Int? = null
        while (currentCoroutineContext().isActive && (uiForeground || playbackServiceActive)) {
            val baseUrl = runCatching {
                MusicRepository.getInstance(appContext).authPreferences.getServerBaseUrl()
            }.getOrDefault("").let { if (it.endsWith("/")) it else "$it/" }
            val uid = streamUserId ?: runCatching {
                MusicRepository.getInstance(appContext).authPreferences.getUser()?.id
            }.getOrNull()
            if (baseUrl.isBlank() || uid == null) {
                delay(5_000L)
                continue
            }

            val urlBuilder = StringBuilder("${baseUrl}notifications/stream")
            val params = mutableListOf("user_id=$uid")
            sessionCursorId?.let { params.add("since_id=$it") }
            urlBuilder.append("?").append(params.joinToString("&"))

            try {
                val request = Request.Builder()
                    .url(urlBuilder.toString())
                    .header("Accept", "text/event-stream")
                    .build()

                streamClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        Log.w(TAG, "SSE stream HTTP ${response.code}")
                    } else {
                        attempt = 0
                        val body = response.body ?: return@use
                        BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                            var eventName = ""
                            val dataBuffer = StringBuilder()
                            while (currentCoroutineContext().isActive && (uiForeground || playbackServiceActive)) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) {
                                    if (dataBuffer.isNotEmpty()) {
                                        val nextCursor = handleSseEvent(eventName, dataBuffer.toString().trim(), uid)
                                        if (nextCursor != null && nextCursor > (sessionCursorId ?: 0)) {
                                            sessionCursorId = nextCursor
                                        }
                                        dataBuffer.setLength(0)
                                    }
                                    eventName = ""
                                } else if (line.startsWith("event:")) {
                                    eventName = line.removePrefix("event:").trim()
                                } else if (line.startsWith("data:")) {
                                    if (dataBuffer.isNotEmpty()) dataBuffer.append('\n')
                                    dataBuffer.append(line.removePrefix("data:").trimStart())
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                if (currentCoroutineContext().isActive) {
                    Log.d(TAG, "Notification stream disconnected: ${e.message}")
                }
            }

            if (!currentCoroutineContext().isActive || (!uiForeground && !playbackServiceActive)) {
                break
            }
            val waitMs = backoffMs[attempt.coerceAtMost(backoffMs.lastIndex)]
            attempt++
            delay(waitMs)
        }
    }

    private fun handleSseEvent(eventName: String, jsonText: String, userId: Int): Int? {
        return try {
            val obj = JSONObject(jsonText)
            when (eventName) {
                "ready" -> {
                    val latestId = obj.optInt("latest_id", 0)
                    if (latestId > 0) latestId else null
                }
                "notification", "" -> {
                    val id = obj.optInt("id", 0)
                    val title = obj.optString("title", "Alaktra")
                    val message = obj.optString("message", "")
                    if (id > 0 || message.isNotBlank()) {
                        handleIncomingPush(id, title, message, userId)
                    }
                    if (id > 0) id else null
                }
                else -> null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed parsing SSE notification event: ${e.message}")
            null
        }
    }

    private fun getHighestNotifIdLocked(scope: String): Int =
        prefs.getInt("${KEY_HIGHEST_NOTIF_ID}_$scope", 0)

    private fun updateHighestNotifIdLocked(scope: String, id: Int) {
        if (id > getHighestNotifIdLocked(scope)) {
            prefs.edit().putInt("${KEY_HIGHEST_NOTIF_ID}_$scope", id).apply()
        }
    }

    private fun getShownIdsLocked(scope: String): MutableSet<String> {
        return (prefs.getStringSet("${KEY_SHOWN_IDS}_$scope", emptySet()) ?: emptySet()).toMutableSet()
    }

    private fun saveShownIdsLocked(scope: String, ids: MutableSet<String>) {
        val trimmed = if (ids.size > MAX_TRACKED_IDS) {
            ids.mapNotNull { it.toIntOrNull() }
                .sortedDescending()
                .take(MAX_TRACKED_IDS)
                .map { it.toString() }
                .toSet()
        } else {
            ids.toSet()
        }
        prefs.edit().putStringSet("${KEY_SHOWN_IDS}_$scope", trimmed).apply()
    }

    fun showSystemNotification(id: Int, title: String, message: String): Boolean {
        if (!areNotificationsEnabled()) return false
        ensureChannelCreated()

        // Offset notification IDs away from Media3 playback notification ID (1001) so they never collide.
        val systemId = ADMIN_NOTIFICATION_ID_OFFSET + (id and 0x0FFF_FFFF)
        val tag = "$NOTIFICATION_TAG_PREFIX$id"
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("notification_id", id.toString())
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            systemId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_playback)
            .setColor(0xFF00E5B0.toInt())
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return try {
            manager.notify(tag, systemId, builder.build())
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "POST_NOTIFICATIONS denied while posting notification: ${se.message}")
            false
        }
    }

    companion object {
        private const val TAG = "AppNotificationManager"
        const val CHANNEL_ID = "alaktra_admin_notifications"
        private const val CHANNEL_NAME = "Alaktra Announcements & Updates"
        private const val NOTIFICATION_TAG_PREFIX = "alaktra_notif_"
        private const val PREFS_NAME = "alaktra_notifications_prefs"
        private const val KEY_SHOWN_IDS = "shown_notification_ids"
        private const val KEY_HIGHEST_NOTIF_ID = "highest_notification_id"
        private const val KEY_LAST_FCM_TOKEN = "last_fcm_token"
        private const val KEY_PERMISSION_PROMPTED = "notification_permission_prompted"
        private const val KEY_PERMISSION_DIALOG_DISMISSED = "notification_permission_dialog_dismissed"
        private const val ADMIN_NOTIFICATION_ID_OFFSET = 200_000
        private const val MAX_TRACKED_IDS = 200
        private val shownLock = Any()

        @Volatile
        private var INSTANCE: AppNotificationManager? = null

        fun getInstance(context: Context): AppNotificationManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppNotificationManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}

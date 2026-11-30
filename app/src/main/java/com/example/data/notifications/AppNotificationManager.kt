package com.example.data.notifications

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
import com.example.data.repository.MusicRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppNotificationManager(private val context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Broadcast updates and direct announcements from Alaktra"
                enableVibration(true)
                enableLights(true)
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

    fun clearUserFromDeviceToken() {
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
        val deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"
        ioScope.launch {
            try {
                val repository = MusicRepository.getInstance(appContext)
                repository.registerDeviceToken(
                    userId = userId,
                    token = token,
                    deviceInfo = deviceInfo,
                    clearUser = clearUser
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to register FCM token with server: ${e.message}")
            }
        }
    }

    fun handleIncomingPush(notificationId: Int, title: String, message: String) {
        val cleanTitle = title.ifBlank { "Alaktra" }
        val cleanMessage = message.trim()
        if (cleanMessage.isEmpty() && title.isBlank()) return
        if (!areNotificationsEnabled()) {
            Log.w(TAG, "Notification permission disabled; deferring notification #$notificationId until enabled")
            return
        }

        if (notificationId > 0) {
            synchronized(shownLock) {
                val shownIds = getShownIdsLocked()
                val idStr = notificationId.toString()
                if (shownIds.contains(idStr)) {
                    return
                }
                if (showSystemNotification(notificationId, cleanTitle, cleanMessage)) {
                    shownIds.add(idStr)
                    saveShownIdsLocked(shownIds)
                }
            }
        } else {
            val fallbackId = (System.currentTimeMillis() and 0x7FFF_FFFF).toInt().coerceAtLeast(1)
            showSystemNotification(fallbackId, cleanTitle, cleanMessage)
        }
    }

    fun checkForNewNotifications(userId: Int? = null) {
        if (!areNotificationsEnabled()) return
        ioScope.launch {
            try {
                val repository = MusicRepository.getInstance(appContext)
                val notifications = repository.getNotificationHistory(userId)
                if (notifications.isEmpty()) return@launch

                synchronized(shownLock) {
                    val shownIds = getShownIdsLocked()
                    var changed = false
                    for (item in notifications) {
                        val idStr = item.id.toString()
                        if (!shownIds.contains(idStr)) {
                            if (showSystemNotification(item.id, item.title, item.message)) {
                                shownIds.add(idStr)
                                changed = true
                            }
                        }
                    }
                    if (changed) {
                        saveShownIdsLocked(shownIds)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed checking notification history: ${e.message}")
            }
        }
    }

    private fun getShownIdsLocked(): MutableSet<String> {
        return (prefs.getStringSet(KEY_SHOWN_IDS, emptySet()) ?: emptySet()).toMutableSet()
    }

    private fun saveShownIdsLocked(ids: MutableSet<String>) {
        val trimmed = if (ids.size > MAX_TRACKED_IDS) {
            ids.mapNotNull { it.toIntOrNull() }
                .sortedDescending()
                .take(MAX_TRACKED_IDS)
                .map { it.toString() }
                .toSet()
        } else {
            ids.toSet()
        }
        prefs.edit().putStringSet(KEY_SHOWN_IDS, trimmed).apply()
    }

    fun showSystemNotification(id: Int, title: String, message: String): Boolean {
        if (!areNotificationsEnabled()) return false
        createNotificationChannel()

        // Offset notification IDs away from Media3 playback notification ID (1001) so they never collide.
        val systemId = ADMIN_NOTIFICATION_ID_OFFSET + (id and 0x0FFF_FFFF)
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            systemId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return try {
            manager.notify(systemId, builder.build())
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
        private const val PREFS_NAME = "alaktra_notifications_prefs"
        private const val KEY_SHOWN_IDS = "shown_notification_ids"
        private const val KEY_LAST_FCM_TOKEN = "last_fcm_token"
        private const val KEY_PERMISSION_PROMPTED = "notification_permission_prompted"
        private const val KEY_PERMISSION_DIALOG_DISMISSED = "notification_permission_dialog_dismissed"
        private const val ADMIN_NOTIFICATION_ID_OFFSET = 200_000
        private const val MAX_TRACKED_IDS = 200
        private val shownLock = Any()
    }
}

package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.example.data.preferences.AuthPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

enum class OfflineReason {
    NONE,
    NO_DEVICE_NETWORK,
    SERVER_UNREACHABLE,
    BOTH_UNAVAILABLE
}

data class ConnectionStatus(
    val isDeviceOnline: Boolean,
    val isServerReachable: Boolean
) {
    /**
     * Combined OR-offline condition:
     * If EITHER Android reports no network OR the server is unreachable, the user is marked OFFLINE.
     */
    val isOffline: Boolean
        get() = !isDeviceOnline || !isServerReachable

    val isOnline: Boolean
        get() = !isOffline

    val offlineReason: OfflineReason
        get() = when {
            !isDeviceOnline && !isServerReachable -> OfflineReason.BOTH_UNAVAILABLE
            !isDeviceOnline -> OfflineReason.NO_DEVICE_NETWORK
            !isServerReachable -> OfflineReason.SERVER_UNREACHABLE
            else -> OfflineReason.NONE
        }
}

/**
 * Unified Network Connection Manager combining:
 * 1) Android OS network state via [ConnectivityManager]
 * 2) Backend server reachability via passive request outcomes + lightweight `/health` probes
 *
 * Uses strict OR-offline semantics: if either device network is down OR the music server is
 * unreachable, the app treats the user as offline.
 */
object NetworkConnectionManager {
    private const val TAG = "NetworkConnectionMgr"
    private const val UNREACHABLE_RETRY_INTERVAL_MS = 10_000L
    private const val IDLE_HEALTH_CHECK_INTERVAL_MS = 45_000L
    private const val RECENT_SUCCESS_GRACE_MS = 30_000L
    private const val PROBE_MIN_GAP_MS = 2_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initialized = AtomicBoolean(false)
    private val probeInFlight = AtomicBoolean(false)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var lastServerSuccessAtMs: Long = 0L

    @Volatile
    private var lastProbeCompletedAtMs: Long = 0L

    private val _status = MutableStateFlow(
        ConnectionStatus(isDeviceOnline = true, isServerReachable = true)
    )
    val status: StateFlow<ConnectionStatus> = _status.asStateFlow()

    val isOnlineFlow: Flow<Boolean> = _status
        .map { it.isOnline }
        .distinctUntilChanged()

    val isOfflineFlow: Flow<Boolean> = _status
        .map { it.isOffline }
        .distinctUntilChanged()

    private val probeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .writeTimeout(3, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    fun initialize(context: Context) {
        val appCtx = context.applicationContext
        appContext = appCtx
        if (!initialized.compareAndSet(false, true)) {
            return
        }

        val initialDeviceOnline = checkDeviceOnlineNow(appCtx)
        updateStatus(isDeviceOnline = initialDeviceOnline, isServerReachable = _status.value.isServerReachable)

        registerDeviceNetworkCallback(appCtx)

        if (initialDeviceOnline) {
            probeServerAsync(force = true)
        }

        startPeriodicMonitorLoop()
    }

    private fun registerDeviceNetworkCallback(appCtx: Context) {
        val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val wasDeviceOnline = _status.value.isDeviceOnline
                updateStatus(isDeviceOnline = true, isServerReachable = _status.value.isServerReachable)
                if (!wasDeviceOnline) {
                    // Device regained connectivity: immediately verify if server is actually reachable
                    probeServerAsync(force = true)
                }
            }

            override fun onLost(network: Network) {
                val nowDeviceOnline = checkDeviceOnlineNow(appCtx)
                updateStatus(isDeviceOnline = nowDeviceOnline, isServerReachable = _status.value.isServerReachable)
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                val hasInternet = hasTransportOrInternet(networkCapabilities)
                val wasDeviceOnline = _status.value.isDeviceOnline
                updateStatus(isDeviceOnline = hasInternet, isServerReachable = _status.value.isServerReachable)
                if (!wasDeviceOnline && hasInternet) {
                    probeServerAsync(force = true)
                }
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                cm.registerDefaultNetworkCallback(callback)
            } else {
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                cm.registerNetworkCallback(request, callback)
            }
        } catch (_: Throwable) {
            try {
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                cm.registerNetworkCallback(request, callback)
            } catch (_: Throwable) {
                // Keep polling/synchronous check fallback on restricted ROMs
            }
        }
    }

    private fun startPeriodicMonitorLoop() {
        scope.launch {
            while (true) {
                val current = _status.value
                val delayMs = if (current.isDeviceOnline && !current.isServerReachable) {
                    UNREACHABLE_RETRY_INTERVAL_MS
                } else {
                    IDLE_HEALTH_CHECK_INTERVAL_MS
                }
                delay(delayMs)

                val ctx = appContext ?: continue
                val deviceOnline = checkDeviceOnlineNow(ctx)
                if (deviceOnline != _status.value.isDeviceOnline) {
                    updateStatus(isDeviceOnline = deviceOnline, isServerReachable = _status.value.isServerReachable)
                }
                if (!deviceOnline) continue

                val elapsedSinceSuccess = System.currentTimeMillis() - lastServerSuccessAtMs
                if (!_status.value.isServerReachable || elapsedSinceSuccess >= RECENT_SUCCESS_GRACE_MS) {
                    probeServerNow(force = true)
                }
            }
        }
    }

    fun checkDeviceOnlineNow(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val network = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(network) ?: return false
                hasTransportOrInternet(caps)
            } else {
                @Suppress("DEPRECATION")
                val activeNetworkInfo = cm.activeNetworkInfo
                @Suppress("DEPRECATION")
                activeNetworkInfo != null && activeNetworkInfo.isConnected
            }
        } catch (_: Throwable) {
            true
        }
    }

    private fun hasTransportOrInternet(caps: NetworkCapabilities): Boolean {
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun isDeviceOnline(context: Context): Boolean {
        initialize(context)
        val deviceOnline = checkDeviceOnlineNow(context)
        if (deviceOnline != _status.value.isDeviceOnline) {
            updateStatus(isDeviceOnline = deviceOnline, isServerReachable = _status.value.isServerReachable)
        }
        return deviceOnline
    }

    fun isServerReachable(context: Context): Boolean {
        initialize(context)
        return _status.value.isServerReachable
    }

    /**
     * Combined check: returns true ONLY when BOTH Android device network is up
     * AND the backend server is reachable. If either is down, returns false (offline).
     */
    fun isOnline(context: Context): Boolean {
        val deviceOnline = isDeviceOnline(context)
        return deviceOnline && _status.value.isServerReachable
    }

    fun isOffline(context: Context): Boolean = !isOnline(context)

    fun observeStatus(context: Context): Flow<ConnectionStatus> {
        initialize(context)
        return status
    }

    fun observeOnline(context: Context): Flow<Boolean> {
        initialize(context)
        return isOnlineFlow
    }

    fun reportServerReachable() {
        lastServerSuccessAtMs = System.currentTimeMillis()
        val ctx = appContext
        val deviceOnline = if (ctx != null) checkDeviceOnlineNow(ctx) else _status.value.isDeviceOnline
        updateStatus(isDeviceOnline = deviceOnline, isServerReachable = true)
    }

    fun reportServerUnreachable() {
        val ctx = appContext
        val deviceOnline = if (ctx != null) checkDeviceOnlineNow(ctx) else _status.value.isDeviceOnline
        updateStatus(isDeviceOnline = deviceOnline, isServerReachable = false)
    }

    fun onServerUrlChanged() {
        lastServerSuccessAtMs = 0L
        lastProbeCompletedAtMs = 0L
        probeServerAsync(force = true)
    }

    fun probeServerAsync(force: Boolean = false) {
        scope.launch {
            probeServerNow(force = force)
        }
    }

    fun probeServerNow(force: Boolean = false): Boolean {
        val ctx = appContext ?: return _status.value.isOnline
        val deviceOnline = checkDeviceOnlineNow(ctx)
        if (!deviceOnline) {
            updateStatus(isDeviceOnline = false, isServerReachable = _status.value.isServerReachable)
            return false
        }

        val now = System.currentTimeMillis()
        if (!force && (now - lastProbeCompletedAtMs) < PROBE_MIN_GAP_MS) {
            return _status.value.isOnline
        }

        if (!probeInFlight.compareAndSet(false, true)) {
            return _status.value.isOnline
        }

        return try {
            val baseUrl = runCatching {
                AuthPreferences(ctx).getServerBaseUrl().trimEnd('/')
            }.getOrNull().orEmpty()

            if (baseUrl.isBlank()) {
                return _status.value.isOnline
            }

            val healthUrl = "$baseUrl/health"
            val request = Request.Builder()
                .url(healthUrl)
                .get()
                .header("X-App-Secret", BuildConfig.API_SECRET)
                .header("User-Agent", "AlaktraAndroidApp/1.0")
                .build()

            val reachable = try {
                probeClient.newCall(request).execute().use { resp ->
                    resp.code in 200..499
                }
            } catch (_: IOException) {
                false
            } catch (_: Exception) {
                false
            }

            lastProbeCompletedAtMs = System.currentTimeMillis()
            if (reachable) {
                lastServerSuccessAtMs = lastProbeCompletedAtMs
            }

            val freshDeviceOnline = checkDeviceOnlineNow(ctx)
            updateStatus(isDeviceOnline = freshDeviceOnline, isServerReachable = reachable)
            freshDeviceOnline && reachable
        } finally {
            probeInFlight.set(false)
        }
    }

    private fun updateStatus(isDeviceOnline: Boolean, isServerReachable: Boolean) {
        val next = ConnectionStatus(
            isDeviceOnline = isDeviceOnline,
            isServerReachable = isServerReachable
        )
        val prev = _status.value
        if (prev != next) {
            _status.value = next
            Log.d(
                TAG,
                "Connection status updated -> online=${next.isOnline}, device=${next.isDeviceOnline}, server=${next.isServerReachable}, reason=${next.offlineReason}"
            )
        }
    }
}

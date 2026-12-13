package com.example

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.fuse.FuseCodeCodec
import com.example.data.notifications.AppNotificationManager
import com.example.ui.screens.MainShell
import com.example.ui.screens.auth.LoginScreen
import com.example.ui.screens.auth.SignupScreen
import com.example.ui.screens.auth.WelcomeScreen
import com.example.ui.theme.AlaktraCard
import com.example.ui.theme.AlaktraMint
import com.example.ui.theme.AlaktraTextPrimary
import com.example.ui.theme.AlaktraTextSecondary
import com.example.ui.theme.AlaktraTheme
import kotlinx.coroutines.delay

enum class AuthDestination {
    WELCOME, LOGIN, SIGNUP, MAIN
}

class MainActivity : ComponentActivity() {
    private var pendingFuseCodeState by mutableStateOf<String?>(null)

    private fun updateSystemBarsForOrientation(isLandscape: Boolean) {
        val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView)
        if (isLandscape) {
            windowInsetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            windowInsetsController.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateSystemBarsForOrientation(newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            updateSystemBarsForOrientation(isLandscape)
        }
    }

    private fun extractFuseCodeFromIntent(intent: Intent?): String? {
        val dataString = intent?.dataString ?: return null
        return FuseCodeCodec.extractCode(dataString)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        AppNotificationManager.getInstance(this).handleNotificationIntent(intent)
        extractFuseCodeFromIntent(intent)?.let { code ->
            pendingFuseCodeState = code
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        val initialLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        updateSystemBarsForOrientation(initialLandscape)

        AppNotificationManager.getInstance(this).handleNotificationIntent(intent)
        extractFuseCodeFromIntent(intent)?.let { code ->
            pendingFuseCodeState = code
        }

        val app = application as AlreadyApp
        val repository = app.repository
        val audioController = app.audioController

        setContent {
            val configuration = LocalConfiguration.current
            val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            LaunchedEffect(isLandscape) {
                updateSystemBarsForOrientation(isLandscape)
            }

            val notifManager = remember {
                AppNotificationManager.getInstance(this@MainActivity)
            }

            AlaktraTheme {
                val initialAuth = remember {
                    if (repository.authPreferences.isLoggedIn()) {
                        AuthDestination.MAIN
                    } else {
                        AuthDestination.WELCOME
                    }
                }
                var currentDestination by remember { mutableStateOf(initialAuth) }
                var notificationsEnabled by remember { mutableStateOf(notifManager.areNotificationsEnabled()) }
                var showEnableNotificationsDialog by remember { mutableStateOf(false) }
                var hasRequestedNotificationThisLaunch by remember { mutableStateOf(false) }

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    val enabledNow = granted || notifManager.areNotificationsEnabled()
                    notificationsEnabled = enabledNow
                    if (enabledNow) {
                        showEnableNotificationsDialog = false
                        notifManager.setPermissionDialogDismissed(false)
                        val uid = repository.authPreferences.getUser()?.id
                        notifManager.registerDeviceTokenWithServer(uid)
                        if (currentDestination == AuthDestination.MAIN) {
                            notifManager.refreshRealtimeStream(uid)
                        }
                    } else if (!notifManager.hasDismissedPermissionDialog()) {
                        showEnableNotificationsDialog = true
                    }
                }

                // Request POST_NOTIFICATIONS after Compose mounts so Android 13+ OEMs never drop the prompt during cold start
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !notifManager.hasPostNotificationPermission() &&
                        !hasRequestedNotificationThisLaunch
                    ) {
                        delay(350)
                        if (notifManager.canRequestSystemPermission(this@MainActivity)) {
                            hasRequestedNotificationThisLaunch = true
                            notifManager.markPermissionPrompted()
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }

                // Refresh notification permission state and live stream across lifecycle transitions
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner, currentDestination) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_START -> {
                                val uid = repository.authPreferences.getUser()?.id
                                notifManager.setUiForeground(true, if (currentDestination == AuthDestination.MAIN) uid else null)
                            }
                            Lifecycle.Event.ON_RESUME -> {
                                val enabledNow = notifManager.areNotificationsEnabled()
                                notificationsEnabled = enabledNow
                                if (enabledNow) {
                                    showEnableNotificationsDialog = false
                                    val uid = repository.authPreferences.getUser()?.id
                                    if (currentDestination == AuthDestination.MAIN) {
                                        notifManager.registerDeviceTokenWithServer(uid)
                                    } else if (currentDestination == AuthDestination.WELCOME) {
                                        notifManager.registerDeviceTokenWithServer(userId = null)
                                    }
                                }
                            }
                            Lifecycle.Event.ON_STOP -> {
                                notifManager.setUiForeground(false, null)
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                LaunchedEffect(currentDestination) {
                    if (currentDestination == AuthDestination.MAIN) {
                        val currentUserId = repository.authPreferences.getUser()?.id
                        notifManager.setUiForeground(true, currentUserId)
                        notifManager.registerDeviceTokenWithServer(currentUserId)
                        notifManager.refreshRealtimeStream(currentUserId)

                        if (!notifManager.areNotificationsEnabled() && !notifManager.hasDismissedPermissionDialog()) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                notifManager.canRequestSystemPermission(this@MainActivity) &&
                                !hasRequestedNotificationThisLaunch
                            ) {
                                hasRequestedNotificationThisLaunch = true
                                notifManager.markPermissionPrompted()
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else if (!hasRequestedNotificationThisLaunch) {
                                showEnableNotificationsDialog = true
                            }
                        }
                    } else if (currentDestination == AuthDestination.WELCOME) {
                        notifManager.registerDeviceTokenWithServer(userId = null)
                    }
                }

                when (currentDestination) {
                    AuthDestination.WELCOME -> {
                        WelcomeScreen(
                            onNavigateToLogin = { currentDestination = AuthDestination.LOGIN },
                            onNavigateToSignup = { currentDestination = AuthDestination.SIGNUP }
                        )
                    }

                    AuthDestination.LOGIN -> {
                        LoginScreen(
                            repository = repository,
                            onBack = { currentDestination = AuthDestination.WELCOME },
                            onLoginSuccess = { currentDestination = AuthDestination.MAIN },
                            onNavigateToSignup = { currentDestination = AuthDestination.SIGNUP }
                        )
                    }

                    AuthDestination.SIGNUP -> {
                        SignupScreen(
                            repository = repository,
                            onBack = { currentDestination = AuthDestination.WELCOME },
                            onSignupSuccess = { currentDestination = AuthDestination.MAIN },
                            onNavigateToLogin = { currentDestination = AuthDestination.LOGIN }
                        )
                    }

                    AuthDestination.MAIN -> {
                        MainShell(
                            repository = repository,
                            audioController = audioController,
                            pendingFuseJoinCode = pendingFuseCodeState,
                            onConsumePendingFuseJoinCode = { pendingFuseCodeState = null },
                            onLogout = {
                                notifManager.clearUserFromDeviceToken()
                                currentDestination = AuthDestination.WELCOME
                            }
                        )
                    }
                }

                if (showEnableNotificationsDialog && !notificationsEnabled && currentDestination == AuthDestination.MAIN) {
                    val canShowSystemPrompt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        notifManager.canRequestSystemPermission(this@MainActivity)
                    AlertDialog(
                        onDismissRequest = { showEnableNotificationsDialog = false },
                        containerColor = AlaktraCard,
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = AlaktraMint
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.notif_permission_title),
                                    color = AlaktraTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.notif_permission_body),
                                color = AlaktraTextSecondary
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showEnableNotificationsDialog = false
                                    if (canShowSystemPrompt) {
                                        notifManager.markPermissionPrompted()
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        notifManager.openNotificationSettings(this@MainActivity)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AlaktraMint,
                                    contentColor = Color(0xFF041C12)
                                ),
                                modifier = Modifier.testTag("notif_permission_confirm_button")
                            ) {
                                Text(
                                    text = stringResource(
                                        if (canShowSystemPrompt) R.string.notif_permission_allow
                                        else R.string.notif_permission_open_settings
                                    ),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    notifManager.setPermissionDialogDismissed(true)
                                    showEnableNotificationsDialog = false
                                },
                                modifier = Modifier.testTag("notif_permission_dismiss_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.notif_permission_not_now),
                                    color = AlaktraTextSecondary
                                )
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        val audioController = (application as? AlreadyApp)?.audioController
        if (audioController != null && event?.repeatCount == 0) {
            when (keyCode) {
                android.view.KeyEvent.KEYCODE_MEDIA_PLAY -> {
                    audioController.play()
                    return true
                }
                android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                    audioController.pause()
                    return true
                }
                android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                android.view.KeyEvent.KEYCODE_HEADSETHOOK -> {
                    audioController.handleHeadsetHookClick()
                    return true
                }
                android.view.KeyEvent.KEYCODE_MEDIA_NEXT,
                android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                    audioController.next()
                    return true
                }
                android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS,
                android.view.KeyEvent.KEYCODE_MEDIA_REWIND -> {
                    audioController.previous()
                    return true
                }
                android.view.KeyEvent.KEYCODE_MEDIA_STOP -> {
                    audioController.pause()
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}

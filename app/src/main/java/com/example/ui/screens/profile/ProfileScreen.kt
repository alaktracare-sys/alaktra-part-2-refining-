package com.example.ui.screens.profile

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.AudioCache
import com.example.audio.AudioController
import com.example.data.notifications.AppNotificationManager
import com.example.data.preferences.AuthPreferences
import com.example.data.repository.MusicRepository
import com.example.model.User
import com.example.ui.components.AVATAR_PRESETS
import com.example.ui.components.CacheCapSettingsDialog
import com.example.ui.components.UserAvatar
import com.example.ui.components.isRemoteOrFileAvatar
import com.example.ui.theme.AlaktraBackground
import com.example.ui.theme.AlaktraBorder
import com.example.ui.theme.AlaktraCard
import com.example.ui.theme.AlaktraCardElevated
import com.example.ui.theme.AlaktraCoral
import com.example.ui.theme.AlaktraMint
import com.example.ui.theme.AlaktraSurface
import com.example.ui.theme.AlaktraTextMuted
import com.example.ui.theme.AlaktraTextPrimary
import com.example.ui.theme.AlaktraTextSecondary
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private val DangerRed = Color(0xFFEF4444)
private val DangerDarkFill = Color(0xFF8C3B3E)
private val DangerSoftText = Color(0xFFFFE4E6)
private val StatusAmber = Color(0xFFF59E0B)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    repository: MusicRepository,
    audioController: AudioController,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    onNavigateToSoundCapsule: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user by repository.currentUser.collectAsStateWithLifecycle()
    val monthlyFeed by repository.soundCapsuleRepository.monthlyFeedFlow.collectAsStateWithLifecycle()

    // Dialog states
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }
    var showServerConfigDialog by remember { mutableStateOf(false) }
    var showCacheCapDialog by remember { mutableStateOf(false) }
    var showBackgroundDeliveryDialog by remember { mutableStateOf(false) }

    val notifManager = remember { AppNotificationManager.getInstance(context) }
    var notificationsEnabled by remember { mutableStateOf(notifManager.areNotificationsEnabled()) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsEnabled = notifManager.areNotificationsEnabled()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Avatar Upload State (shared with Unified Edit Profile Popup)
    var isUpdatingAvatar by remember { mutableStateOf(false) }
    var avatarDialogError by remember { mutableStateOf<String?>(null) }
    var pendingPresetId by remember { mutableStateOf<String?>(null) }

    val avatarPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isUpdatingAvatar = true
                avatarDialogError = null
                val result = repository.uploadUserAvatar(uri)
                isUpdatingAvatar = false
                result.onSuccess {
                    pendingPresetId = null
                    Toast.makeText(context, "Profile picture updated", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    avatarDialogError = err.message ?: "Failed to upload profile picture"
                }
            }
        }
    }

    // Server & Cache State
    var serverUrl by remember { mutableStateOf(repository.authPreferences.getServerBaseUrl()) }
    var isConnected by remember { mutableStateOf<Boolean?>(null) }
    var isCheckingConnection by remember { mutableStateOf(false) }
    var audioCacheBytes by remember { mutableLongStateOf(AudioCache.getCacheSizeBytes(context)) }
    var cacheCapMb by remember { mutableIntStateOf(AudioCache.getCacheCapMb(context)) }

    // Live Sound Capsule metrics for active month
    val currentYearMonth = remember { YearMonth.now() }
    val activeCapsule = remember(monthlyFeed, currentYearMonth) {
        monthlyFeed.firstOrNull { it.month == currentYearMonth } ?: monthlyFeed.firstOrNull()
    }
    val activeMonth = activeCapsule?.month ?: currentYearMonth
    val monthAbbrev = remember(activeMonth) {
        activeMonth.month.getDisplayName(TextStyle.SHORT, Locale.US).uppercase(Locale.US)
    }
    val monthFullName = remember(activeMonth) {
        activeMonth.month.getDisplayName(TextStyle.FULL, Locale.US)
    }
    val totalMonthMinutes = activeCapsule?.totalMinutes ?: 0
    val topArtistName = activeCapsule?.topArtists?.firstOrNull()?.name?.takeIf { it.isNotBlank() }
    val topSongName = activeCapsule?.topSongs?.firstOrNull()?.title?.takeIf { it.isNotBlank() }

    LaunchedEffect(Unit) {
        audioController.flushLiveSessionForUi()
        repository.getCachedUser()
        repository.refreshUserProfile()
        isCheckingConnection = true
        isConnected = repository.testConnection()
        isCheckingConnection = false
        audioCacheBytes = AudioCache.getCacheSizeBytes(context)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AlaktraBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .statusBarsPadding()
                .padding(horizontal = 18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            // Top Header Bar: Circular Back Button + "Profile & Account" Pill
            ProfileHeaderRow(onBack = onBack)

            // Card 1: User Profile Card (Tap opens Unified Edit Profile Popup)
            ProfileSummaryCard(
                user = user,
                isUpdatingAvatar = isUpdatingAvatar,
                onClick = {
                    avatarDialogError = null
                    pendingPresetId = null
                    showEditProfileDialog = true
                }
            )

            // Card 2: Sound Capsule Split Card (Month | Monthly Minutes + Top Artist & Top Song Pellets)
            SoundCapsuleSplitCard(
                monthAbbrev = monthAbbrev,
                monthFullName = monthFullName,
                totalMinutes = totalMonthMinutes,
                topArtistName = topArtistName,
                topSongName = topSongName,
                onClick = onNavigateToSoundCapsule
            )

            // Card 3: Server Editing Card
            ServerEditingCard(
                serverUrl = serverUrl,
                isConnected = isConnected,
                isCheckingConnection = isCheckingConnection,
                onEditServer = { showServerConfigDialog = true },
                onPingServer = {
                    scope.launch {
                        isCheckingConnection = true
                        isConnected = repository.testConnection()
                        isCheckingConnection = false
                    }
                }
            )

            // Card 4: Push Notifications & Background Delivery Card
            PushNotificationsCard(
                notificationsEnabled = notificationsEnabled,
                showBackgroundHint = notifManager.needsBackgroundWhitelistHint(),
                onOpenNotificationSettings = { notifManager.openNotificationSettings(context) },
                onOpenBackgroundHelp = { showBackgroundDeliveryDialog = true }
            )

            // Card 5: Minimal Storage Card (Cap | Storage | Clear + Progress Bar)
            StorageSummaryCard(
                audioCacheBytes = audioCacheBytes,
                cacheCapMb = cacheCapMb,
                totalCapBytes = AudioCache.getCacheCapBytes(context),
                onChangeCap = { showCacheCapDialog = true },
                onClearCache = {
                    AudioCache.clearCache(context)
                    audioCacheBytes = AudioCache.getCacheSizeBytes(context)
                    Toast.makeText(context, "Streaming audio cache cleared", Toast.LENGTH_SHORT).show()
                }
            )

            // Bottom Account Actions: DELETE + LOGOUT row, then Change Password pill
            AccountActionSection(
                onDeleteAccount = { showDeleteAccountConfirm = true },
                onLogout = { showLogoutConfirm = true },
                onChangePassword = { showChangePasswordDialog = true }
            )

            // Clearance for floating mini-player & bottom navigation dock
            Spacer(
                modifier = Modifier
                    .navigationBarsPadding()
                    .height(148.dp)
            )
        }
    }

    // 1. Unified Edit Profile Popup (Avatar + Full Name + @username + Email + Save ✓)
    if (showEditProfileDialog) {
        UnifiedEditProfileDialog(
            user = user,
            pendingPresetId = pendingPresetId,
            isUpdatingAvatar = isUpdatingAvatar,
            avatarError = avatarDialogError,
            onPickPhoto = {
                avatarDialogError = null
                avatarPhotoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onRemovePhoto = {
                scope.launch {
                    isUpdatingAvatar = true
                    avatarDialogError = null
                    val result = repository.removeUserAvatar()
                    isUpdatingAvatar = false
                    result.onSuccess {
                        pendingPresetId = null
                        Toast.makeText(context, "Profile picture removed", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        avatarDialogError = err.message ?: "Could not remove photo"
                    }
                }
            },
            onSelectPreset = { presetId ->
                avatarDialogError = null
                pendingPresetId = presetId
            },
            onDismiss = {
                if (!isUpdatingAvatar) {
                    pendingPresetId = null
                    showEditProfileDialog = false
                }
            },
            onSave = { nameInput, usernameInput, onResult ->
                val validUsername = usernameInput.trim()
                val validName = nameInput.trim().ifBlank { validUsername }
                if (validUsername.length < 2 || validUsername.length > 32) {
                    onResult("Username must be between 2 and 32 characters")
                    return@UnifiedEditProfileDialog
                }

                scope.launch {
                    val presetToApply = pendingPresetId?.takeIf { it != user?.avatarUrl }
                    val currentName = user?.name.orEmpty()
                    val currentUsername = user?.username.orEmpty()
                    val profileChanged = validName != currentName || validUsername != currentUsername

                    if (presetToApply != null) {
                        val avatarResult = repository.selectAvatarPreset(presetToApply)
                        if (avatarResult.isFailure) {
                            onResult(avatarResult.exceptionOrNull()?.message ?: "Failed to update avatar")
                            return@launch
                        }
                    }

                    if (profileChanged) {
                        val profileResult = repository.updateUserProfile(validName, validUsername)
                        if (profileResult.isFailure) {
                            onResult(profileResult.exceptionOrNull()?.message ?: "Failed to update profile")
                            return@launch
                        }
                    }

                    pendingPresetId = null
                    onResult(null)
                    showEditProfileDialog = false
                    if (presetToApply != null || profileChanged) {
                        Toast.makeText(context, "Profile updated", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    // 2. Change Password Dialog
    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            onDismiss = { showChangePasswordDialog = false },
            onSubmit = { currentPass, newPass, confirmPass, onError ->
                scope.launch {
                    val result = repository.changePassword(currentPass, newPass, confirmPass)
                    result.onSuccess { msg ->
                        showChangePasswordDialog = false
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        onError(err.message ?: "Could not update password")
                    }
                }
            }
        )
    }

    // 3. Logout Confirmation Dialog
    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            containerColor = AlaktraCard,
            title = { Text("Sign Out of Alaktra?", color = AlaktraTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "You will need to sign in again to access your music streams.",
                    color = AlaktraTextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutConfirm = false
                        scope.launch {
                            repository.clearUserData()
                            audioController.resetForLogout()
                            onLogout()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed, contentColor = Color.White)
                ) {
                    Text("Sign Out", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text("Cancel", color = AlaktraTextSecondary)
                }
            }
        )
    }

    // 4. Delete Account Confirmation Dialog
    if (showDeleteAccountConfirm) {
        DeleteAccountDialog(
            onDismiss = { showDeleteAccountConfirm = false },
            onConfirmDelete = { confirmPassword, onError ->
                scope.launch {
                    val result = repository.deleteAccount(confirmPassword)
                    result.onSuccess { msg ->
                        showDeleteAccountConfirm = false
                        runCatching { AudioCache.clearCache(context) }
                        runCatching { AudioCache.clearArtworkAndHttpCache(context) }
                        audioController.resetForLogout()
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        onLogout()
                    }.onFailure { err ->
                        onError(err.message ?: "Failed to delete account")
                    }
                }
            }
        )
    }

    // 5. Server Config Dialog
    if (showServerConfigDialog) {
        ServerConfigDialog(
            initialUrl = serverUrl,
            onDismiss = { showServerConfigDialog = false },
            onTestUrl = { url -> repository.testUrl(url) },
            onSaveUrl = { trimmed ->
                repository.updateServerUrl(trimmed)
                serverUrl = repository.authPreferences.getServerBaseUrl()
                showServerConfigDialog = false
                scope.launch {
                    isCheckingConnection = true
                    isConnected = repository.testConnection()
                    isCheckingConnection = false
                }
            }
        )
    }

    // 6. Song Cache Memory Cap Settings Dialog
    if (showCacheCapDialog) {
        CacheCapSettingsDialog(
            currentCapMb = cacheCapMb,
            currentUsageBytes = audioCacheBytes,
            onDismissRequest = { showCacheCapDialog = false },
            onApplyCap = { newCapMb ->
                val applied = AudioCache.setCacheCapMb(context, newCapMb)
                cacheCapMb = applied
                audioCacheBytes = AudioCache.getCacheSizeBytes(context)
                showCacheCapDialog = false
                Toast.makeText(
                    context,
                    "Song cache limit set to ${AudioCache.formatCapMb(applied)}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    // 7. Background Push Delivery Helper Dialog
    if (showBackgroundDeliveryDialog) {
        AlertDialog(
            onDismissRequest = { showBackgroundDeliveryDialog = false },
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
                        text = "Closed-App Push Setup",
                        color = AlaktraTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Text(
                    text = notifManager.getBackgroundDeliveryInstructions(),
                    color = AlaktraTextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBackgroundDeliveryDialog = false
                        notifManager.openBackgroundDeliverySettings(context)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AlaktraMint,
                        contentColor = Color(0xFF041C12)
                    ),
                    modifier = Modifier.testTag("open_autostart_settings_button")
                ) {
                    Text("Open Autostart", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showBackgroundDeliveryDialog = false },
                    modifier = Modifier.testTag("dismiss_background_help_button")
                ) {
                    Text("Close", color = AlaktraTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun ProfileHeaderRow(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            onClick = onBack,
            shape = CircleShape,
            color = AlaktraCard,
            border = BorderStroke(1.dp, AlaktraBorder),
            modifier = Modifier
                .size(48.dp)
                .testTag("profile_back_button")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = AlaktraTextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = AlaktraCard,
            border = BorderStroke(1.dp, AlaktraBorder),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                Text(
                    text = "Profile & Account",
                    color = AlaktraTextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ProfileSummaryCard(
    user: User?,
    isUpdatingAvatar: Boolean,
    onClick: () -> Unit
) {
    val displayName = user?.name?.ifBlank { user.username } ?: "Music Enthusiast"
    val handle = "@${user?.username ?: "listener"}"
    val emailText = user?.email?.takeIf { it.isNotBlank() } ?: "Tap to edit profile"

    Surface(
        onClick = onClick,
        enabled = !isUpdatingAvatar,
        shape = RoundedCornerShape(20.dp),
        color = AlaktraCard,
        border = BorderStroke(1.dp, AlaktraBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("profile_avatar_button")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                UserAvatar(
                    avatarUrl = user?.avatarUrl,
                    size = 112.dp,
                    iconSize = 52.dp,
                    borderWidth = 1.5.dp,
                    shape = RoundedCornerShape(20.dp),
                    defaultFallbackToFirstPreset = true,
                    contentDescription = "Avatar"
                )
                if (isUpdatingAvatar) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(112.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                    ) {
                        CircularProgressIndicator(
                            color = AlaktraMint,
                            modifier = Modifier.size(30.dp),
                            strokeWidth = 2.5.dp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Full Name Pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = AlaktraCardElevated,
                    border = BorderStroke(1.dp, AlaktraBorder.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = displayName,
                        color = AlaktraTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }

                // @username Pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = AlaktraCardElevated,
                    border = BorderStroke(1.dp, AlaktraBorder.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = handle,
                        color = AlaktraTextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                // Email + Edit Cue Pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = AlaktraCardElevated,
                    border = BorderStroke(1.dp, AlaktraBorder.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 12.dp, top = 6.dp, bottom = 6.dp)
                    ) {
                        Text(
                            text = emailText,
                            color = AlaktraTextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit Profile",
                            tint = AlaktraMint,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SoundCapsuleSplitCard(
    monthAbbrev: String,
    monthFullName: String,
    totalMinutes: Int,
    topArtistName: String?,
    topSongName: String?,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = AlaktraCard,
        border = BorderStroke(1.dp, AlaktraBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("profile_sound_capsule_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(0.78f)
                    .padding(horizontal = 10.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = monthAbbrev,
                    color = AlaktraTextPrimary,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = monthFullName,
                    color = AlaktraTextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(vertical = 16.dp)
                    .width(1.dp)
                    .background(AlaktraBorder)
            )

            Column(
                modifier = Modifier
                    .weight(1.32f)
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "$totalMinutes min",
                    color = AlaktraMint,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Top Artist Pellet
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = AlaktraCardElevated,
                        border = BorderStroke(1.dp, AlaktraMint.copy(alpha = 0.35f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "Top Artist",
                                tint = AlaktraMint,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = topArtistName ?: "No artist",
                                color = if (topArtistName != null) AlaktraTextPrimary else AlaktraTextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Top Song Pellet
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = AlaktraCardElevated,
                        border = BorderStroke(1.dp, AlaktraMint.copy(alpha = 0.35f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = "Top Song",
                                tint = AlaktraMint,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = topSongName ?: "No song",
                                color = if (topSongName != null) AlaktraTextPrimary else AlaktraTextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerEditingCard(
    serverUrl: String,
    isConnected: Boolean?,
    isCheckingConnection: Boolean,
    onEditServer: () -> Unit,
    onPingServer: () -> Unit
) {
    val statusColor = when {
        isCheckingConnection -> StatusAmber
        isConnected == true -> AlaktraMint
        isConnected == false -> DangerRed
        else -> StatusAmber
    }
    val statusLabel = when {
        isCheckingConnection -> "Checking"
        isConnected == true -> "Live"
        isConnected == false -> "Offline"
        else -> "Checking"
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = AlaktraCard,
        border = BorderStroke(1.dp, AlaktraBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = statusLabel,
                    color = statusColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(10.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = AlaktraCardElevated,
                    border = BorderStroke(1.dp, AlaktraBorder)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "SERVER EDITING",
                            color = AlaktraTextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onEditServer,
                    shape = RoundedCornerShape(50),
                    color = AlaktraSurface,
                    border = BorderStroke(1.dp, AlaktraBorder),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = serverUrl,
                            color = AlaktraTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    onClick = onPingServer,
                    enabled = !isCheckingConnection,
                    shape = CircleShape,
                    color = if (isCheckingConnection) AlaktraMint.copy(alpha = 0.2f) else AlaktraMint,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        if (isCheckingConnection) {
                            CircularProgressIndicator(
                                color = AlaktraMint,
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Ping Server",
                                tint = Color(0xFF041C12),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PushNotificationsCard(
    notificationsEnabled: Boolean,
    showBackgroundHint: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onOpenBackgroundHelp: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = AlaktraCard,
        border = BorderStroke(1.dp, AlaktraBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (notificationsEnabled) AlaktraMint.copy(alpha = 0.14f) else StatusAmber.copy(alpha = 0.14f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = if (notificationsEnabled) AlaktraMint else StatusAmber,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Push Notifications",
                            color = AlaktraTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (notificationsEnabled) "Alerts allowed" else "Blocked in Android settings",
                            color = if (notificationsEnabled) AlaktraMint else StatusAmber,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Surface(
                    onClick = onOpenNotificationSettings,
                    shape = CircleShape,
                    color = AlaktraCardElevated,
                    border = BorderStroke(1.dp, AlaktraBorder),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("notifications_settings_button")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Notification Settings",
                            tint = AlaktraTextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Surface(
                onClick = onOpenBackgroundHelp,
                shape = RoundedCornerShape(50),
                color = AlaktraCardElevated,
                border = BorderStroke(1.dp, AlaktraBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("background_delivery_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = if (showBackgroundHint) {
                            "Fix Closed-App Delivery (Autostart)"
                        } else {
                            "Background Delivery Settings"
                        },
                        color = AlaktraMint,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageSummaryCard(
    audioCacheBytes: Long,
    cacheCapMb: Int,
    totalCapBytes: Long,
    onChangeCap: () -> Unit,
    onClearCache: () -> Unit
) {
    val currentMb = audioCacheBytes / (1024f * 1024f)
    val activeCapStr = AudioCache.formatCapMb(cacheCapMb)
    val progress = if (totalCapBytes > 0L) {
        (audioCacheBytes.toFloat() / totalCapBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = AlaktraCard,
        border = BorderStroke(1.dp, AlaktraBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    onClick = onChangeCap,
                    shape = RoundedCornerShape(50),
                    color = AlaktraCardElevated,
                    border = BorderStroke(1.dp, AlaktraBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("change_cache_cap_button")
                ) {
                    Text(
                        text = activeCapStr,
                        color = AlaktraTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = AlaktraCardElevated,
                    border = BorderStroke(1.dp, AlaktraBorder)
                ) {
                    Text(
                        text = "Storage",
                        color = AlaktraTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                    )
                }

                Surface(
                    onClick = onClearCache,
                    shape = RoundedCornerShape(50),
                    color = AlaktraCardElevated,
                    border = BorderStroke(1.dp, AlaktraBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("clear_storage_cache_button")
                ) {
                    Text(
                        text = "Clear",
                        color = AlaktraMint,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50)),
                color = AlaktraMint,
                trackColor = AlaktraSurface
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = String.format(Locale.US, "%.1f MB / %s", currentMb, activeCapStr),
                color = AlaktraTextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun AccountActionSection(
    onDeleteAccount: () -> Unit,
    onLogout: () -> Unit,
    onChangePassword: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onDeleteAccount,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.5.dp, DangerRed),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = DangerRed.copy(alpha = 0.08f),
                    contentColor = DangerRed
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("delete_account_button")
            ) {
                Text(
                    text = "DELETE",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }

            Button(
                onClick = onLogout,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DangerDarkFill,
                    contentColor = DangerSoftText
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("logout_button")
            ) {
                Text(
                    text = "LOGOUT",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }
        }

        Surface(
            onClick = onChangePassword,
            shape = RoundedCornerShape(50),
            color = AlaktraCard,
            border = BorderStroke(1.dp, AlaktraBorder),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("change_password_button")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 13.dp)
            ) {
                Text(
                    text = "Change Password",
                    color = AlaktraTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = AlaktraTextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun UnifiedEditProfileDialog(
    user: User?,
    pendingPresetId: String?,
    isUpdatingAvatar: Boolean,
    avatarError: String?,
    onPickPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onSelectPreset: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (name: String, username: String, onComplete: (error: String?) -> Unit) -> Unit
) {
    var newName by remember(user?.id) { mutableStateOf(user?.name ?: "") }
    var newUsername by remember(user?.id) { mutableStateOf(user?.username ?: "") }
    var isSavingProfile by remember { mutableStateOf(false) }
    var profileError by remember { mutableStateOf<String?>(null) }

    val isBusy = isSavingProfile || isUpdatingAvatar
    val previewAvatarUrl = pendingPresetId ?: user?.avatarUrl
    val hasCustomPhoto = pendingPresetId == null && isRemoteOrFileAvatar(user?.avatarUrl)
    val activePresetId = pendingPresetId ?: user?.avatarUrl

    Dialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = AlaktraCard,
            border = BorderStroke(1.dp, AlaktraBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Text(
                    text = "Edit Profile",
                    color = AlaktraTextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Two-column layout matching wireframe: Left Avatar + Update Photo, Right Inputs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.width(108.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            UserAvatar(
                                avatarUrl = previewAvatarUrl,
                                size = 104.dp,
                                iconSize = 46.dp,
                                borderWidth = 1.5.dp,
                                shape = RoundedCornerShape(18.dp),
                                defaultFallbackToFirstPreset = true,
                                contentDescription = "Profile Avatar Preview"
                            )
                            if (isUpdatingAvatar) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(104.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(Color.Black.copy(alpha = 0.55f))
                                ) {
                                    CircularProgressIndicator(
                                        color = AlaktraMint,
                                        modifier = Modifier.size(26.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Button(
                            onClick = onPickPhoto,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AlaktraMint,
                                contentColor = Color(0xFF041C12)
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 42.dp)
                                .testTag("upload_avatar_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Update Photo",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (hasCustomPhoto) {
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(
                                onClick = onRemovePhoto,
                                enabled = !isBusy,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .testTag("remove_avatar_photo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = null,
                                    tint = DangerRed,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Remove",
                                    color = DangerRed,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = {
                                newName = it
                                profileError = null
                            },
                            label = { Text("Full Name", fontSize = 12.sp) },
                            singleLine = true,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = AlaktraTextPrimary,
                                unfocusedTextColor = AlaktraTextPrimary,
                                focusedContainerColor = AlaktraCardElevated,
                                unfocusedContainerColor = AlaktraCardElevated,
                                focusedBorderColor = AlaktraMint,
                                unfocusedBorderColor = AlaktraBorder,
                                focusedLabelColor = AlaktraMint,
                                unfocusedLabelColor = AlaktraTextSecondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_profile_name_input")
                        )

                        OutlinedTextField(
                            value = newUsername,
                            onValueChange = {
                                newUsername = it.filter { ch -> !ch.isWhitespace() }
                                profileError = null
                            },
                            label = { Text("@username", fontSize = 12.sp) },
                            prefix = { Text("@", color = AlaktraMint) },
                            singleLine = true,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = AlaktraTextPrimary,
                                unfocusedTextColor = AlaktraTextPrimary,
                                focusedContainerColor = AlaktraCardElevated,
                                unfocusedContainerColor = AlaktraCardElevated,
                                focusedBorderColor = AlaktraMint,
                                unfocusedBorderColor = AlaktraBorder,
                                focusedLabelColor = AlaktraMint,
                                unfocusedLabelColor = AlaktraTextSecondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_profile_username_input")
                        )

                        // Read-only Email Pill
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = AlaktraSurface,
                            border = BorderStroke(1.dp, AlaktraBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Email",
                                        color = AlaktraTextMuted,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = user?.email?.takeIf { it.isNotBlank() } ?: "No email linked",
                                        color = AlaktraTextSecondary,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "Email is read-only",
                                    tint = AlaktraTextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Music Persona Icon",
                    color = AlaktraTextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(8.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(AVATAR_PRESETS) { preset ->
                        val isSelected = preset.id == activePresetId
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(64.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) AlaktraSurface else Color.Transparent)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) AlaktraMint else AlaktraBorder,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable(enabled = !isBusy) {
                                    onSelectPreset(preset.id)
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp)
                                .testTag("avatar_preset_${preset.id}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Brush.linearGradient(preset.colors))
                            ) {
                                Icon(
                                    imageVector = preset.icon,
                                    contentDescription = preset.name,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = preset.name,
                                fontSize = 9.sp,
                                color = if (isSelected) AlaktraMint else AlaktraTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                val displayError = profileError ?: avatarError
                if (displayError != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = displayError,
                        color = DangerRed,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isBusy,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Cancel", color = AlaktraTextSecondary)
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Button(
                        onClick = {
                            isSavingProfile = true
                            profileError = null
                            onSave(newName, newUsername) { error ->
                                isSavingProfile = false
                                profileError = error
                            }
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AlaktraMint,
                            contentColor = Color(0xFF041C12)
                        ),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("edit_profile_save_button")
                    ) {
                        if (isSavingProfile) {
                            CircularProgressIndicator(
                                color = Color(0xFF041C12),
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Save", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChangePasswordDialog(
    onDismiss: () -> Unit,
    onSubmit: (currentPass: String, newPass: String, confirmPass: String, onError: (String) -> Unit) -> Unit
) {
    var currentPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    var currentPassVisible by remember { mutableStateOf(false) }
    var newPassVisible by remember { mutableStateOf(false) }
    var confirmPassVisible by remember { mutableStateOf(false) }
    var isUpdatingPassword by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isUpdatingPassword) onDismiss() },
        containerColor = AlaktraCard,
        title = { Text("Change Password", color = AlaktraTextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    text = "Enter your current password and choose a new one:",
                    style = MaterialTheme.typography.bodySmall,
                    color = AlaktraTextSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = currentPass,
                    onValueChange = {
                        currentPass = it
                        errorMessage = null
                    },
                    label = { Text("Current Password") },
                    singleLine = true,
                    enabled = !isUpdatingPassword,
                    visualTransformation = if (currentPassVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { currentPassVisible = !currentPassVisible }) {
                            Icon(
                                imageVector = if (currentPassVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (currentPassVisible) "Hide password" else "Show password",
                                tint = AlaktraTextMuted
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = AlaktraTextPrimary,
                        unfocusedTextColor = AlaktraTextPrimary,
                        focusedBorderColor = AlaktraMint,
                        unfocusedBorderColor = AlaktraBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("change_password_current_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = newPass,
                    onValueChange = {
                        newPass = it
                        errorMessage = null
                    },
                    label = { Text("New Password (min 6 characters)") },
                    singleLine = true,
                    enabled = !isUpdatingPassword,
                    visualTransformation = if (newPassVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { newPassVisible = !newPassVisible }) {
                            Icon(
                                imageVector = if (newPassVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (newPassVisible) "Hide password" else "Show password",
                                tint = AlaktraTextMuted
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = AlaktraTextPrimary,
                        unfocusedTextColor = AlaktraTextPrimary,
                        focusedBorderColor = AlaktraMint,
                        unfocusedBorderColor = AlaktraBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("change_password_new_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = confirmPass,
                    onValueChange = {
                        confirmPass = it
                        errorMessage = null
                    },
                    label = { Text("Confirm New Password") },
                    singleLine = true,
                    enabled = !isUpdatingPassword,
                    visualTransformation = if (confirmPassVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { confirmPassVisible = !confirmPassVisible }) {
                            Icon(
                                imageVector = if (confirmPassVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (confirmPassVisible) "Hide password" else "Show password",
                                tint = AlaktraTextMuted
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = AlaktraTextPrimary,
                        unfocusedTextColor = AlaktraTextPrimary,
                        focusedBorderColor = AlaktraMint,
                        unfocusedBorderColor = AlaktraBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("change_password_confirm_input")
                )

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMessage!!,
                        color = DangerRed,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        currentPass.isBlank() -> errorMessage = "Please enter your current password"
                        newPass.length < 6 -> errorMessage = "New password must be at least 6 characters"
                        newPass != confirmPass -> errorMessage = "New passwords do not match"
                        newPass == currentPass -> errorMessage = "New password must be different from your current password"
                        else -> {
                            isUpdatingPassword = true
                            errorMessage = null
                            onSubmit(currentPass, newPass, confirmPass) { err ->
                                isUpdatingPassword = false
                                errorMessage = err
                            }
                        }
                    }
                },
                enabled = !isUpdatingPassword,
                colors = ButtonDefaults.buttonColors(containerColor = AlaktraMint, contentColor = Color(0xFF041C12)),
                modifier = Modifier.testTag("change_password_submit_button")
            ) {
                if (isUpdatingPassword) {
                    CircularProgressIndicator(
                        color = Color(0xFF041C12),
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("Update", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isUpdatingPassword
            ) {
                Text("Cancel", color = AlaktraTextSecondary)
            }
        }
    )
}

@Composable
private fun DeleteAccountDialog(
    onDismiss: () -> Unit,
    onConfirmDelete: (password: String, onError: (String) -> Unit) -> Unit
) {
    var confirmPassword by remember { mutableStateOf("") }
    var confirmPasswordVisible by remember { mutableStateOf(false) }
    var isDeletingAccount by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isDeletingAccount) onDismiss() },
        containerColor = AlaktraCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = DangerRed)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Delete Account?", color = DangerRed, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column {
                Text(
                    text = "This action is permanent and cannot be undone.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = AlaktraTextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Your account, playlists, listening history, profile picture, and synced data will be permanently deleted from the server and this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AlaktraTextSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        deleteError = null
                    },
                    label = { Text("Confirm Password") },
                    singleLine = true,
                    enabled = !isDeletingAccount,
                    visualTransformation = if (confirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { confirmPasswordVisible = !confirmPasswordVisible }) {
                            Icon(
                                imageVector = if (confirmPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (confirmPasswordVisible) "Hide password" else "Show password",
                                tint = AlaktraTextMuted
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = AlaktraTextPrimary,
                        unfocusedTextColor = AlaktraTextPrimary,
                        focusedBorderColor = DangerRed,
                        unfocusedBorderColor = AlaktraBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delete_account_password_input")
                )
                if (deleteError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = deleteError!!,
                        color = DangerRed,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (confirmPassword.isBlank()) {
                        deleteError = "Please enter your password to confirm"
                        return@Button
                    }
                    isDeletingAccount = true
                    deleteError = null
                    onConfirmDelete(confirmPassword) { err ->
                        isDeletingAccount = false
                        deleteError = err
                    }
                },
                enabled = !isDeletingAccount,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626), contentColor = Color.White),
                modifier = Modifier.testTag("confirm_delete_account_button")
            ) {
                if (isDeletingAccount) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("Delete Everything", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isDeletingAccount
            ) {
                Text("Cancel", color = AlaktraTextSecondary)
            }
        }
    )
}

@Composable
private fun ServerConfigDialog(
    initialUrl: String,
    onDismiss: () -> Unit,
    onTestUrl: suspend (String) -> Boolean,
    onSaveUrl: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var tempUrl by remember { mutableStateOf(initialUrl) }
    var pingResult by remember { mutableStateOf<String?>(null) }
    var isPinging by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AlaktraCard,
        title = { Text("Server URL / Domain", color = AlaktraTextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    text = "Enter the server domain or URL (e.g. https://api.alaktracare.in):",
                    style = MaterialTheme.typography.bodySmall,
                    color = AlaktraTextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = tempUrl,
                    onValueChange = {
                        tempUrl = it
                        pingResult = null
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = AlaktraTextPrimary,
                        unfocusedTextColor = AlaktraTextPrimary,
                        focusedBorderColor = AlaktraMint,
                        unfocusedBorderColor = AlaktraBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            tempUrl = AuthPreferences.DEFAULT_SERVER_URL
                            pingResult = null
                        }
                    ) {
                        Text("Reset Default", color = AlaktraTextSecondary, fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                isPinging = true
                                val ok = onTestUrl(tempUrl)
                                isPinging = false
                                pingResult = if (ok) "Success! Server is reachable." else "Failed. Cannot reach $tempUrl"
                            }
                        },
                        enabled = !isPinging,
                        colors = ButtonDefaults.buttonColors(containerColor = AlaktraSurface),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        if (isPinging) {
                            CircularProgressIndicator(color = AlaktraMint, modifier = Modifier.size(14.dp))
                        } else {
                            Text("Test Connection", color = AlaktraMint, fontSize = 12.sp)
                        }
                    }
                }

                if (pingResult != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = pingResult!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (pingResult!!.startsWith("Success")) AlaktraMint else DangerRed
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = tempUrl.trim()
                    if (trimmed.isNotBlank()) {
                        onSaveUrl(trimmed)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = AlaktraMint, contentColor = Color(0xFF041C12))
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = AlaktraTextSecondary)
            }
        }
    )
}

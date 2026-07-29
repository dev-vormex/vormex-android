package com.kyant.backdrop.catalog

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.kyant.backdrop.catalog.network.ChatSocketManager
import com.kyant.backdrop.catalog.network.GroupSocketManager
import com.kyant.backdrop.catalog.ads.VormexAdsManager
import com.kyant.backdrop.catalog.data.ChatMutePreferences
import com.kyant.backdrop.catalog.data.SettingsPreferences
import com.kyant.backdrop.catalog.deeplink.VormexDeepLinks
import com.kyant.backdrop.catalog.notifications.MessageNotificationManager
import com.kyant.backdrop.catalog.notifications.PushTokenRegistrar
import com.kyant.backdrop.catalog.notifications.VormexMessagingService
import com.kyant.backdrop.catalog.onboarding.AppRoot
import com.kyant.backdrop.catalog.payments.PremiumCheckoutManager
import com.kyant.backdrop.catalog.ui.ProvideVormexFontFamily
import com.kyant.backdrop.catalog.recommendation.telemetry.RecommendationTelemetryWorker
import com.google.firebase.messaging.FirebaseMessaging

/**
 * Deep link navigation state from push notifications
 */
data class NotificationDeepLink(
    val action: String,
    val userId: String? = null,
    val connectionId: String? = null,
    val postId: String? = null,
    val reelId: String? = null,
    val commentId: String? = null,
    val parentCommentId: String? = null,
    val conversationId: String? = null,
    val groupId: String? = null,
    val hackathonId: String? = null,
    val hackathonTeamId: String? = null,
    val hackathonApplicationId: String? = null,
    val groupInviteCode: String? = null,
    val referralCode: String? = null,
    val authMode: String? = null,
    val tab: String? = null,
    val githubStatus: String? = null,
    val githubMessage: String? = null
)

class MainActivity : ComponentActivity() {
    
    companion object {
        private const val TAG = "MainActivity"
        @Volatile
        var isInForeground: Boolean = false
    }
    
    // Deep link state that can be consumed by composables
    var pendingDeepLink by mutableStateOf<NotificationDeepLink?>(null)
        private set
    
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            Log.d(TAG, "Notification permission granted")
            initializeFirebaseMessaging()
        } else {
            Log.d(TAG, "Notification permission denied")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        preferSmoothDisplayRefreshRate()

        // Handle initial intent (e.g., app launched from notification)
        handleIntent(intent)

        setContent {
            val isLightTheme = !isSystemInDarkTheme()
            val fontFamilyKey by SettingsPreferences.fontFamily(this@MainActivity)
                .collectAsState(initial = SettingsPreferences.FONT_FAMILY_SYSTEM)

            ProvideVormexFontFamily(fontFamilyKey) {
                CompositionLocalProvider(
                    LocalIndication provides ripple(color = if (isLightTheme) Color.Black else Color.White)
                ) {
                    AppRoot(
                        initialDeepLink = pendingDeepLink,
                        onDeepLinkConsumed = { pendingDeepLink = null }
                    )
                }
            }
        }

        window.decorView.post {
            // Defer non-visual startup work until after the first frame has a chance to draw.
            setupLocalNotifications()
            requestNotificationPermission()
            VormexAdsManager.requestConsentAndInitialize(this)
            PremiumCheckoutManager.preload(applicationContext)
        }
    }

    private fun preferSmoothDisplayRefreshRate() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return

        @Suppress("DEPRECATION")
        val highestRefreshRate = windowManager.defaultDisplay.supportedModes
            .maxOfOrNull { it.refreshRate }
            ?.takeIf { it > 60f }
            ?: return

        window.attributes = window.attributes.apply {
            preferredRefreshRate = highestRefreshRate
        }
    }
    
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        isInForeground = true
    }

    override fun onStop() {
        isInForeground = false
        RecommendationTelemetryWorker.enqueue(applicationContext, immediate = true)
        super.onStop()
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return

        if (intent.getBooleanExtra("open_crossed_paths", false)) {
            pendingDeepLink = NotificationDeepLink(action = "crossed_paths")
            return
        }

        intent.data?.let { uri ->
            VormexDeepLinks.parse(uri)?.let { deepLink ->
                pendingDeepLink = deepLink
                return
            }

            if (uri.path?.contains("agent", ignoreCase = true) == true) {
                pendingDeepLink = NotificationDeepLink(action = "ai_agent")
                return
            }
            val mode = uri.getQueryParameter("mode")
            val ref = uri.getQueryParameter("ref")
            if (!mode.isNullOrBlank() || !ref.isNullOrBlank()) {
                pendingDeepLink = NotificationDeepLink(
                    action = "auth_flow",
                    referralCode = ref,
                    authMode = mode
                )
                return
            }
        }
        
        val action = intent.getStringExtra(VormexMessagingService.EXTRA_ACTION)
        if (action != null) {
            val userId = intent.getStringExtra(VormexMessagingService.EXTRA_USER_ID)
            val connectionId = intent.getStringExtra(VormexMessagingService.EXTRA_CONNECTION_ID)
            val postId = intent.getStringExtra(VormexMessagingService.EXTRA_POST_ID)
            val reelId = intent.getStringExtra(VormexMessagingService.EXTRA_REEL_ID)
            val commentId = intent.getStringExtra(VormexMessagingService.EXTRA_COMMENT_ID)
            val parentCommentId = intent.getStringExtra(VormexMessagingService.EXTRA_PARENT_COMMENT_ID)
            val conversationId = intent.getStringExtra(VormexMessagingService.EXTRA_CONVERSATION_ID)
            val groupId = intent.getStringExtra(VormexMessagingService.EXTRA_GROUP_ID)
            val tab = intent.getStringExtra(VormexMessagingService.EXTRA_TAB)
            val hackathonId = intent.getStringExtra(VormexMessagingService.EXTRA_HACKATHON_ID)
            val hackathonTeamId = intent.getStringExtra(VormexMessagingService.EXTRA_HACKATHON_TEAM_ID)
            val hackathonApplicationId =
                intent.getStringExtra(VormexMessagingService.EXTRA_HACKATHON_APPLICATION_ID)
            
            Log.d(TAG, "Handling deep link: action=$action, userId=$userId, postId=$postId, reelId=$reelId, commentId=$commentId, conversationId=$conversationId, groupId=$groupId")
            
            pendingDeepLink = NotificationDeepLink(
                action = action,
                userId = userId,
                connectionId = connectionId,
                postId = postId,
                reelId = reelId,
                commentId = commentId,
                parentCommentId = parentCommentId,
                conversationId = conversationId,
                groupId = groupId,
                hackathonId = hackathonId,
                hackathonTeamId = hackathonTeamId,
                hackathonApplicationId = hackathonApplicationId,
                tab = tab
            )
        }
    }
    
    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permissionPrefs = getSharedPreferences("notification_permission", MODE_PRIVATE)
            val alreadyRequested = permissionPrefs.getBoolean("requested_once", false)
            when {
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED -> {
                    // Permission already granted
                    initializeFirebaseMessaging()
                }
                shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) -> {
                    initializeFirebaseMessaging()
                }
                !alreadyRequested -> {
                    permissionPrefs.edit().putBoolean("requested_once", true).apply()
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                else -> initializeFirebaseMessaging()
            }
        } else {
            // For Android 12 and below, no runtime permission needed
            initializeFirebaseMessaging()
        }
    }

    private fun initializeFirebaseMessaging() {
        try {
            // Subscribe to general announcements topic
            FirebaseMessaging.getInstance().subscribeToTopic("announcements")
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        Log.d(TAG, "Subscribed to announcements topic")
                    }
                }
                
            Log.d(TAG, "Firebase Messaging initialized")
        } catch (e: Exception) {
            Log.e(TAG, "Firebase Messaging initialization failed - check google-services.json", e)
        }
    }
    
    private fun setupLocalNotifications() {
        VormexMessagingService.createNotificationChannels(this)

        ChatSocketManager.setNotificationCallback { senderName, messageContent, data ->
            if (!isInForeground) {
                Log.d(TAG, "🔕 Skipping socket notification while app is backgrounded")
                return@setNotificationCallback
            }

            val convId = data["conversationId"].orEmpty()
            if (convId.isNotBlank() && ChatSocketManager.activeConversationId == convId) {
                Log.d(TAG, "Skipping socket notification because this conversation is open: $convId")
                MessageNotificationManager.clearConversationNotification(this, convId)
                return@setNotificationCallback
            }

            if (convId.isNotBlank() && ChatMutePreferences.isMuted(this, convId)) {
                Log.d(TAG, "🔕 Skipping socket notification — conversation muted: $convId")
                return@setNotificationCallback
            }

            Log.d(TAG, "🔔 Local notification: $senderName - $messageContent")
            MessageNotificationManager.showMessageNotification(
                context = this,
                senderName = senderName,
                messageContent = messageContent,
                senderImageUrl = data["senderImage"],
                conversationId = data["conversationId"] ?: "",
                senderId = data["user_id"] ?: ""
            )
        }

        GroupSocketManager.setNotificationCallback { groupName, messageContent, data ->
            if (!isInForeground) {
                Log.d(TAG, "🔕 Skipping group socket notification while app is backgrounded")
                return@setNotificationCallback
            }

            val groupId = data["groupId"].orEmpty()
            val muteKey = MessageNotificationManager.groupNotificationKey(groupId)
            if (groupId.isNotBlank() && ChatMutePreferences.isMuted(this, muteKey)) {
                Log.d(TAG, "🔕 Skipping group socket notification — group muted: $groupId")
                return@setNotificationCallback
            }

            Log.d(TAG, "🔔 Local group notification: $groupName - $messageContent")
            MessageNotificationManager.showGroupMessageNotification(
                context = this,
                groupName = groupName,
                groupImageUrl = data["groupImage"],
                senderName = data["senderName"] ?: "Someone",
                messageContent = messageContent,
                senderImageUrl = data["senderImage"],
                groupId = groupId,
                senderId = data["senderId"] ?: ""
            )
        }
    }
}

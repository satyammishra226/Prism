package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.LocalPrismStore
import com.example.data.Post
import com.example.data.PrismRepository
import com.example.data.Profile
import com.example.data.StoryGroup
import com.example.ui.PrismViewModel
import com.example.ui.screens.AccountSheet
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.CreateScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HomeFeedScreen
import com.example.ui.screens.MessagesInboxScreen
import com.example.ui.screens.PostDetailSheet
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.StoryViewerOverlay
import com.example.ui.theme.PrismCoral
import com.example.ui.theme.PrismTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PrismTheme {
                PrismAppRoot()
            }
        }
    }
}

private enum class PrismTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME("home", R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
    EXPLORE("explore", R.string.nav_explore, Icons.Filled.Search, Icons.Outlined.Search),
    CREATE("create", R.string.nav_create, Icons.Filled.AddBox, Icons.Outlined.AddBox),
    MESSAGES("messages", R.string.nav_messages, Icons.AutoMirrored.Filled.Chat, Icons.AutoMirrored.Outlined.Chat),
    PROFILE("profile", R.string.nav_profile, Icons.Filled.Person, Icons.Outlined.Person),
}

@Composable
private fun PrismAppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    // No mandatory sign-in gate:
    // - Signed out: runs purely on-device via LocalPrismStore (ZERO unauthenticated Firestore calls).
    // - Signed in with Google: switches seamlessly to live multi-user Firestore sync.
    val sessionKey = currentUser?.uid?.let { "cloud_$it" } ?: "local_device"
    key(sessionKey) {
        PrismMainShell(
            sessionKey = sessionKey,
            currentUser = currentUser,
            onGoogleAuthSuccess = { currentUser = Firebase.auth.currentUser },
            onSignedOut = { currentUser = null },
        )
    }
}

@Composable
private fun PrismMainShell(
    sessionKey: String,
    currentUser: FirebaseUser?,
    onGoogleAuthSuccess: () -> Unit,
    onSignedOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: PrismViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val localStore = LocalPrismStore(app)
                val repo = if (currentUser != null) {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    PrismRepository(FirebaseFirestore.getInstance(databaseId))
                } else {
                    null
                }
                PrismViewModel(repo, currentUser, localStore)
            }
        },
    )

    val activeUserId by viewModel.activeUserIdFlow.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadMessagesCount.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val profilesMap by viewModel.profilesMap.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeToast()
        }
    }

    var currentTab by remember { mutableStateOf(PrismTab.HOME) }
    var createInitialStory by remember { mutableStateOf(false) }
    var viewedProfileUserId by remember { mutableStateOf<String?>(null) }
    var activeChatPeer by remember { mutableStateOf<Profile?>(null) }
    var activeStoryGroup by remember { mutableStateOf<StoryGroup?>(null) }
    var activePostDetail by remember { mutableStateOf<Post?>(null) }
    var showAccountSheet by remember { mutableStateOf(false) }

    if (currentTab != PrismTab.HOME && viewedProfileUserId == null && activeChatPeer == null && activeStoryGroup == null) {
        BackHandler { currentTab = PrismTab.HOME }
    }

    val openProfile: (String) -> Unit = { uid ->
        if (uid == activeUserId) {
            viewedProfileUserId = null
            activeChatPeer = null
            currentTab = PrismTab.PROFILE
        } else {
            activeChatPeer = null
            viewedProfileUserId = uid
        }
    }

    val openChat: (Profile) -> Unit = { peer ->
        if (peer.userId != activeUserId) {
            viewedProfileUserId = null
            activeChatPeer = peer
        }
    }

    val handleSignOut: () -> Unit = {
        signOutUser(
            credentialManager = credentialManager,
            scope = scope,
            onSignOutComplete = onSignedOut,
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        val mainContent: @Composable (Modifier) -> Unit = { modifier ->
            Box(modifier = modifier.fillMaxSize()) {
                when {
                    activeChatPeer != null -> ChatDetailScreen(
                        peer = activeChatPeer!!,
                        viewModel = viewModel,
                        onBack = { activeChatPeer = null },
                        onOpenProfile = openProfile,
                    )
                    viewedProfileUserId != null -> ProfileScreen(
                        userId = viewedProfileUserId!!,
                        viewModel = viewModel,
                        showBackButton = true,
                        onBack = { viewedProfileUserId = null },
                        onOpenPost = { activePostDetail = it },
                        onOpenStory = { activeStoryGroup = it },
                        onOpenProfile = openProfile,
                        onMessageUser = openChat,
                        onSignOut = handleSignOut,
                        onOpenAccounts = { showAccountSheet = true },
                    )
                    else -> when (currentTab) {
                        PrismTab.HOME -> HomeFeedScreen(
                            viewModel = viewModel,
                            onOpenStoryGroup = { activeStoryGroup = it },
                            onOpenCreatePost = {
                                createInitialStory = false
                                currentTab = PrismTab.CREATE
                            },
                            onOpenCreateStory = {
                                createInitialStory = true
                                currentTab = PrismTab.CREATE
                            },
                            onOpenProfile = openProfile,
                            onOpenComments = { activePostDetail = it },
                            onOpenMessages = { currentTab = PrismTab.MESSAGES },
                            onMessageCreator = openChat,
                            onOpenAccounts = { showAccountSheet = true },
                        )
                        PrismTab.EXPLORE -> ExploreScreen(
                            viewModel = viewModel,
                            onOpenProfile = openProfile,
                            onOpenPost = { activePostDetail = it },
                        )
                        PrismTab.CREATE -> CreateScreen(
                            viewModel = viewModel,
                            initialStoryMode = createInitialStory,
                            onPublished = {
                                createInitialStory = false
                                currentTab = PrismTab.HOME
                            },
                        )
                        PrismTab.MESSAGES -> MessagesInboxScreen(
                            viewModel = viewModel,
                            onOpenChat = openChat,
                        )
                        PrismTab.PROFILE -> ProfileScreen(
                            userId = activeUserId,
                            viewModel = viewModel,
                            showBackButton = false,
                            onBack = {},
                            onOpenPost = { activePostDetail = it },
                            onOpenStory = { activeStoryGroup = it },
                            onOpenProfile = openProfile,
                            onMessageUser = openChat,
                            onSignOut = handleSignOut,
                            onOpenAccounts = { showAccountSheet = true },
                        )
                    }
                }
            }
        }

        val showNavChrome = activeChatPeer == null && activeStoryGroup == null

        if (useRail) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.statusBars,
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .windowInsetsPadding(WindowInsets.navigationBars),
                ) {
                    if (showNavChrome) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight(),
                        ) {
                            PrismTab.entries.forEach { tab ->
                                val selected = currentTab == tab && viewedProfileUserId == null
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        viewedProfileUserId = null
                                        if (tab == PrismTab.CREATE) createInitialStory = false
                                        currentTab = tab
                                    },
                                    icon = {
                                        NavIconWithBadge(
                                            tab = tab,
                                            selected = selected,
                                            unreadCount = unreadCount,
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = PrismCoral,
                                        selectedTextColor = PrismCoral,
                                        indicatorColor = PrismCoral.copy(alpha = 0.14f),
                                    ),
                                    modifier = Modifier.testTag("nav_${tab.route}"),
                                )
                            }
                        }
                    }
                    mainContent(Modifier.weight(1f))
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.statusBars,
                bottomBar = {
                    if (showNavChrome) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            thickness = 0.6.dp,
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            PrismTab.entries.forEach { tab ->
                                val selected = currentTab == tab && viewedProfileUserId == null
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        viewedProfileUserId = null
                                        if (tab == PrismTab.CREATE) createInitialStory = false
                                        currentTab = tab
                                    },
                                    icon = {
                                        NavIconWithBadge(
                                            tab = tab,
                                            selected = selected,
                                            unreadCount = unreadCount,
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    alwaysShowLabel = false,
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = PrismCoral,
                                        selectedTextColor = PrismCoral,
                                        indicatorColor = PrismCoral.copy(alpha = 0.14f),
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag("nav_${tab.route}"),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                mainContent(Modifier.padding(innerPadding))
            }
        }

        // Full-Screen Story Viewer Overlay
        activeStoryGroup?.let { group ->
            val recipient = profilesMap[group.authorId] ?: Profile(
                id = group.authorId,
                userId = group.authorId,
                username = group.authorUsername,
                displayName = group.authorDisplayName,
                avatarData = group.authorAvatarData,
                avatarUrl = group.authorAvatarUrl,
            )
            StoryViewerOverlay(
                storyGroup = group,
                currentUserId = activeUserId,
                recipientProfile = recipient,
                onMarkViewed = { viewModel.markStoryViewed(it) },
                onReplyToStory = { storyId, preview, text ->
                    viewModel.sendMessage(
                        recipient = recipient,
                        text = text,
                        messageType = "story_reply",
                        storyId = storyId,
                        storyPreview = preview,
                        storyAuthorUsername = group.authorUsername,
                        onSuccess = {
                            viewModel.showToast("Reply sent to @${group.authorUsername}")
                        },
                    )
                },
                onDeleteStory = { storyId ->
                    viewModel.deleteStory(storyId) {
                        activeStoryGroup = null
                    }
                },
                onOpenProfile = openProfile,
                onClose = { activeStoryGroup = null },
            )
        }

        // Post Detail & Comments Modal Sheet
        activePostDetail?.let { post ->
            PostDetailSheet(
                post = post,
                viewModel = viewModel,
                onOpenProfile = openProfile,
                onDismiss = { activePostDetail = null },
            )
        }

        // Local Accounts & Optional Google Cloud Sync Sheet
        if (showAccountSheet) {
            AccountSheet(
                viewModel = viewModel,
                onGoogleAuthSuccess = onGoogleAuthSuccess,
                onDismiss = { showAccountSheet = false },
            )
        }
    }
}

@Composable
private fun NavIconWithBadge(
    tab: PrismTab,
    selected: Boolean,
    unreadCount: Int,
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (tab == PrismTab.MESSAGES && unreadCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = PrismCoral,
                    contentColor = Color.White,
                ) {
                    Text(unreadCount.coerceAtMost(9).toString())
                }
            }
        ) {
            Icon(
                imageVector = icon,
                contentDescription = stringResource(tab.labelRes),
                modifier = Modifier.size(24.dp),
            )
        }
    } else {
        Icon(
            imageVector = icon,
            contentDescription = stringResource(tab.labelRes),
            modifier = Modifier.size(25.dp),
        )
    }
}

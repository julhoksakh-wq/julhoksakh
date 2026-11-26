package com.example

import android.app.Application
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.signOut
import com.example.data.model.LanguageMode
import com.example.data.model.MainDestination
import com.example.data.model.ThemeMode
import com.example.data.model.UiState
import com.example.data.repository.AiRepository
import com.example.data.repository.FirestoreRepository
import com.example.data.repository.LocalImageStore
import com.example.ui.components.HistorySidebarContent
import com.example.ui.components.NebulaScaffoldBackground
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ImageGenScreen
import com.example.ui.screens.SettingsProfileScreen
import com.example.ui.screens.SubscriptionScreen
import com.example.ui.theme.MyAiTheme
import com.example.ui.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure App Check with launch intent before rendering UI or creating ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            AppNavigation()
        }
    }
}

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    var attemptedSilentSignIn by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!attemptedSilentSignIn && Firebase.auth.currentUser == null) {
            attemptedSilentSignIn = true
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        MyAiTheme(themeMode = ThemeMode.NEBULA_DARK) {
            AuthScreen(onAuthSuccess = {})
        }
    } else {
        key(user.uid) {
            AuthenticatedWorkspace(
                user = user,
                onSignOutClick = {
                    signOut(credentialManager = credentialManager, scope = scope)
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedWorkspace(
    user: FirebaseUser,
    onSignOutClick: () -> Unit
) {
    val context = LocalContext.current
    val application = context.applicationContext as Application

    val viewModel: MainViewModel = viewModel(
        key = user.uid,
        factory = remember(user.uid) {
            val dbId = application.getString(R.string.firestore_database_id)
            val firestore = FirebaseFirestore.getInstance(dbId)
            val firestoreRepo = FirestoreRepository(firestore)
            val aiRepo = AiRepository()
            val imageStore = LocalImageStore(application)
            MainViewModel.provideFactory(
                firestoreRepository = firestoreRepo,
                aiRepository = aiRepo,
                localImageStore = imageStore,
                currentUserId = user.uid
            )
        }
    )

    LaunchedEffect(user.uid) {
        viewModel.ensureUserProfile(user)
    }

    val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val generatedImagesState by viewModel.generatedImagesState.collectAsStateWithLifecycle()
    val selectedDestination by viewModel.selectedDestination.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingResponse.collectAsStateWithLifecycle()
    val isSending by viewModel.isSendingMessage.collectAsStateWithLifecycle()
    val chatError by viewModel.chatError.collectAsStateWithLifecycle()
    val sessionLangOverride by viewModel.sessionLanguageOverride.collectAsStateWithLifecycle()
    val attachedBitmap by viewModel.attachedBitmap.collectAsStateWithLifecycle()
    val imageGenState by viewModel.imageGenState.collectAsStateWithLifecycle()
    val cachedBitmaps by viewModel.cachedImageBitmaps.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val userProfile = (userProfileState as? UiState.Success)?.data
    val activeTheme = userProfile?.themeEnum ?: ThemeMode.NEBULA_DARK
    val activeLanguage = sessionLangOverride ?: userProfile?.languageEnum ?: LanguageMode.AUTO

    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    if (selectedDestination != MainDestination.CHAT) {
        BackHandler {
            viewModel.navigateTo(MainDestination.CHAT)
        }
    }

    MyAiTheme(themeMode = activeTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isCompact = maxWidth < 600.dp
            val showPersistentHistory = maxWidth >= 840.dp && selectedDestination == MainDestination.CHAT

            val sidebarContent: @Composable () -> Unit = {
                HistorySidebarContent(
                    conversationsState = conversationsState,
                    activeConversationId = activeConversationId,
                    userProfile = userProfile,
                    onNewChat = {
                        viewModel.startNewChat()
                        coroutineScope.launch { drawerState.close() }
                    },
                    onSelectConversation = { convId ->
                        viewModel.selectConversation(convId)
                        coroutineScope.launch { drawerState.close() }
                    },
                    onRenameConversation = { id, title -> viewModel.renameConversation(id, title) },
                    onDeleteConversation = { id -> viewModel.deleteConversation(id) },
                    onOpenPlans = {
                        viewModel.navigateTo(MainDestination.PLANS)
                        coroutineScope.launch { drawerState.close() }
                    },
                    onOpenSettings = {
                        viewModel.navigateTo(MainDestination.SETTINGS)
                        coroutineScope.launch { drawerState.close() }
                    }
                )
            }

            val mainScaffold: @Composable () -> Unit = {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        if (isCompact) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                MainDestination.entries.forEach { dest ->
                                    val selected = dest == selectedDestination
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.navigateTo(dest) },
                                        icon = {
                                            Icon(
                                                imageVector = destinationIcon(dest, selected),
                                                contentDescription = dest.label
                                            )
                                        },
                                        label = { Text(dest.label) },
                                        modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    NebulaScaffoldBackground(modifier = Modifier.padding(innerPadding)) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (!isCompact) {
                                NavigationRail(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ) {
                                    MainDestination.entries.forEach { dest ->
                                        val selected = dest == selectedDestination
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { viewModel.navigateTo(dest) },
                                            icon = {
                                                Icon(
                                                    imageVector = destinationIcon(dest, selected),
                                                    contentDescription = dest.label
                                                )
                                            },
                                            label = { Text(dest.label) },
                                            modifier = Modifier.testTag("rail_${dest.name.lowercase()}")
                                        )
                                    }
                                }
                                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }

                            if (showPersistentHistory) {
                                Box(
                                    modifier = Modifier
                                        .width(280.dp)
                                        .fillMaxHeight()
                                ) {
                                    sidebarContent()
                                }
                                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }

                            Box(modifier = Modifier.weight(1f)) {
                                when (selectedDestination) {
                                    MainDestination.CHAT -> ChatScreen(
                                        messagesState = messagesState,
                                        userProfile = userProfile,
                                        activeLanguage = activeLanguage,
                                        streamingText = streamingText,
                                        isSending = isSending,
                                        chatError = chatError,
                                        attachedBitmap = attachedBitmap,
                                        showDrawerButton = !showPersistentHistory,
                                        onOpenDrawer = {
                                            coroutineScope.launch { drawerState.open() }
                                        },
                                        onNewChat = { viewModel.startNewChat() },
                                        onSelectLanguage = { viewModel.setSessionLanguage(it) },
                                        onAttachImage = { viewModel.attachImageUri(it) },
                                        onClearAttachment = { viewModel.clearAttachment() },
                                        onSendMessage = { viewModel.sendChatMessage(it) },
                                        onStopGeneration = { viewModel.stopGeneration() },
                                        onRetryError = { prompt -> viewModel.sendChatMessage(prompt) },
                                        onDismissError = { viewModel.clearChatError() },
                                        onOpenPlans = { viewModel.navigateTo(MainDestination.PLANS) },
                                        onCopiedNotice = { msg ->
                                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                        }
                                    )

                                    MainDestination.IMAGINE -> ImageGenScreen(
                                        imageGenState = imageGenState,
                                        galleryState = generatedImagesState,
                                        cachedBitmaps = cachedBitmaps,
                                        userProfile = userProfile,
                                        onGenerateImage = { prompt, ratio ->
                                            viewModel.generateImage(prompt, ratio)
                                        },
                                        onLoadBitmap = { viewModel.loadImageBitmapIfNeeded(it) },
                                        onSaveToGallery = { bmp, prompt ->
                                            viewModel.saveImageToGallery(bmp, prompt)
                                        },
                                        onDeleteRecord = { viewModel.deleteGeneratedImage(it) },
                                        onOpenPlans = { viewModel.navigateTo(MainDestination.PLANS) }
                                    )

                                    MainDestination.PLANS -> SubscriptionScreen(
                                        userProfile = userProfile,
                                        onSelectPlan = { viewModel.updatePlanTier(it) }
                                    )

                                    MainDestination.SETTINGS -> SettingsProfileScreen(
                                        userProfile = userProfile,
                                        fallbackEmail = user.email.orEmpty(),
                                        fallbackName = user.displayName ?: "My AI User",
                                        onUpdateSettings = { lang, tone, theme ->
                                            viewModel.updateSettings(lang, tone, theme)
                                        },
                                        onOpenPlans = { viewModel.navigateTo(MainDestination.PLANS) },
                                        onClearHistory = { viewModel.clearAllHistory() },
                                        onSignOut = onSignOutClick
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!showPersistentHistory) {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(
                            modifier = Modifier.width(300.dp),
                            drawerContainerColor = MaterialTheme.colorScheme.surface
                        ) {
                            sidebarContent()
                        }
                    },
                    content = mainScaffold
                )
            } else {
                mainScaffold()
            }
        }
    }
}

private fun destinationIcon(dest: MainDestination, selected: Boolean) = when (dest) {
    MainDestination.CHAT -> if (selected) Icons.Rounded.AutoAwesome else Icons.Outlined.AutoAwesome
    MainDestination.IMAGINE -> if (selected) Icons.Rounded.Brush else Icons.Outlined.Brush
    MainDestination.PLANS -> if (selected) Icons.Rounded.WorkspacePremium else Icons.Outlined.WorkspacePremium
    MainDestination.SETTINGS -> if (selected) Icons.Rounded.Person else Icons.Outlined.Person
}

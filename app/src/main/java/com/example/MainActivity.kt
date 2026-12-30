package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.outlined.Emergency
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.AppLanguage
import com.example.core.VoiceManager
import com.example.core.configureAppCheck
import com.example.core.stringsFor
import com.example.data.AiRepository
import com.example.data.SaathiRepository
import com.example.ui.MainViewModel
import com.example.ui.components.TechSaathiBrandHeader
import com.example.ui.components.TechSaathiLogoMark
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.EmergencyScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ScamAlertScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.theme.SaathiRed
import com.example.ui.theme.TechSaathiTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class SaathiTab(
    val route: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME("home", Icons.Filled.Home, Icons.Outlined.Home),
    ASSISTANT("assistant", Icons.Filled.Mic, Icons.Outlined.Mic),
    SCAM("scam", Icons.Filled.Security, Icons.Outlined.Security),
    SOS("sos", Icons.Filled.Emergency, Icons.Outlined.Emergency),
    ABOUT("about", Icons.Filled.Info, Icons.Outlined.Info),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Initialize Firebase App Check with launch intent before UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            TechSaathiAppRoot()
        }
    }
}

@Composable
private fun TechSaathiAppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var preAuthLanguage by remember { mutableStateOf(AppLanguage.ENGLISH) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        TechSaathiTheme(language = preAuthLanguage, largeText = false) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                AuthScreen(
                    selectedLanguage = preAuthLanguage,
                    onLanguageSelected = { preAuthLanguage = it },
                    onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                )
            }
        }
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedSaathiShell(
                currentUserId = uid,
                userEmail = user.email,
            )
        }
    }
}

@Composable
private fun AuthenticatedSaathiShell(
    currentUserId: String,
    userEmail: String?,
) {
    val context = LocalContext.current
    val viewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MainViewModel(
                    repository = SaathiRepository(db = db, auth = Firebase.auth),
                    aiRepository = AiRepository(),
                    currentUserId = currentUserId,
                )
            }
        }
    )

    val voiceManager = remember(context.applicationContext) {
        VoiceManager(context.applicationContext)
    }
    DisposableEffect(voiceManager) {
        onDispose { voiceManager.release() }
    }

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val contactsState by viewModel.contactsState.collectAsStateWithLifecycle()
    val scamHistoryState by viewModel.scamHistoryState.collectAsStateWithLifecycle()
    val assistantState by viewModel.assistantState.collectAsStateWithLifecycle()
    val scamState by viewModel.scamState.collectAsStateWithLifecycle()
    val voiceState by voiceManager.state.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val selectedLanguage = AppLanguage.fromCode(preferences.preferredLanguage)
    val strings = stringsFor(selectedLanguage)

    LaunchedEffect(selectedLanguage) {
        voiceManager.updateLanguage(selectedLanguage)
    }
    LaunchedEffect(preferences.speechSlowMode) {
        voiceManager.updateSlowSpeech(preferences.speechSlowMode)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    var currentTab by remember { mutableStateOf(SaathiTab.HOME) }

    if (currentTab != SaathiTab.HOME) {
        BackHandler {
            voiceManager.stopListening()
            currentTab = SaathiTab.HOME
        }
    }

    TechSaathiTheme(
        language = selectedLanguage,
        largeText = preferences.largeTextEnabled,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            if (useRail) {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing,
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            header = {
                                Spacer(modifier = Modifier.height(8.dp))
                                TechSaathiLogoMark(sizeDp = 42)
                                Spacer(modifier = Modifier.height(8.dp))
                            },
                        ) {
                            SaathiTab.entries.forEach { tab ->
                                val label = tabLabel(tab, strings)
                                val selected = tab == currentTab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        voiceManager.stopListening()
                                        currentTab = tab
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = label,
                                            tint = if (tab == SaathiTab.SOS && !selected) SaathiRed
                                            else MaterialTheme.colorScheme.onSurface,
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    modifier = Modifier.testTag("nav_tab_${tab.route}"),
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            TechSaathiBrandHeader(
                                strings = strings,
                                onSosClick = {
                                    voiceManager.stopListening()
                                    currentTab = SaathiTab.SOS
                                },
                            )
                            TabContent(
                                currentTab = currentTab,
                                strings = strings,
                                selectedLanguage = selectedLanguage,
                                preferences = preferences,
                                userEmail = userEmail,
                                assistantState = assistantState,
                                scamState = scamState,
                                contactsState = contactsState,
                                scamHistoryState = scamHistoryState,
                                voiceState = voiceState,
                                voiceManager = voiceManager,
                                viewModel = viewModel,
                                onNavigate = { tab ->
                                    voiceManager.stopListening()
                                    currentTab = tab
                                },
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                        }
                    }
                }
            } else {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp,
                        ) {
                            SaathiTab.entries.forEach { tab ->
                                val label = tabLabel(tab, strings)
                                val selected = tab == currentTab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        voiceManager.stopListening()
                                        currentTab = tab
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = label,
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = if (tab == SaathiTab.SOS) SaathiRed
                                        else MaterialTheme.colorScheme.onSecondaryContainer,
                                        selectedTextColor = if (tab == SaathiTab.SOS) SaathiRed
                                        else MaterialTheme.colorScheme.primary,
                                        indicatorColor = if (tab == SaathiTab.SOS) MaterialTheme.colorScheme.errorContainer
                                        else MaterialTheme.colorScheme.secondaryContainer,
                                        unselectedIconColor = if (tab == SaathiTab.SOS) SaathiRed
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${tab.route}"),
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        TechSaathiBrandHeader(
                            strings = strings,
                            onSosClick = {
                                voiceManager.stopListening()
                                currentTab = SaathiTab.SOS
                            },
                        )
                        TabContent(
                            currentTab = currentTab,
                            strings = strings,
                            selectedLanguage = selectedLanguage,
                            preferences = preferences,
                            userEmail = userEmail,
                            assistantState = assistantState,
                            scamState = scamState,
                            contactsState = contactsState,
                            scamHistoryState = scamHistoryState,
                            voiceState = voiceState,
                            voiceManager = voiceManager,
                            viewModel = viewModel,
                            onNavigate = { tab ->
                                voiceManager.stopListening()
                                currentTab = tab
                            },
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

private fun tabLabel(tab: SaathiTab, strings: com.example.core.SaathiStrings): String = when (tab) {
    SaathiTab.HOME -> strings.navHome
    SaathiTab.ASSISTANT -> strings.navAssistant
    SaathiTab.SCAM -> strings.navScam
    SaathiTab.SOS -> strings.navSos
    SaathiTab.ABOUT -> strings.navAbout
}

@Composable
private fun TabContent(
    currentTab: SaathiTab,
    strings: com.example.core.SaathiStrings,
    selectedLanguage: AppLanguage,
    preferences: com.example.data.UserPreferences,
    userEmail: String?,
    assistantState: com.example.ui.AssistantUiState,
    scamState: com.example.ui.ScamUiState,
    contactsState: com.example.data.UiState<List<com.example.data.TrustedContact>>,
    scamHistoryState: com.example.data.UiState<List<com.example.data.ScamCheckRecord>>,
    voiceState: com.example.core.VoiceUiState,
    voiceManager: VoiceManager,
    viewModel: MainViewModel,
    onNavigate: (SaathiTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        when (currentTab) {
            SaathiTab.HOME -> HomeScreen(
                strings = strings,
                selectedLanguage = selectedLanguage,
                onLanguageSelected = { viewModel.setLanguage(it) },
                onOpenAssistant = { onNavigate(SaathiTab.ASSISTANT) },
                onOpenScamAlert = { onNavigate(SaathiTab.SCAM) },
                onOpenSos = { onNavigate(SaathiTab.SOS) },
                onOpenAbout = { onNavigate(SaathiTab.ABOUT) },
            )

            SaathiTab.ASSISTANT -> VoiceAssistantScreen(
                strings = strings,
                selectedLanguage = selectedLanguage,
                assistantState = assistantState,
                voiceState = voiceState,
                voiceManager = voiceManager,
                onLanguageSelected = { viewModel.setLanguage(it) },
                onSendMessage = { text, speak -> viewModel.sendUserMessage(text, speak) },
                onClearConversation = { viewModel.clearConversation() },
                onDismissError = { viewModel.dismissAssistantError() },
                onSpeakConsumed = { viewModel.consumeSpeakSignal() },
            )

            SaathiTab.SCAM -> ScamAlertScreen(
                strings = strings,
                selectedLanguage = selectedLanguage,
                scamState = scamState,
                historyState = scamHistoryState,
                voiceState = voiceState,
                voiceManager = voiceManager,
                onSelectInputType = { viewModel.setScamInputType(it) },
                onInputTextChanged = { viewModel.setScamInputText(it) },
                onCheckScam = { viewModel.checkScam() },
                onDeleteHistory = { viewModel.deleteScamCheck(it) },
            )

            SaathiTab.SOS -> EmergencyScreen(
                strings = strings,
                contactsState = contactsState,
                onAddContact = { name, rel, phone, cat, cb ->
                    viewModel.addContact(name, rel, phone, cat, cb)
                },
                onUpdateContact = { id, name, rel, phone, cat, cb ->
                    viewModel.updateContact(id, name, rel, phone, cat, cb)
                },
                onDeleteContact = { viewModel.deleteContact(it) },
            )

            SaathiTab.ABOUT -> AboutScreen(
                strings = strings,
                preferences = preferences,
                userEmail = userEmail,
                onLanguageSelected = { viewModel.setLanguage(it) },
                onLargeTextChanged = { viewModel.setLargeText(it) },
                onSlowSpeechChanged = { viewModel.setSlowSpeech(it) },
                onSaveHistoryChanged = { viewModel.setSaveChatHistory(it) },
                onBeforeSignOut = {
                    voiceManager.stopListening()
                    voiceManager.stopSpeaking()
                },
            )
        }
    }
}

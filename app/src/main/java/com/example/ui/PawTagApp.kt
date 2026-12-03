package com.example.ui

import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.data.LocalPhotoIndex
import com.example.data.PawTagDatabase
import com.example.data.PawTagRepository
import com.example.data.PhotoStorageManager
import com.example.nfc.NfcHardwareStatus
import com.example.nfc.NfcMode
import com.example.nfc.PawTagNfcManager
import com.example.ui.auth.CloudSyncDialog
import com.example.ui.auth.signOutFromGoogle
import com.example.ui.components.AppearanceDialog
import com.example.ui.components.SonaBadgeCard
import com.example.ui.screens.CollectionScreen
import com.example.ui.screens.EditSonaScreen
import com.example.ui.screens.MySonaScreen
import com.example.ui.screens.NfcHubScreen
import com.example.ui.screens.TaggedDetailScreen
import com.example.widget.PawTagNfcWidgetProvider
import com.example.widget.PinWidgetStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.StateFlow

object PawTagRoutes {
    const val MY_SONA = "my_sona"
    const val NFC_HUB = "nfc_hub"
    const val COLLECTION = "collection"
    const val EDIT_SONA_CREATE = "edit_sona/new"
    const val EDIT_SONA_PATTERN = "edit_sona/{sonaId}"
    const val TAGGED_DETAIL_PATTERN = "tagged_detail/{taggedId}"

    fun editSona(sonaId: String) = "edit_sona/$sonaId"
    fun taggedDetail(taggedId: String) = "tagged_detail/$taggedId"
}

private data class TopLevelDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val topLevelDestinations = listOf(
    TopLevelDestination(
        route = PawTagRoutes.MY_SONA,
        labelRes = R.string.nav_my_sona,
        selectedIcon = Icons.Filled.Pets,
        unselectedIcon = Icons.Outlined.Pets,
        testTag = "nav_tab_my_sona",
    ),
    TopLevelDestination(
        route = PawTagRoutes.NFC_HUB,
        labelRes = R.string.nav_nfc_tag,
        selectedIcon = Icons.Filled.Nfc,
        unselectedIcon = Icons.Outlined.Nfc,
        testTag = "nav_tab_nfc",
    ),
    TopLevelDestination(
        route = PawTagRoutes.COLLECTION,
        labelRes = R.string.nav_collection,
        selectedIcon = Icons.Filled.CollectionsBookmark,
        unselectedIcon = Icons.Outlined.CollectionsBookmark,
        testTag = "nav_tab_collection",
    ),
)

/**
 * Root composable: launches straight into PawTag in local Room mode without requiring a Google
 * account. If the user opts in to Google Sign-In for Firebase Cloud Sync, composition and
 * ViewModel re-key cleanly to `uid` so Firestore listeners are strictly gated behind authentication.
 */
@Composable
fun PawTagRoot(
    pendingIntentFlow: StateFlow<Intent?>,
    onConsumeIntent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }
    var showCloudSyncDialog by remember { mutableStateOf(false) }
    var showAppearanceDialog by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    val uid = user?.uid?.takeIf { it.isNotBlank() }
    val sessionKey = uid ?: "local"
    val accountLabel = if (user != null) {
        user.displayName?.takeIf { it.isNotBlank() }
            ?: user.email?.takeIf { it.isNotBlank() }
            ?: "Google Account"
    } else {
        ""
    }

    key(sessionKey) {
        val viewModel: PawTagViewModel = viewModel(
            key = sessionKey,
            factory = viewModelFactory {
                initializer {
                    val app = checkNotNull(this[APPLICATION_KEY]) {
                        "APPLICATION_KEY missing from CreationExtras"
                    }
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(databaseId)
                    val dao = PawTagDatabase.getInstance(app.applicationContext).pawTagDao()
                    val repo = PawTagRepository(
                        context = app.applicationContext,
                        dao = dao,
                        db = db,
                        photoStorage = PhotoStorageManager(app.applicationContext),
                        photoIndex = LocalPhotoIndex(app.applicationContext),
                    )
                    PawTagViewModel(
                        repository = repo,
                        currentUserId = uid,
                        appContext = app.applicationContext,
                    )
                }
            },
        )

        PawTagApp(
            viewModel = viewModel,
            accountLabel = accountLabel,
            onRequestCloudSync = { showCloudSyncDialog = true },
            onOpenAppearance = { showAppearanceDialog = true },
            pendingIntentFlow = pendingIntentFlow,
            onConsumeIntent = onConsumeIntent,
            modifier = modifier,
        )
    }

    if (showCloudSyncDialog && user == null) {
        CloudSyncDialog(
            onDismiss = { showCloudSyncDialog = false },
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
                showCloudSyncDialog = false
            },
        )
    }

    if (showAppearanceDialog) {
        AppearanceDialog(
            onDismiss = { showAppearanceDialog = false },
        )
    }
}

@Composable
fun PawTagApp(
    viewModel: PawTagViewModel,
    accountLabel: String,
    onRequestCloudSync: () -> Unit,
    onOpenAppearance: () -> Unit,
    pendingIntentFlow: StateFlow<Intent?>,
    onConsumeIntent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingIntent by pendingIntentFlow.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showTopLevelNav = currentRoute in topLevelDestinations.map { it.route }

    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember { mutableStateOf(true) }

    // Process queued NFC, deep-link, or Home Screen Widget intents
    LaunchedEffect(pendingIntent) {
        val intent = pendingIntent
        if (intent != null) {
            val widgetMode = PawTagNfcWidgetProvider.parseRequestedNfcMode(intent)
            if (widgetMode != null) {
                viewModel.setNfcMode(widgetMode)
                navController.navigate(PawTagRoutes.NFC_HUB) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            } else {
                viewModel.handleIncomingIntent(intent)
            }
            onConsumeIntent()
        }
    }

    // Keep NFC hardware status fresh when returning from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isResumed = true
                    viewModel.refreshNfcStatus()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isResumed = false
                    activity?.let { PawTagNfcManager.teardownNfcSession(it) }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            activity?.let { PawTagNfcManager.teardownNfcSession(it) }
        }
    }

    // Bind NFC ReaderMode (Scan/Write), Listen-Only HCE (Broadcast), or passive foreground dispatch
    DisposableEffect(
        isResumed,
        currentRoute,
        uiState.nfcStatus,
        uiState.nfcMode,
        uiState.activeFursona,
        uiState.compactTagWrite,
    ) {
        val act = activity
        if (act != null && isResumed && uiState.nfcStatus == NfcHardwareStatus.READY) {
            if (currentRoute == PawTagRoutes.NFC_HUB) {
                PawTagNfcManager.configureNfcSession(
                    activity = act,
                    mode = uiState.nfcMode,
                    fursonaForWrite = uiState.activeFursona,
                    compactWrite = uiState.compactTagWrite,
                    onOutcome = { outcome ->
                        viewModel.handleNfcOutcome(outcome)
                    },
                )
            } else {
                PawTagNfcManager.enablePassiveForegroundDispatch(act)
            }
        } else if (act != null) {
            PawTagNfcManager.teardownNfcSession(act)
        }

        onDispose {
            act?.let { PawTagNfcManager.teardownNfcSession(it) }
        }
    }

    // Haptic pulse on tagging celebration
    LaunchedEffect(uiState.celebration) {
        if (uiState.celebration != null) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    // Display snackbar notifications
    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeSnackbar()
        }
    }

    // Surface cloud sync errors via snackbar without crashing Compose
    LaunchedEffect(uiState.cloudError) {
        val err = uiState.cloudError
        if (!err.isNullOrBlank()) {
            snackbarHostState.showSnackbar(err)
        }
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp
        val isExpandedWidth = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showTopLevelNav && !useNavigationRail) {
                    NavigationBar {
                        topLevelDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    DestinationIcon(
                                        dest = dest,
                                        selected = selected,
                                        collectionCount = uiState.taggedFursonas.size,
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (showTopLevelNav && useNavigationRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                        topLevelDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    DestinationIcon(
                                        dest = dest,
                                        selected = selected,
                                        collectionCount = uiState.taggedFursonas.size,
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = PawTagRoutes.MY_SONA,
                    ) {
                        composable(PawTagRoutes.MY_SONA) {
                            MySonaScreen(
                                uiState = uiState,
                                accountLabel = accountLabel,
                                onRequestCloudSync = onRequestCloudSync,
                                onOpenAppearance = onOpenAppearance,
                                onSignOut = {
                                    activity?.let { PawTagNfcManager.teardownNfcSession(it) }
                                    signOutFromGoogle(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                    )
                                },
                                onCreateSona = { navController.navigate(PawTagRoutes.EDIT_SONA_CREATE) },
                                onEditSona = { id -> navController.navigate(PawTagRoutes.editSona(id)) },
                                onSelectActiveSona = viewModel::setActiveFursona,
                                onDeleteSona = viewModel::deleteMyFursona,
                                onAddGalleryPhotos = viewModel::addGalleryPhotos,
                                onSetAvatarFromGallery = viewModel::setAvatarFromGallery,
                                onRemoveGalleryPhoto = viewModel::removeGalleryPhoto,
                                onGoToNfcBroadcast = {
                                    viewModel.setNfcMode(NfcMode.BROADCAST)
                                    navigateTopLevel(PawTagRoutes.NFC_HUB)
                                },
                                onGoToNfcWrite = {
                                    viewModel.setNfcMode(NfcMode.WRITE_TAG)
                                    navigateTopLevel(PawTagRoutes.NFC_HUB)
                                },
                                onFeedback = viewModel::showMessage,
                            )
                        }

                        composable(PawTagRoutes.NFC_HUB) {
                            NfcHubScreen(
                                uiState = uiState,
                                estimateNdefBytes = viewModel::estimateActiveNdefBytes,
                                buildShareLink = viewModel::buildShareLinkForActive,
                                onSelectMode = viewModel::setNfcMode,
                                onToggleCompactWrite = viewModel::setCompactTagWrite,
                                onDismissBanner = viewModel::clearNfcBanner,
                                onImportLink = viewModel::importPawTagLink,
                                onAddHomeWidget = {
                                    when (PawTagNfcWidgetProvider.requestPinWidget(context)) {
                                        PinWidgetStatus.REQUESTED -> {
                                            viewModel.showMessage(
                                                "Confirm on your launcher to add the Quick NFC Tag widget."
                                            )
                                        }
                                        PinWidgetStatus.UNSUPPORTED -> {
                                            viewModel.showMessage(
                                                "Long-press your home screen, open Widgets, and pick PawTag Quick NFC Tag."
                                            )
                                        }
                                    }
                                },
                                onCreateSona = { navController.navigate(PawTagRoutes.EDIT_SONA_CREATE) },
                            )
                        }

                        composable(PawTagRoutes.COLLECTION) {
                            CollectionScreen(
                                uiState = uiState,
                                isExpandedWidth = isExpandedWidth,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onSelectFilter = viewModel::setCollectionFilter,
                                onSelectSpecies = viewModel::setSpeciesFilter,
                                onToggleFavorite = viewModel::toggleTaggedFavorite,
                                onOpenTaggedDetail = { id ->
                                    navController.navigate(PawTagRoutes.taggedDetail(id))
                                },
                                onGoToNfc = {
                                    viewModel.setNfcMode(NfcMode.SCAN)
                                    navigateTopLevel(PawTagRoutes.NFC_HUB)
                                },
                            )
                        }

                        composable(
                            route = PawTagRoutes.EDIT_SONA_PATTERN,
                            arguments = listOf(navArgument("sonaId") { type = NavType.StringType }),
                        ) { entry ->
                            val rawId = entry.arguments?.getString("sonaId")
                            val existingId = if (rawId == "new") null else rawId
                            EditSonaScreen(
                                existingSonaId = existingId,
                                loadFursona = viewModel::getMyFursonaById,
                                importPhoto = viewModel::importPickedPhoto,
                                onSave = { id, name, species, pronouns, tagline, bio, traits, tg, dc, accent, avatar, gallery, avatarUrl, refUrls ->
                                    viewModel.saveMyFursona(
                                        existingId = id,
                                        name = name,
                                        species = species,
                                        pronouns = pronouns,
                                        tagline = tagline,
                                        bio = bio,
                                        traits = traits,
                                        telegramLink = tg,
                                        discordLink = dc,
                                        accentColorKey = accent,
                                        avatarPath = avatar,
                                        galleryPaths = gallery,
                                        avatarUrl = avatarUrl,
                                        refImageUrls = refUrls,
                                        onSaved = { navController.popBackStack() },
                                    )
                                },
                                onFeedback = viewModel::showMessage,
                                onBack = { navController.popBackStack() },
                            )
                        }

                        composable(
                            route = PawTagRoutes.TAGGED_DETAIL_PATTERN,
                            arguments = listOf(navArgument("taggedId") { type = NavType.StringType }),
                        ) { entry ->
                            val taggedId = entry.arguments?.getString("taggedId").orEmpty()
                            TaggedDetailScreen(
                                taggedId = taggedId,
                                taggedFlow = remember(taggedId) { viewModel.observeTaggedById(taggedId) },
                                onToggleFavorite = viewModel::toggleTaggedFavorite,
                                onSaveNote = viewModel::updateTaggedMeetNote,
                                onAttachPhoto = viewModel::attachPhotoToTagged,
                                onDelete = { item ->
                                    viewModel.deleteTaggedFursona(item) {
                                        navController.popBackStack()
                                    }
                                },
                                onFeedback = viewModel::showMessage,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }

    // Celebratory modal when a new fursona is tagged via NFC or link!
    uiState.celebration?.let { celeb ->
        TaggedCelebrationDialog(
            celebration = celeb,
            onViewProfile = {
                viewModel.dismissCelebration()
                navController.navigate(PawTagRoutes.taggedDetail(celeb.tagged.id))
            },
            onDismiss = viewModel::dismissCelebration,
            onFeedback = viewModel::showMessage,
        )
    }
}

@Composable
private fun DestinationIcon(
    dest: TopLevelDestination,
    selected: Boolean,
    collectionCount: Int,
) {
    val iconVector = if (selected) dest.selectedIcon else dest.unselectedIcon
    if (dest.route == PawTagRoutes.COLLECTION && collectionCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(text = if (collectionCount > 99) "99+" else collectionCount.toString())
                }
            },
        ) {
            Icon(imageVector = iconVector, contentDescription = stringResource(dest.labelRes))
        }
    } else {
        Icon(imageVector = iconVector, contentDescription = stringResource(dest.labelRes))
    }
}

@Composable
private fun TaggedCelebrationDialog(
    celebration: TaggedCelebration,
    onViewProfile: () -> Unit,
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit,
) {
    val tagged = celebration.tagged
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = if (celebration.isRepeatTag) {
                        stringResource(R.string.tagged_celebration_again)
                    } else {
                        stringResource(R.string.tagged_celebration_title)
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )

                SonaBadgeCard(
                    name = tagged.name,
                    species = tagged.species,
                    pronouns = tagged.pronouns,
                    tagline = tagged.tagline,
                    bio = tagged.bio,
                    traits = tagged.traitsList(),
                    telegramLink = tagged.telegramLink,
                    discordLink = tagged.discordLink,
                    accentKey = tagged.accentColorKey,
                    photoPath = tagged.localPhotoPath,
                    photoUrl = tagged.avatarUrl,
                    preferLocalPhoto = true,
                    badgeStatusLabel = if (celebration.isRepeatTag) "Tagged ${tagged.tagCount}x" else "New Tag!",
                    onFeedback = onFeedback,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("celebration_keep_tagging_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(stringResource(R.string.action_keep_tagging))
                    }
                    Button(
                        onClick = onViewProfile,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("celebration_view_profile_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(stringResource(R.string.action_view_in_collection))
                    }
                }
            }
        }
    }
}

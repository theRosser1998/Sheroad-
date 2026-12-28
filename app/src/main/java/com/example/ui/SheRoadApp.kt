package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.DispatchRepository
import com.example.data.SheRoadRepository
import com.example.data.UiState
import com.example.ui.components.SosEmergencySheet
import com.example.ui.driver.DriverModeScreen
import com.example.ui.home.RideHomeScreen
import com.example.ui.profile.ProfileScreen
import com.example.ui.safety.SafetyHubScreen
import com.example.ui.trips.TripsScreen
import com.example.ui.verification.IdentityVerificationScreen
import com.example.ui.verification.IdentityVerificationViewModel
import com.example.util.signOut
import com.example.viewmodel.SheRoadViewModel

private object Routes {
    const val HOME = "home"
    const val TRIPS = "trips"
    const val SAFETY = "safety"
    const val DRIVER = "driver"
    const val PROFILE = "profile"
    const val VERIFY = "verify"
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val mainTabs = listOf(
    NavTab(Routes.HOME, "Inicio", Icons.Filled.Home, Icons.Outlined.Home),
    NavTab(Routes.TRIPS, "Viajes", Icons.Filled.History, Icons.Outlined.History),
    NavTab(Routes.SAFETY, "Seguridad", Icons.Filled.Shield, Icons.Outlined.Shield),
    NavTab(Routes.DRIVER, "Conductora", Icons.Filled.DirectionsCar, Icons.Outlined.DirectionsCar),
    NavTab(Routes.PROFILE, "Perfil", Icons.Filled.Person, Icons.Outlined.Person)
)

@Composable
fun SheRoadApp(currentUserId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val repository = remember(currentUserId) { SheRoadRepository(context.applicationContext) }
    val dispatchRepository = remember(currentUserId) { DispatchRepository(context.applicationContext) }

    val viewModel: SheRoadViewModel = viewModel(
        key = "sheroad_$currentUserId",
        factory = viewModelFactory {
            initializer { SheRoadViewModel(repository, dispatchRepository) }
        }
    )

    val verificationViewModel: IdentityVerificationViewModel = viewModel(
        key = "verify_$currentUserId",
        factory = viewModelFactory {
            initializer { IdentityVerificationViewModel(repository) }
        }
    )

    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val contactsState by viewModel.emergencyContactsState.collectAsStateWithLifecycle()
    val placesState by viewModel.savedPlacesState.collectAsStateWithLifecycle()
    val tripsState by viewModel.tripsState.collectAsStateWithLifecycle()
    val sosEventsState by viewModel.sosEventsState.collectAsStateWithLifecycle()
    val attemptsState by viewModel.verificationAttemptsState.collectAsStateWithLifecycle()

    val activeRide by viewModel.activeRide.collectAsStateWithLifecycle()
    val wallet by viewModel.wallet.collectAsStateWithLifecycle()
    val driverState by viewModel.driverMode.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val sosSheetVisible by viewModel.sosSheetVisible.collectAsStateWithLifecycle()

    val userProfile = (profileState as? UiState.Success)?.data
    val contacts = (contactsState as? UiState.Success)?.data.orEmpty()
    val savedPlaces = (placesState as? UiState.Success)?.data.orEmpty()
    val sosEvents = (sosEventsState as? UiState.Success)?.data.orEmpty()
    val verificationAttempts = (attemptsState as? UiState.Success)?.data.orEmpty()

    val navController = rememberNavController()
    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStack?.destination?.route ?: Routes.HOME

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMsg) {
        if (!snackbarMsg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(snackbarMsg.orEmpty())
            viewModel.clearSnackbar()
        }
    }

    if (sosSheetVisible) {
        SosEmergencySheet(
            activeRide = activeRide,
            contacts = contacts,
            onTriggerEvent = { type, notes -> viewModel.triggerSosAlert(type, notes) },
            onDismiss = { viewModel.closeSosSheet() }
        )
    }

    val navigateTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        val showNavChrome = currentRoute != Routes.VERIFY

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.statusBars,
            bottomBar = {
                if (showNavChrome && !useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        mainTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showNavChrome && useRail) {
                    NavigationRail(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        mainTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(navController = navController, startDestination = Routes.HOME) {
                        composable(Routes.HOME) {
                            RideHomeScreen(
                                userProfile = userProfile,
                                activeRide = activeRide,
                                savedPlaces = savedPlaces,
                                wallet = wallet,
                                onSelectDestination = { dest, km, lat, lng -> viewModel.selectDestination(dest, km, lat, lng) },
                                onSetPickup = viewModel::setPickup,
                                onSetGpsPickup = { label, coords, lat, lng -> viewModel.setGpsPickup(label, coords, lat, lng) },
                                onSetExtraStop = { stop, lat, lng -> viewModel.setExtraStop(stop, lat, lng) },
                                onSetDepartureSlot = viewModel::setDepartureSlot,
                                onSetDriverNote = viewModel::setDriverNote,
                                onApplyCoupon = viewModel::applyCoupon,
                                onSwapLocations = viewModel::swapLocations,
                                onSelectTier = viewModel::selectRideTier,
                                onSelectPayment = viewModel::selectPayment,
                                onRequestRide = { viewModel.requestRide(userProfile) },
                                onContinueDemo = viewModel::continueWithDemoDriver,
                                onConfirmPinAndStart = viewModel::confirmPinAndStartRide,
                                onCancelRide = viewModel::cancelActiveRide,
                                onResetSelection = viewModel::resetRideSelection,
                                onSendChatMessage = viewModel::sendChatMessage,
                                onAcknowledgeDeviation = viewModel::acknowledgeRouteDeviation,
                                onSubmitRating = viewModel::submitTripRating,
                                onOpenSos = viewModel::openSosSheet,
                                onOpenVerification = { navController.navigate(Routes.VERIFY) },
                                onShowMessage = viewModel::showMessage
                            )
                        }

                        composable(Routes.TRIPS) {
                            TripsScreen(
                                tripsState = tripsState,
                                onRebookDestination = { dest, km ->
                                    viewModel.selectDestination(dest, km)
                                    navigateTab(Routes.HOME)
                                },
                                onGoHome = { navigateTab(Routes.HOME) }
                            )
                        }

                        composable(Routes.SAFETY) {
                            SafetyHubScreen(
                                userProfile = userProfile,
                                contacts = contacts,
                                sosEvents = sosEvents,
                                onOpenSosSheet = viewModel::openSosSheet,
                                onOpenVerification = { navController.navigate(Routes.VERIFY) },
                                onAddContact = viewModel::addEmergencyContact,
                                onDeleteContact = viewModel::deleteEmergencyContact
                            )
                        }

                        composable(Routes.DRIVER) {
                            DriverModeScreen(
                                userProfile = userProfile,
                                driverState = driverState,
                                onToggleOnline = { online ->
                                    viewModel.toggleDriverOnline(
                                        online = online,
                                        isVerified = userProfile?.verificationStatus == "verified"
                                    )
                                },
                                onAcceptLiveRide = { ride -> viewModel.acceptLiveRide(ride, userProfile) },
                                onUpdateLiveRideStatus = viewModel::updateLiveRideStatusByDriver,
                                onPushDriverGps = viewModel::pushDriverLiveGps,
                                onSendDriverChat = { msg -> viewModel.sendDriverChatMessage(msg, userProfile) },
                                onTriggerDemoRequest = viewModel::triggerDemoDriverRequest,
                                onAcceptRequest = viewModel::acceptDriverRequest,
                                onDeclineRequest = viewModel::declineDriverRequest,
                                onCompleteRide = viewModel::completeDriverRide,
                                onOpenVerification = { navController.navigate(Routes.VERIFY) },
                                onOpenSos = viewModel::openSosSheet
                            )
                        }

                        composable(Routes.PROFILE) {
                            ProfileScreen(
                                userProfile = userProfile,
                                savedPlaces = savedPlaces,
                                wallet = wallet,
                                onTopUpWallet = viewModel::topUpWallet,
                                onAddCardAlias = viewModel::addCardAlias,
                                onRemoveCardAlias = viewModel::removeCardAlias,
                                onSelectCardAlias = viewModel::selectCardAlias,
                                onUpdateProfile = viewModel::updateProfile,
                                onAddSavedPlace = viewModel::addSavedPlace,
                                onDeleteSavedPlace = viewModel::deleteSavedPlace,
                                onOpenVerification = { navController.navigate(Routes.VERIFY) },
                                onSignOut = {
                                    signOut(credentialManager, scope)
                                }
                            )
                        }

                        composable(Routes.VERIFY) {
                            IdentityVerificationScreen(
                                viewModel = verificationViewModel,
                                attempts = verificationAttempts,
                                onBack = { navController.popBackStack() },
                                onCompleted = {
                                    navController.popBackStack()
                                    navigateTab(Routes.HOME)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

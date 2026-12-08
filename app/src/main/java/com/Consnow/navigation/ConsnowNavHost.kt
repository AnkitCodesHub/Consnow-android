package com.Consnow.navigation

import android.app.Application
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.Consnow.ConsnowApp
import com.Consnow.features.auth.presentation.AuthScreen
import com.Consnow.features.auth.presentation.AuthViewModel
import com.Consnow.features.connections.presentation.ConnectScreen
import com.Consnow.features.connections.presentation.AddFriendSheet
import com.Consnow.core.permissions.AppPermissions
import com.Consnow.features.onboarding.presentation.PermissionPrimingScreen
import com.Consnow.features.onboarding.presentation.WelcomeScreen
import com.Consnow.features.connections.presentation.ConnectionsViewModel
import com.Consnow.core.common.Result
import com.Consnow.core.peer.PeerProfileCache
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import com.Consnow.features.watchers.presentation.ProfileWatcher
import com.Consnow.features.home.presentation.HomeScreen
import com.Consnow.features.friendstatus.presentation.PeerStatusesViewModel
import com.Consnow.features.friendstatus.presentation.PeerStepsScreen
import com.Consnow.features.friendstatus.presentation.PeerStepsViewModel
import com.Consnow.features.steps.presentation.StepsViewModel
import com.Consnow.features.watchers.data.fetchWatchers
import com.Consnow.features.connections.presentation.RequestsScreen
import com.Consnow.features.connections.domain.model.PeerInfo
import androidx.navigation.NavBackStackEntry

object Routes {
    const val WELCOME = "welcome"
    const val AUTH = "auth?mode={mode}"
    fun auth(register: Boolean) = "auth?mode=" + if (register) "register" else "signin"
    const val PERMISSIONS = "permissions"
    const val HOME = "home"
    const val CONNECT = "connect"
    const val REQUESTS = "requests"
    const val PEER_STEPS = "peer_steps/{peerId}"
    fun peerSteps(peerId: String) = "peer_steps/$peerId"
}

@Composable
fun ConsnowNavHost() {
    val context = LocalContext.current
    val app = context.applicationContext as ConsnowApp
    val c = app.appContainer
    val navController = rememberNavController()

    // Auth ViewModel lives here so login state persists across all screens
    val authViewModel: AuthViewModel = viewModel(
        factory = AuthViewModel.Factory(c.loginUseCase, c.registerUseCase, c.authRepository)
    )
    val authState by authViewModel.state.collectAsState()

    // Signed in: Home (or, once per phone, the permission priming screen first),
    // clearing Welcome / Auth from the back stack
    LaunchedEffect(authState.isLoggedIn) {
        val current = navController.currentBackStackEntry?.destination?.route
        if (authState.isLoggedIn) {
            if (current != Routes.HOME && current != Routes.PERMISSIONS) {
                navController.navigate(if (needsPermissionPriming(context)) Routes.PERMISSIONS else Routes.HOME) {
                    popUpTo(navController.graph.id) { inclusive = true }
                }
            }
        } else {
            // Session ended (logout or expired token): back to Welcome, clear the back stack
            if (current != null && current != Routes.WELCOME && current != Routes.AUTH) {
                navController.navigate(Routes.WELCOME) {
                    popUpTo(navController.graph.id) { inclusive = true }
                }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = if (authState.isLoggedIn) Routes.HOME else Routes.WELCOME
    ) {

        // ── Welcome ───────────────────────────────────────────────────────────
        composable(Routes.WELCOME) {
            WelcomeScreen(
                onCreateAccount = { navController.navigate(Routes.auth(register = true)) },
                onSignIn = { navController.navigate(Routes.auth(register = false)) },
            )
        }

        // ── Auth Screen (create account / sign in) ────────────────────────────
        composable(
            route = Routes.AUTH,
            arguments = listOf(navArgument("mode") { type = NavType.StringType; defaultValue = "signin" }),
        ) { entry ->
            val canGoBack = navController.previousBackStackEntry != null
            val goBack: () -> Unit = { navController.popBackStack() }
            AuthScreen(
                viewModel = authViewModel,
                startInRegister = entry.arguments?.getString("mode") == "register",
                onBack = if (canGoBack) goBack else null,
            )
        }

        // ── Permission priming (once, after sign in) ──────────────────────────
        composable(Routes.PERMISSIONS) {
            PermissionPrimingScreen(onDone = {
                navController.navigate(Routes.HOME) {
                    popUpTo(navController.graph.id) { inclusive = true }
                }
            })
        }

        // ── Home Screen ───────────────────────────────────────────────────────
        composable(Routes.HOME) {
            val stepsViewModel: StepsViewModel = viewModel(
                factory = StepsViewModel.Factory(
                    application = context.applicationContext as Application,
                    observeTodayStepsUseCase = c.observeTodayStepsUseCase,
                    tokenManager = c.tokenManager,
                )
            )
            val connectionsViewModel: ConnectionsViewModel = viewModel(
                factory = ConnectionsViewModel.Factory(
                    connectUseCase = c.connectUseCase,
                    getConnectionsUseCase = c.getConnectionsUseCase,
                    tokenManager = c.tokenManager,
                    repository = c.connectionsRepository,
                )
            )
            val stepsState by stepsViewModel.state.collectAsState()
            val connectionsState by connectionsViewModel.state.collectAsState()

            // Own lock status — sourced from ActivityEventBus via StepsViewModel
            // Updated immediately on lock/unlock via BroadcastReceiver in StepCounterService
            val ownIsLocked by stepsViewModel.ownIsLocked.collectAsState()
            val ownLastUnlockedAtMs by stepsViewModel.ownLastUnlockedAtMs.collectAsState()

            // Steps + lock/online status for each friend in the Home list
            val peerStatusesViewModel: PeerStatusesViewModel = viewModel(
                factory = PeerStatusesViewModel.Factory(c.getPeerStepsUseCase, c.apiService)
            )
            val peerStatuses by peerStatusesViewModel.statuses.collectAsState()
            LaunchedEffect(connectionsState.connections) {
                // Only connected friends are polled / prefetched; disconnected ones share nothing
                val connectedPeers = connectionsState.connections.filter { it.isConnected }
                peerStatusesViewModel.track(connectedPeers.map { it.id })

                // Prefetch each friend's steps once per Home visit so opening a profile
                // shows real numbers immediately instead of a spinner
                connectionsState.connections.forEach { PeerProfileCache.putName(it.id, it.name) }
                coroutineScope {
                    connectedPeers.map { peer ->
                        async {
                            val r = c.getPeerStepsUseCase(peer.id)
                            if (r is Result.Success) {
                                PeerProfileCache.putSteps(
                                    peerId = peer.id,
                                    name = r.data.userName,
                                    stepCount = r.data.stepCount,
                                    date = r.data.date,
                                    isActive = r.data.isActive,
                                    lastActiveAt = r.data.lastActiveAt,
                                )
                            }
                        }
                    }.awaitAll()
                }
            }

            // Live internet state for the friendly offline note on Home
            val isOnline by c.networkMonitor.isOnline
                .collectAsState(initial = c.networkMonitor.isOnlineNow())

            // Add friend bottom sheet (opened by Home's + button)
            var showAddFriend by remember { mutableStateOf(false) }

            // Who opened my profile today (loaded when the steps card is held)
            var profileWatchers by remember { mutableStateOf<List<ProfileWatcher>>(emptyList()) }
            val watchersScope = rememberCoroutineScope()

            HomeScreen(
                stepsState = stepsState,
                connectionsState = connectionsState,
                onPermissionResult = { granted ->
                    if (granted) stepsViewModel.onPermissionGranted()
                    else stepsViewModel.onPermissionDenied()
                },
                onSync = { stepsViewModel.triggerSync() },
                onPeerClick = { peer ->
                    PeerProfileCache.putName(peer.id, peer.name)
                    navController.navigate(Routes.peerSteps(peer.id))
                },
                onConnectClick = { showAddFriend = true },
                onLogout = {
                    authViewModel.logout()
                    navController.navigate(Routes.WELCOME) { popUpTo(0) { inclusive = true } }
                },
                onDeleteAccount = {
                    stepsViewModel.deleteAccount(
                        onSuccess = {
                            authViewModel.logout()
                            navController.navigate(Routes.WELCOME) { popUpTo(0) { inclusive = true } }
                        },
                        onError = {
                            // silently ignore for now — can add a Snackbar later
                        }
                    )
                },
                ownIsLocked = ownIsLocked,
                ownLastUnlockedAtMs = ownLastUnlockedAtMs,
                peerStatuses = peerStatuses,
                isOffline = !isOnline,
                profileWatchers = profileWatchers,
                onShowWatchers = {
                    watchersScope.launch { fetchWatchers(c.apiService)?.let { profileWatchers = it } }
                },
                onDisconnect = { connectionsViewModel.disconnect(it) },
                onRequestConnect = { connectionsViewModel.requestConnect(it) },
                onCancelRequest = { connectionsViewModel.cancelRequest(it) },
                onAcceptRequest = { peer -> acceptOrConnect(connectionsViewModel, peer) },
                onDeclineRequest = { peer -> peer.requestId?.let { connectionsViewModel.declineRequest(it, peer.id) } },
                onUndoDisconnect = { connectionsViewModel.undoDisconnect() },
                onUndoGone = { connectionsViewModel.dismissUndo() },
                onMessageShown = { connectionsViewModel.consumeMessage() },
                onRequestsClick = { navController.navigate(Routes.REQUESTS) },
            )

            if (showAddFriend) {
                AddFriendSheet(
                    state = connectionsState,
                    onConnect = { code -> connectionsViewModel.connect(code) },
                    onDismiss = { showAddFriend = false },
                )
            }
        }

        // ── Connect Screen ────────────────────────────────────────────────────
        composable(Routes.CONNECT) {
            val connectionsViewModel: ConnectionsViewModel = viewModel(
                factory = ConnectionsViewModel.Factory(
                    connectUseCase = c.connectUseCase,
                    getConnectionsUseCase = c.getConnectionsUseCase,
                    tokenManager = c.tokenManager,
                    repository = c.connectionsRepository,
                )
            )
            val state by connectionsViewModel.state.collectAsState()
            ConnectScreen(
                state = state,
                onConnect = { code -> connectionsViewModel.connect(code) },
                onBack = { navController.popBackStack() }
            )
        }

        // ── Requests inbox ───────────────────────────────────────────────────
        composable(Routes.REQUESTS) { entry ->
            val connectionsViewModel = sharedConnectionsViewModel(navController, entry, c)
            val state by connectionsViewModel.state.collectAsState()
            LaunchedEffect(Unit) { connectionsViewModel.loadRequests() }
            RequestsScreen(
                requests = state.requests,
                onAccept = { connectionsViewModel.acceptRequest(it.id, it.fromId) },
                onDecline = { connectionsViewModel.declineRequest(it.id, it.fromId) },
                onBack = { navController.popBackStack() },
            )
        }

        // ── Peer Steps Screen ─────────────────────────────────────────────────
        composable(
            route = Routes.PEER_STEPS,
            arguments = listOf(navArgument("peerId") { type = NavType.StringType })
        ) { backStackEntry ->
            val peerId = backStackEntry.arguments?.getString("peerId") ?: return@composable

            val peerStepsViewModel: PeerStepsViewModel = viewModel(
                factory = PeerStepsViewModel.Factory(c.getPeerStepsUseCase, c.apiService, peerId)
            )
            val state by peerStepsViewModel.state.collectAsState()

            // Peer lock status — polled every 15s + updated via WebSocket events
            // isOnline drives the offline state in LockStatusWidget (heartbeat-based)
            val peerIsLocked by peerStepsViewModel.isLocked.collectAsState()
//            val peerIsOnline by peerStepsViewModel.isOnline.collectAsState()
            val peerLastUnlockedAtMs by peerStepsViewModel.lastUnlockedAtMs.collectAsState()

            // Tell the server this friend's profile was opened (it ignores repeats within 5 min)
            LaunchedEffect(peerId) { runCatching { c.apiService.recordProfileView(peerId) } }

            // Start auto-refreshing peer steps every 5s when this screen is visible
            LaunchedEffect(Unit) { peerStepsViewModel.startAutoRefresh() }

            // Same friends list as Home, so connect / disconnect shows here instantly too
            val connectionsViewModel = sharedConnectionsViewModel(navController, backStackEntry, c)
            val connectionsState by connectionsViewModel.state.collectAsState()
            val connection = connectionsState.connections.firstOrNull { it.id == peerId }

            PeerStepsScreen(
                state = state,
                onRefresh = { peerStepsViewModel.refresh() },
                onBack = { navController.popBackStack() },
                isLocked = peerIsLocked,
//                isOnline = peerIsOnline,
                lastUnlockedAtMs = peerLastUnlockedAtMs,
                connection = connection,
                onConnect = { connection?.let { connectionsViewModel.requestConnect(it) } },
                onCancelRequest = { connection?.let { connectionsViewModel.cancelRequest(it) } },
                onAcceptRequest = { connection?.let { acceptOrConnect(connectionsViewModel, it) } },
                onDeclineRequest = { connection?.requestId?.let { connectionsViewModel.declineRequest(it, peerId) } },
            )
        }
    }
}

/**
 * The Home screen's ConnectionsViewModel, reused by the friend profile and requests screens so
 * a tap on one screen shows on the others at once. Falls back to a screen-local one if Home
 * isn't on the back stack.
 */
@Composable
private fun sharedConnectionsViewModel(
    navController: androidx.navigation.NavHostController,
    entry: NavBackStackEntry,
    c: com.Consnow.AppContainer,
): ConnectionsViewModel {
    val owner = remember(entry) { runCatching { navController.getBackStackEntry(Routes.HOME) }.getOrDefault(entry) }
    return viewModel(
        viewModelStoreOwner = owner,
        factory = ConnectionsViewModel.Factory(
            connectUseCase = c.connectUseCase,
            getConnectionsUseCase = c.getConnectionsUseCase,
            tokenManager = c.tokenManager,
            repository = c.connectionsRepository,
        ),
    )
}

/** Accept their request; with no request id (list not refreshed yet) send ours, which connects at once. */
private fun acceptOrConnect(vm: ConnectionsViewModel, peer: PeerInfo) {
    val id = peer.requestId
    if (id != null) vm.acceptRequest(id, peer.id) else vm.requestConnect(peer)
}

/**
 * Show the permission priming screen after sign in, once per phone. Skipped (and remembered)
 * when everything is already allowed, e.g. an existing user signing in again.
 */
private fun needsPermissionPriming(context: android.content.Context): Boolean {
    if (AppPermissions.isPrimed(context)) return false
    if (AppPermissions.allGranted(context)) {
        AppPermissions.markPrimed(context)
        return false
    }
    return true
}

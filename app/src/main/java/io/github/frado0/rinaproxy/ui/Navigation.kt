package io.github.frado0.rinaproxy.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.frado0.rinaproxy.R
import io.github.frado0.rinaproxy.ui.components.StatusDot
import io.github.frado0.rinaproxy.ui.components.isWideLayout
import io.github.frado0.rinaproxy.ui.screens.AppsScreen
import io.github.frado0.rinaproxy.ui.screens.HomeScreen
import io.github.frado0.rinaproxy.ui.screens.LoggingScreen
import io.github.frado0.rinaproxy.ui.screens.ProfilesScreen
import io.github.frado0.rinaproxy.ui.screens.SettingsScreen
import io.github.frado0.rinaproxy.ui.theme.LocalRinaColors
import io.github.frado0.rinaproxy.vpn.RinaProxyVpnService
import io.github.frado0.rinaproxy.vpn.VpnStateHolder

/** The four main destinations of the bottom navigation. */
private enum class Destination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
) {
    HOME("home", R.string.nav_home, Icons.Rounded.Shield),
    PROFILES("profiles", R.string.nav_configs, Icons.Rounded.Dns),
    LOGGING("logging", R.string.nav_logging, Icons.Rounded.BarChart),
    SETTINGS("settings", R.string.nav_settings, Icons.Rounded.Settings),
}

/** Per-app proxy is a low-frequency setting, so it lives as a secondary page instead of occupying the bottom navigation. */
private const val ROUTE_PER_APP = "per-app"

@Composable
fun RinaRoot(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val vpnState by VpnStateHolder.state.collectAsStateWithLifecycle()

    // The system's VPN consent dialog: the tunnel can only be established after approval
    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            RinaProxyVpnService.start(context)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Declining does not affect connectivity; the notification bar just won't show status */ }

    val onToggleConnection: (Boolean) -> Unit = { isActive ->
        if (isActive) {
            RinaProxyVpnService.stop(context)
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            val prepareIntent = VpnService.prepare(context)
            if (prepareIntent == null) {
                RinaProxyVpnService.start(context)
            } else {
                vpnPermissionLauncher.launch(prepareIntent)
            }
        }
    }

    val wideLayout = isWideLayout()

    val navigateTo: (Destination) -> Unit = { destination ->
        if (destination == Destination.HOME) {
            navController.popBackStack(Destination.HOME.route, inclusive = false)
        } else {
            navController.navigate(destination.route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }
    val isSelected: (Destination) -> Boolean = { destination ->
        currentRoute?.hierarchy?.any { it.route == destination.route } == true
    }

    // The dock is the bottom of the screen: content ends at its top edge on every tab
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { scaffoldPadding ->
        val screenPadding = PaddingValues(
            top = scaffoldPadding.calculateTopPadding() + 8.dp,
            bottom = 16.dp,
        )
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f)) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (wideLayout) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                        ) {
                            Spacer(Modifier.weight(1f))
                            Destination.entries.forEach { destination ->
                                NavigationRailItem(
                                    selected = isSelected(destination),
                                    onClick = { navigateTo(destination) },
                                    icon = { Icon(destination.icon, contentDescription = null) },
                                    label = { Text(stringResource(destination.labelRes)) },
                                )
                            }
                            Spacer(Modifier.weight(1f))
                        }
                    }
                    NavHost(
                        navController = navController,
                        startDestination = Destination.HOME.route,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        composable(Destination.HOME.route) {
                            HomeScreen(
                                viewModel = viewModel,
                                contentPadding = screenPadding,
                                onToggleConnection = onToggleConnection,
                                onNavigateToProfiles = { navigateTo(Destination.PROFILES) },
                                onNavigateToPerApp = {
                                    navController.navigate(ROUTE_PER_APP) { launchSingleTop = true }
                                },
                            )
                        }
                        composable(Destination.PROFILES.route) {
                            ProfilesScreen(viewModel = viewModel, contentPadding = screenPadding)
                        }
                        composable(Destination.LOGGING.route) {
                            LoggingScreen(contentPadding = screenPadding)
                        }
                        composable(Destination.SETTINGS.route) {
                            SettingsScreen(
                                viewModel = viewModel,
                                contentPadding = screenPadding,
                                onOpenPerAppProxy = {
                                    navController.navigate(ROUTE_PER_APP) { launchSingleTop = true }
                                },
                            )
                        }
                        composable(ROUTE_PER_APP) {
                            AppsScreen(
                                contentPadding = screenPadding,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }

            // Docked navigation: sits at the bottom, content never slides underneath it
            if (!wideLayout) {
                FloatingDock(
                    currentRoute = currentRoute?.route,
                    tunnelActive = vpnState.isActive,
                    onSelect = navigateTo,
                    modifier = Modifier.navigationBarsPadding(),
                )
            }
        }
    }
}

/**
 * Floating glass pill navigation dock (prototype design #3): full-width rounded capsule with a
 * translucent background; the active item expands into a highlighted pill with text, the rest
 * show only icons.
 */
@Composable
private fun FloatingDock(
    currentRoute: String?,
    tunnelActive: Boolean,
    onSelect: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rina = LocalRinaColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = rina.dockBg,
            border = BorderStroke(1.dp, rina.dockBorder),
            shadowElevation = 18.dp,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .height(58.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Destination.entries.forEach { destination ->
                    val selected = currentRoute == destination.route
                    DockItem(
                        destination = destination,
                        selected = selected,
                        tunnelActive = tunnelActive,
                        onClick = { onSelect(destination) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DockItem(
    destination: Destination,
    selected: Boolean,
    tunnelActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rina = LocalRinaColors.current
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // The active item is a raised pill floating on the dock: shadow + highlight border for depth
        if (selected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(
                        elevation = 8.dp,
                        shape = CircleShape,
                        ambientColor = androidx.compose.ui.graphics.Color.Black,
                        spotColor = androidx.compose.ui.graphics.Color.Black,
                    )
                    .background(color = rina.pillActiveBg, shape = CircleShape)
                    .border(
                        width = 1.dp,
                        color = if (rina.isLight) {
                            androidx.compose.ui.graphics.Color.White.copy(alpha = 0.6f)
                        } else {
                            androidx.compose.ui.graphics.Color.White.copy(alpha = 0.35f)
                        },
                        shape = CircleShape,
                    ),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Box {
                Icon(
                    imageVector = destination.icon,
                    contentDescription = stringResource(destination.labelRes),
                    tint = if (selected) rina.pillActiveFg else rina.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
                if (destination == Destination.LOGGING && tunnelActive && !selected) {
                    StatusDot(
                        color = rina.accent,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 0.dp, end = 0.dp),
                    )
                }
            }
            AnimatedVisibility(
                visible = selected,
                enter = fadeIn() + expandHorizontally(),
                exit = fadeOut() + shrinkHorizontally(),
            ) {
                Text(
                    text = stringResource(destination.labelRes),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                    ),
                    color = rina.pillActiveFg,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

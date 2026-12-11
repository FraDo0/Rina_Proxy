package io.github.frado0.rinaproxy.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.frado0.rinaproxy.R
import io.github.frado0.rinaproxy.data.model.AppInfo
import io.github.frado0.rinaproxy.data.model.AppRoutingMode
import io.github.frado0.rinaproxy.ui.AppsViewModel
import io.github.frado0.rinaproxy.ui.components.AppIcon
import io.github.frado0.rinaproxy.ui.components.ResponsiveContainer
import io.github.frado0.rinaproxy.ui.components.RinaCard
import io.github.frado0.rinaproxy.ui.components.RinaPill
import io.github.frado0.rinaproxy.ui.components.RinaSectionLabel
import io.github.frado0.rinaproxy.ui.components.SwitchRow
import io.github.frado0.rinaproxy.ui.theme.LocalRinaColors
import io.github.frado0.rinaproxy.ui.theme.SfProFontFamily

@Composable
fun AppsScreen(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    viewModel: AppsViewModel = viewModel(factory = AppsViewModel.Factory),
) {
    val rina = LocalRinaColors.current
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val showSystemApps by viewModel.showSystemApps.collectAsStateWithLifecycle()

    var showCreateProfileDialog by remember { mutableStateOf(false) }
    var profileToRenameId by remember { mutableStateOf<String?>(null) }
    var profileToDeleteId by remember { mutableStateOf<String?>(null) }

    val selectionEnabled = settings.routingMode != AppRoutingMode.ALL

    val visibleApps = remember(apps, query, showSystemApps) {
        val list = apps.orEmpty()
        val filtered = if (showSystemApps) list else list.filterNot { it.isSystem }
        if (query.isBlank()) {
            filtered
        } else {
            val needle = query.trim().lowercase()
            filtered.filter {
                it.label.lowercase().contains(needle) || it.packageName.lowercase().contains(needle)
            }
        }
    }

    ResponsiveContainer {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = contentPadding.calculateTopPadding() + 8.dp,
                bottom = contentPadding.calculateBottomPadding() + 8.dp,
            ),
        ) {
            // Top: back button + title
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 12.dp),
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cancel),
                            tint = rina.textPrimary,
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.apps_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = rina.textPrimary,
                    )
                }
            }

            // Mode selection: 2x2 pill grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RinaSectionLabel(text = stringResource(R.string.apps_mode))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RinaPill(
                            text = stringResource(R.string.apps_mode_all),
                            selected = settings.routingMode == AppRoutingMode.ALL,
                            onClick = { viewModel.setMode(AppRoutingMode.ALL) },
                            contentPadding = 6.dp,
                            modifier = Modifier.weight(1f),
                        )
                        RinaPill(
                            text = stringResource(R.string.apps_mode_allow),
                            selected = settings.routingMode == AppRoutingMode.ALLOW,
                            onClick = { viewModel.setMode(AppRoutingMode.ALLOW) },
                            contentPadding = 6.dp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RinaPill(
                            text = stringResource(R.string.apps_mode_disallow),
                            selected = settings.routingMode == AppRoutingMode.DISALLOW,
                            onClick = { viewModel.setMode(AppRoutingMode.DISALLOW) },
                            contentPadding = 6.dp,
                            modifier = Modifier.weight(1f),
                        )
                        RinaPill(
                            text = stringResource(R.string.apps_mode_profiles),
                            selected = settings.routingMode == AppRoutingMode.PROFILES,
                            onClick = { viewModel.setMode(AppRoutingMode.PROFILES) },
                            contentPadding = 6.dp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        text = stringResource(settings.routingMode.descriptionRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = rina.textSecondary,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }

            // Custom profiles management area (shown in PROFILES or ALLOW mode)
            if (settings.routingMode == AppRoutingMode.PROFILES || settings.routingMode == AppRoutingMode.ALLOW) {
                item {
                    Spacer(Modifier.height(12.dp))
                    RinaCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.app_profiles_title),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = rina.sectionLabel,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "+ " + stringResource(R.string.create_app_profile),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = rina.sectionLabel,
                                    modifier = Modifier
                                        .clickable { showCreateProfileDialog = true }
                                        .padding(4.dp),
                                )
                            }

                            if (settings.appProfiles.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.no_app_profiles),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = rina.textSecondary,
                                )
                            } else {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(settings.appProfiles, key = { it.id }) { profile ->
                                        val isSelected = settings.activeAppProfileId == profile.id
                                        Surface(
                                            onClick = { viewModel.selectAppProfile(profile.id) },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isSelected) rina.pillActiveBg else rina.pillInactiveBg,
                                            contentColor = if (isSelected) rina.pillActiveFg else rina.pillInactiveFg,
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = profile.name + " (${profile.selectedApps.size})",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    ),
                                                )
                                                IconButton(
                                                    onClick = { profileToRenameId = profile.id },
                                                    modifier = Modifier.size(22.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Edit,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { profileToDeleteId = profile.id },
                                                    modifier = Modifier.size(22.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Delete,
                                                        contentDescription = null,
                                                        tint = rina.danger,
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                SwitchRow(
                    title = stringResource(R.string.apps_show_system),
                    checked = showSystemApps,
                    onCheckedChange = viewModel::setShowSystemApps,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            if (selectionEnabled) {
                item {
                    Spacer(Modifier.height(8.dp))
                    SearchField(
                        value = query,
                        onValueChange = viewModel::setQuery,
                        hint = stringResource(R.string.apps_search),
                    )
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = pluralStringResource(
                                R.plurals.apps_selected,
                                settings.selectedApps.size,
                                settings.selectedApps.size,
                            ),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = rina.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(R.string.apps_select_all),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = rina.sectionLabel,
                            modifier = Modifier
                                .clickable { viewModel.selectAll(visibleApps.map { it.packageName }) }
                                .padding(6.dp),
                        )
                        Text(
                            text = stringResource(R.string.apps_clear),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = rina.sectionLabel,
                            modifier = Modifier
                                .clickable(onClick = viewModel::clearSelection)
                                .padding(6.dp),
                        )
                    }
                }
            }

            if (apps == null) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (selectionEnabled) {
                items(visibleApps, key = { it.packageName }) { app ->
                    AppRow(
                        app = app,
                        checked = app.packageName in settings.selectedApps,
                        onToggle = { viewModel.toggleApp(app.packageName) },
                    )
                }
            }
        }
    }

    if (showCreateProfileDialog) {
        var profileName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateProfileDialog = false },
            title = { Text(stringResource(R.string.create_app_profile)) },
            text = {
                OutlinedTextField(
                    value = profileName,
                    onValueChange = { profileName = it },
                    label = { Text(stringResource(R.string.app_profile_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.createAppProfile(profileName)
                        showCreateProfileDialog = false
                    },
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateProfileDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (profileToRenameId != null) {
        val targetProfile = settings.appProfiles.firstOrNull { it.id == profileToRenameId }
        var newName by remember(targetProfile) { mutableStateOf(targetProfile?.name.orEmpty()) }
        AlertDialog(
            onDismissRequest = { profileToRenameId = null },
            title = { Text(stringResource(R.string.rename_app_profile)) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.app_profile_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        profileToRenameId?.let { id ->
                            viewModel.renameAppProfile(id, newName)
                        }
                        profileToRenameId = null
                    },
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { profileToRenameId = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (profileToDeleteId != null) {
        val targetProfile = settings.appProfiles.firstOrNull { it.id == profileToDeleteId }
        AlertDialog(
            onDismissRequest = { profileToDeleteId = null },
            title = { Text(stringResource(R.string.delete)) },
            text = {
                Text(stringResource(R.string.delete_app_profile_confirm, targetProfile?.name.orEmpty()))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        profileToDeleteId?.let(viewModel::deleteAppProfile)
                        profileToDeleteId = null
                    },
                ) {
                    Text(stringResource(R.string.delete), color = rina.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { profileToDeleteId = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

/** Rounded search field: well background + embedded magnifier. */
@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
) {
    val rina = LocalRinaColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = rina.card,
        border = BorderStroke(1.dp, rina.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = rina.textTertiary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = rina.textPrimary,
                    fontSize = 14.sp,
                ),
                cursorBrush = SolidColor(rina.accent),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) {
                            Text(
                                text = hint,
                                style = TextStyle(color = rina.textTertiary, fontSize = 14.sp),
                            )
                        }
                        inner()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AppRow(
    app: AppInfo,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val rina = LocalRinaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(packageName = app.packageName, modifier = Modifier.size(40.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = rina.textPrimary,
                maxLines = 1,
            )
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = SfProFontFamily),
                color = rina.textSecondary,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(8.dp))
        // Rounded checkbox
        Box(
            modifier = Modifier
                .size(22.dp)
                .border(
                    width = 2.dp,
                    color = if (checked) rina.pillActiveBg else rina.textTertiary,
                    shape = RoundedCornerShape(6.dp),
                )
                .background(
                    color = if (checked) rina.pillActiveBg else androidx.compose.ui.graphics.Color.Transparent,
                    shape = RoundedCornerShape(6.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = rina.pillActiveFg,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

private val AppRoutingMode.descriptionRes: Int
    get() = when (this) {
        AppRoutingMode.ALL -> R.string.apps_mode_all_desc
        AppRoutingMode.ALLOW -> R.string.apps_mode_allow_desc
        AppRoutingMode.DISALLOW -> R.string.apps_mode_disallow_desc
        AppRoutingMode.PROFILES -> R.string.apps_mode_profiles_desc
    }

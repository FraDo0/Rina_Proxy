package io.github.frado0.rinaproxy.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.frado0.rinaproxy.R
import io.github.frado0.rinaproxy.data.model.ProxyProfile
import io.github.frado0.rinaproxy.data.model.ProxyType
import io.github.frado0.rinaproxy.ui.MainViewModel
import io.github.frado0.rinaproxy.ui.components.ExtendedPillButton
import io.github.frado0.rinaproxy.ui.components.ResponsiveContainer
import io.github.frado0.rinaproxy.ui.components.RinaCard
import io.github.frado0.rinaproxy.ui.theme.LocalRinaColors
import io.github.frado0.rinaproxy.ui.theme.RinaDisplayFontFamily
import io.github.frado0.rinaproxy.ui.theme.RinaMonoFontFamily

@Composable
fun ProfilesScreen(
    viewModel: MainViewModel,
    contentPadding: PaddingValues,
) {
    val rina = LocalRinaColors.current
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()

    var editing by remember { mutableStateOf<ProxyProfile?>(null) }
    var pendingDelete by remember { mutableStateOf<ProxyProfile?>(null) }

    ResponsiveContainer {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .padding(top = contentPadding.calculateTopPadding() + 12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.profiles_title),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = RinaDisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = rina.textPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.profiles_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = rina.textSecondary,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.profiles_saved_count, profiles.size),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = RinaMonoFontFamily,
                            fontSize = 11.sp,
                        ),
                        color = rina.textTertiary,
                    )
                }

                Spacer(Modifier.height(14.dp))

                if (profiles.isEmpty()) {
                    EmptyProfiles(modifier = Modifier.fillMaxSize())
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(profiles, key = { it.id }) { profile ->
                            ProfileCard(
                                profile = profile,
                                selected = profile.id == activeProfile?.id,
                                onSelect = { viewModel.selectProfile(profile.id) },
                                onEdit = { editing = profile },
                                onDuplicate = { viewModel.duplicateProfile(profile) },
                                onDelete = { pendingDelete = profile },
                            )
                        }
                    }
                }
            }

            // Add button pinned to the bottom: a centered capsule floating above the pill navigation dock
            ExtendedPillButton(
                text = stringResource(R.string.profile_add),
                icon = Icons.Rounded.Add,
                onClick = {
                    editing = ProxyProfile(id = viewModel.newProfileId(), name = "")
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = contentPadding.calculateBottomPadding() + 10.dp),
            )
        }
    }

    editing?.let { profile ->
        ProfileEditorDialog(
            initial = profile,
            isNew = profiles.none { it.id == profile.id },
            onDismiss = { editing = null },
            onSave = {
                viewModel.saveProfile(it)
                editing = null
            },
        )
    }

    pendingDelete?.let { profile ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.profile_delete_title)) },
            text = { Text(stringResource(R.string.profile_delete_message, profile.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteProfile(profile.id)
                        pendingDelete = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.delete),
                        color = rina.danger,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun ProfileCard(
    profile: ProxyProfile,
    selected: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val rina = LocalRinaColors.current
    RinaCard(
        onClick = onSelect,
        containerColor = if (selected) rina.activeCardBg else null,
        borderColor = if (selected) rina.activeCardBorder else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // Radio selection indicator
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
                    .border(
                        width = 2.dp,
                        color = if (selected) rina.accent else rina.textTertiary,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(color = rina.accent, shape = CircleShape),
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = profile.name.ifBlank { profile.host },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = rina.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (selected) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = CircleShape,
                            color = rina.accent,
                        ) {
                            Text(
                                text = stringResource(R.string.profile_in_use),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                ),
                                color = rina.pillActiveFg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${profile.host}:${profile.port}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = RinaMonoFontFamily,
                            fontSize = 11.sp,
                        ),
                        color = rina.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(6.dp))
                    ProtocolBadge(profile.type)
                    if (profile.requiresAuth) {
                        Spacer(Modifier.width(6.dp))
                        AuthBadge()
                    }
                }
            }

            Row(
                modifier = Modifier.padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.profile_edit),
                        tint = rina.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                IconButton(onClick = onDuplicate, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(R.string.profile_duplicate),
                        tint = rina.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.delete),
                        tint = rina.danger,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/** Protocol badge: distinguishes SOCKS5 from HTTP at a glance, with fixed colors so theming doesn't wash it out. */
@Composable
private fun ProtocolBadge(type: ProxyType) {
    val dark = !LocalRinaColors.current.isLight
    val (container, content) = when {
        type == ProxyType.SOCKS5 ->
            if (dark) Color(0x26F472B6) to Color(0xFFF9A8D4)
            else Color(0x1AD81B60) to Color(0xFFBE185D)

        else ->
            if (dark) Color(0x2638BDF8) to Color(0xFF7DD3FC)
            else Color(0x1A1E88E5) to Color(0xFF1565C0)
    }
    Surface(
        color = container,
        contentColor = content,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, content.copy(alpha = 0.35f)),
    ) {
        Text(
            text = if (type == ProxyType.SOCKS5) "SOCKS5" else "HTTP",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = RinaMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
            ),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** AUTH badge: marks a profile that carries username/password credentials. */
@Composable
private fun AuthBadge() {
    val dark = !LocalRinaColors.current.isLight
    val (container, content) = if (dark) {
        Color(0x26F59E0B) to Color(0xFFFCD34D)
    } else {
        Color(0x1AF59E0B) to Color(0xFF92400E)
    }
    Surface(
        color = container,
        contentColor = content,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, content.copy(alpha = 0.35f)),
    ) {
        Text(
            text = "AUTH",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = RinaMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
            ),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun EmptyProfiles(modifier: Modifier = Modifier) {
    val rina = LocalRinaColors.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.profiles_empty),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = rina.textPrimary,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.profiles_empty_hint),
            style = MaterialTheme.typography.bodySmall,
            color = rina.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

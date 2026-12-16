package io.github.frado0.rinaproxy.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import io.github.frado0.rinaproxy.R
import io.github.frado0.rinaproxy.data.model.DnsMode
import io.github.frado0.rinaproxy.data.model.ProxyProfile
import io.github.frado0.rinaproxy.data.model.ProxyType
import io.github.frado0.rinaproxy.ui.components.RinaPill
import io.github.frado0.rinaproxy.ui.components.RinaSectionLabel
import io.github.frado0.rinaproxy.ui.components.RinaSwitch
import io.github.frado0.rinaproxy.ui.theme.LocalRinaColors
import io.github.frado0.rinaproxy.vpn.proxy.ProxyTestResult
import io.github.frado0.rinaproxy.vpn.proxy.ProxyTester

/**
 * Add / edit profile bottom sheet (prototype style #4): drag handle + form + bottom action bar.
 * Keeps all capabilities: connectivity test, authentication and DNS resolution modes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditorDialog(
    initial: ProxyProfile,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (ProxyProfile) -> Unit,
) {
    val rina = LocalRinaColors.current
    var name by remember { mutableStateOf(initial.name) }
    var type by remember { mutableStateOf(initial.type) }
    var host by remember { mutableStateOf(initial.host) }
    var port by remember { mutableStateOf(initial.port.toString()) }
    var username by remember { mutableStateOf(initial.username) }
    var password by remember { mutableStateOf(initial.password) }
    var tls by remember { mutableStateOf(initial.tls) }
    var udpOverSocks by remember { mutableStateOf(initial.udpOverSocks) }
    var dnsMode by remember { mutableStateOf(initial.dnsMode) }
    var passwordVisible by remember { mutableStateOf(false) }
    var validate by remember { mutableStateOf(false) }
    var testState by remember { mutableStateOf<TestState>(TestState.Idle) }

    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val portNumber = port.toIntOrNull()
    val nameError = validate && name.isBlank()
    val hostError = validate && host.isBlank()
    val portError = validate && (portNumber == null || portNumber !in 1..65535)

    fun currentProfile(): ProxyProfile = initial.copy(
        name = name.trim(),
        type = type,
        host = host.trim(),
        port = portNumber ?: 0,
        username = username.trim(),
        password = password,
        tls = tls,
        udpOverSocks = udpOverSocks,
        dnsMode = dnsMode,
    )

    fun trySave() {
        validate = true
        val validPort = port.toIntOrNull()
        if (name.isNotBlank() && host.isNotBlank() && validPort != null && validPort in 1..65535) {
            onSave(currentProfile())
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = rina.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding(),
        ) {
            // Sheet header: title + close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(if (isNew) R.string.profile_add else R.string.profile_edit),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = rina.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cancel),
                        tint = rina.textSecondary,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.profile_name)) },
                    singleLine = true,
                    isError = nameError,
                    supportingText = if (nameError) {
                        { Text(stringResource(R.string.error_name_required)) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                EditorSection(stringResource(R.string.profile_type)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProxyType.entries.forEach { candidate ->
                            RinaPill(
                                text = candidate.displayName,
                                selected = type == candidate,
                                onClick = {
                                    // While the port still holds the previous protocol's default, switch it to the new protocol's common port
                                    if (port == defaultPortFor(type).toString()) {
                                        port = defaultPortFor(candidate).toString()
                                    }
                                    type = candidate
                                },
                                contentPadding = 10.dp,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = it },
                            label = { Text(stringResource(R.string.profile_host)) },
                            singleLine = true,
                            isError = hostError,
                            supportingText = if (hostError) {
                                { Text(stringResource(R.string.error_host_required)) }
                            } else {
                                null
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.weight(2f),
                        )
                        OutlinedTextField(
                            value = port,
                            onValueChange = { input ->
                                port = input.filter { it.isDigit() }.take(5)
                            },
                            label = { Text(stringResource(R.string.profile_port)) },
                            singleLine = true,
                            isError = portError,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (portError) {
                        Text(
                            text = stringResource(R.string.error_port_invalid),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    if (type == ProxyType.SOCKS5) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.profile_udp),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = rina.textPrimary,
                                )
                                Text(
                                    text = stringResource(R.string.profile_udp_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = rina.textSecondary,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            RinaSwitch(
                                checked = udpOverSocks,
                                onCheckedChange = { udpOverSocks = it },
                            )
                        }
                    }
                }

                EditorSection(stringResource(R.string.profile_security)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.profile_tls),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = rina.textPrimary,
                            )
                            Text(
                                text = stringResource(R.string.profile_tls_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = rina.textSecondary,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        RinaSwitch(
                            checked = tls,
                            onCheckedChange = { tls = it },
                        )
                    }
                    // Credentials reach the proxy in the clear unless TLS wraps the connection
                    if (!tls && username.isNotBlank() && !host.trim().isLoopbackHost()) {
                        Text(
                            text = stringResource(R.string.profile_tls_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = rina.danger,
                        )
                    }
                }

                EditorSection(stringResource(R.string.profile_auth)) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text(stringResource(R.string.profile_username)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.profile_password)) },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                        ),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) {
                                        Icons.Rounded.VisibilityOff
                                    } else {
                                        Icons.Rounded.Visibility
                                    },
                                    contentDescription = null,
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                EditorSection(stringResource(R.string.profile_dns_mode)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DnsMode.entries.forEach { candidate ->
                            RinaPill(
                                text = stringResource(candidate.labelRes),
                                selected = dnsMode == candidate,
                                onClick = { dnsMode = candidate },
                                contentPadding = 10.dp,
                            )
                        }
                    }
                    Text(
                        text = stringResource(dnsMode.descriptionRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = rina.textSecondary,
                    )
                }
                Spacer(Modifier.size(4.dp))
            }

            // Bottom action bar: connectivity test result + Test / Save
            Surface(tonalElevation = 2.dp, color = rina.well) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (val state = testState) {
                        is TestState.Passed -> TestResultLine(
                            text = stringResource(
                                R.string.profile_test_success,
                                state.elapsedMillis,
                            ),
                            color = rina.accent,
                        )

                        is TestState.Failed -> TestResultLine(
                            text = state.reason,
                            color = rina.danger,
                        )

                        else -> Unit
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    testState = TestState.Running
                                    testState =
                                        when (val r = ProxyTester.test(currentProfile())) {
                                            is ProxyTestResult.Success ->
                                                TestState.Passed(r.elapsedMillis)

                                            is ProxyTestResult.Failure ->
                                                TestState.Failed(r.reason)
                                        }
                                }
                            },
                            enabled = testState != TestState.Running,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (testState == TestState.Running) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.profile_test_running))
                            } else {
                                Text(stringResource(R.string.profile_test))
                            }
                        }
                        Surface(
                            onClick = { trySave() },
                            shape = RoundedCornerShape(12.dp),
                            color = rina.primaryBtnBg,
                            contentColor = rina.primaryBtnFg,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = stringResource(R.string.save),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A field group in the editor: small heading + tightly packed content. */
@Composable
private fun EditorSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RinaSectionLabel(text = title)
        content()
    }
}

/** Connectivity test result line: emerald on success, error color on failure. */
@Composable
private fun TestResultLine(text: String, color: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

private fun defaultPortFor(type: ProxyType): Int = when (type) {
    ProxyType.SOCKS5 -> 1080
    ProxyType.HTTP -> 8080
}

/** UI state of the connectivity test. */
private sealed interface TestState {
    data object Idle : TestState
    data object Running : TestState
    data class Passed(val elapsedMillis: Long) : TestState
    data class Failed(val reason: String) : TestState
}

private val DnsMode.labelRes: Int
    get() = when (this) {
        DnsMode.PROXY -> R.string.dns_mode_proxy
        DnsMode.DIRECT -> R.string.dns_mode_direct
    }

private val DnsMode.descriptionRes: Int
    get() = when (this) {
        DnsMode.PROXY -> R.string.dns_mode_proxy_desc
        DnsMode.DIRECT -> R.string.dns_mode_direct_desc
    }

/** Loopback hosts never leave the device, so plaintext credentials never reach the network. */
private fun String.isLoopbackHost(): Boolean {
    val value = trim().removePrefix("[").removeSuffix("]")
    return value.equals("localhost", ignoreCase = true) ||
        value == "::1" ||
        value.startsWith("127.")
}

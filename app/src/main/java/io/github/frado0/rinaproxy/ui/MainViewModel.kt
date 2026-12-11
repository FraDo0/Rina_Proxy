package io.github.frado0.rinaproxy.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.frado0.rinaproxy.AppContainer
import io.github.frado0.rinaproxy.data.ProxyRepository
import io.github.frado0.rinaproxy.data.model.AppSettings
import io.github.frado0.rinaproxy.data.model.ProxyProfile
import io.github.frado0.rinaproxy.data.model.ThemeMode
import io.github.frado0.rinaproxy.vpn.VpnStateHolder
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(private val repository: ProxyRepository) : ViewModel() {

    val profiles: StateFlow<List<ProxyProfile>> = repository.profiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

    val activeProfile: StateFlow<ProxyProfile?> = repository.activeProfile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), null)

    val settings: StateFlow<AppSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), AppSettings())

    val vpnState = VpnStateHolder.state

    fun newProfileId(): String = repository.newProfileId()

    fun saveProfile(profile: ProxyProfile) {
        viewModelScope.launch { repository.upsertProfile(profile) }
    }

    fun deleteProfile(id: String) {
        viewModelScope.launch { repository.deleteProfile(id) }
    }

    fun selectProfile(id: String) {
        viewModelScope.launch { repository.setActiveProfile(id) }
    }

    fun duplicateProfile(profile: ProxyProfile) {
        viewModelScope.launch {
            repository.upsertProfile(
                profile.copy(id = repository.newProfileId(), name = "${profile.name} (2)"),
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) = update { it.copy(themeMode = mode) }

    fun setDynamicColor(enabled: Boolean) = update { it.copy(dynamicColor = enabled) }

    fun setDnsServer(value: String) = update { it.copy(dnsServer = value) }

    fun setMtu(value: Int) = update { it.copy(mtu = value.coerceIn(576, 9000)) }

    fun setEnableIpv6(enabled: Boolean) = update { it.copy(enableIpv6 = enabled) }

    fun setBypassLan(enabled: Boolean) = update { it.copy(bypassLan = enabled) }

    fun setAutoStart(enabled: Boolean) = update { it.copy(autoStart = enabled) }

    fun setStopOnNetworkLoss(enabled: Boolean) = update { it.copy(stopOnNetworkLoss = enabled) }

    fun setGameModeEnabled(enabled: Boolean) = update {
        it.copy(
            gameModeEnabled = enabled,
            routingMode = if (enabled) io.github.frado0.rinaproxy.data.model.AppRoutingMode.ALLOW else it.routingMode,
        )
    }

    fun setAutoRecoveryEnabled(enabled: Boolean) = update { it.copy(autoRecoveryEnabled = enabled) }

    fun setAutoRefreshMode(mode: io.github.frado0.rinaproxy.data.model.AutoRefreshMode) = update {
        it.copy(autoRefreshMode = mode)
    }

    fun setConnectionPreset(preset: io.github.frado0.rinaproxy.data.model.ConnectionPreset) = update {
        it.copy(connectionPreset = preset)
    }

    fun setLimitMode(mode: io.github.frado0.rinaproxy.data.model.LimitMode) = update {
        it.copy(limitMode = mode)
    }

    fun setUploadLimitBytes(bytes: Long) = update {
        it.copy(uploadLimitBytes = bytes.coerceAtLeast(0L))
    }

    fun setDownloadLimitBytes(bytes: Long) = update {
        it.copy(downloadLimitBytes = bytes.coerceAtLeast(0L))
    }

    fun setUploadProtectionEnabled(enabled: Boolean) = update { it.copy(uploadProtectionEnabled = enabled) }

    fun setTargetQueueDelayMs(delayMs: Int) = update { it.copy(targetQueueDelayMs = delayMs.coerceIn(5, 500)) }

    fun setFairQueuingEnabled(enabled: Boolean) = update { it.copy(fairQueuingEnabled = enabled) }

    fun resetSettings() = update {
        // Appearance preferences are personal habits; do not wipe them when resetting network parameters
        AppSettings(
            themeMode = it.themeMode,
            dynamicColor = it.dynamicColor,
            routingMode = it.routingMode,
            selectedApps = it.selectedApps,
        )
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { repository.updateSettings(transform) }
    }

    companion object {
        private const val STOP_TIMEOUT = 5_000L

        val Factory = viewModelFactory {
            initializer { MainViewModel(AppContainer.proxyRepository) }
        }
    }
}

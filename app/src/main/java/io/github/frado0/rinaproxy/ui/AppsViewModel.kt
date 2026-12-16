package io.github.frado0.rinaproxy.ui

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.frado0.rinaproxy.AppContainer
import io.github.frado0.rinaproxy.data.AppListRepository
import io.github.frado0.rinaproxy.data.ProxyRepository
import io.github.frado0.rinaproxy.data.model.AppInfo
import io.github.frado0.rinaproxy.data.model.AppRoutingMode
import io.github.frado0.rinaproxy.data.model.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppsViewModel(
    private val repository: ProxyRepository,
    private val appListRepository: AppListRepository,
) : ViewModel() {

    private val _apps = MutableStateFlow<List<AppInfo>?>(null)

    /** null means still loading — the first enumeration of installed packages can take a second or two on-device. */
    val apps: StateFlow<List<AppInfo>?> = _apps.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _showSystemApps = MutableStateFlow(false)
    val showSystemApps: StateFlow<Boolean> = _showSystemApps.asStateFlow()

    /**
     * Telling which app owns a connection needs [android.net.ConnectivityManager.getConnectionOwnerUid]
     * (API 31+). Below that the allow-list kill-switch cannot be enforced, so the UI says so.
     */
    val perAppResolveSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val settings: StateFlow<AppSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    init {
        viewModelScope.launch { _apps.value = appListRepository.loadApps() }
    }

    fun setQuery(value: String) {
        _query.value = value
    }

    fun setShowSystemApps(value: Boolean) {
        _showSystemApps.value = value
    }

    fun setMode(mode: AppRoutingMode) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(routingMode = mode) }
        }
    }

    fun toggleApp(packageName: String) {
        viewModelScope.launch {
            repository.updateSettings { current ->
                val updatedApps = current.selectedApps.toMutableSet()
                if (!updatedApps.add(packageName)) updatedApps.remove(packageName)
                current.copy(selectedApps = updatedApps)
            }
        }
    }

    fun selectAll(packages: List<String>) {
        viewModelScope.launch {
            repository.updateSettings { current ->
                current.copy(selectedApps = current.selectedApps + packages)
            }
        }
    }

    fun clearSelection() {
        viewModelScope.launch {
            repository.updateSettings { it.copy(selectedApps = emptySet()) }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                AppsViewModel(AppContainer.proxyRepository, AppContainer.appListRepository)
            }
        }
    }
}

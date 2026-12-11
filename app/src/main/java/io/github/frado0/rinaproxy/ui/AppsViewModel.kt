package io.github.frado0.rinaproxy.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.frado0.rinaproxy.AppContainer
import io.github.frado0.rinaproxy.data.AppListRepository
import io.github.frado0.rinaproxy.data.ProxyRepository
import io.github.frado0.rinaproxy.data.model.AppInfo
import io.github.frado0.rinaproxy.data.model.AppProfile
import io.github.frado0.rinaproxy.data.model.AppRoutingMode
import io.github.frado0.rinaproxy.data.model.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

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
        viewModelScope.launch { repository.updateSettings { it.copy(routingMode = mode) } }
    }

    fun createAppProfile(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.updateSettings { current ->
                val newProfile = AppProfile(id = UUID.randomUUID().toString(), name = name.trim())
                val updatedProfiles = current.appProfiles + newProfile
                current.copy(
                    appProfiles = updatedProfiles,
                    activeAppProfileId = newProfile.id,
                    selectedApps = newProfile.selectedApps,
                )
            }
        }
    }

    fun selectAppProfile(profileId: String) {
        viewModelScope.launch {
            repository.updateSettings { current ->
                val target = current.appProfiles.firstOrNull { it.id == profileId }
                current.copy(
                    activeAppProfileId = profileId,
                    selectedApps = target?.selectedApps ?: emptySet(),
                )
            }
        }
    }

    fun renameAppProfile(profileId: String, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            repository.updateSettings { current ->
                val updatedProfiles = current.appProfiles.map { prof ->
                    if (prof.id == profileId) prof.copy(name = newName.trim()) else prof
                }
                current.copy(appProfiles = updatedProfiles)
            }
        }
    }

    fun deleteAppProfile(profileId: String) {
        viewModelScope.launch {
            repository.updateSettings { current ->
                val updatedProfiles = current.appProfiles.filterNot { it.id == profileId }
                val nextActive = updatedProfiles.firstOrNull()
                current.copy(
                    appProfiles = updatedProfiles,
                    activeAppProfileId = nextActive?.id,
                    selectedApps = nextActive?.selectedApps ?: emptySet(),
                )
            }
        }
    }

    fun toggleApp(packageName: String) {
        viewModelScope.launch {
            repository.updateSettings { current ->
                val updatedApps = current.selectedApps.toMutableSet()
                if (!updatedApps.add(packageName)) updatedApps.remove(packageName)

                val activeId = current.activeAppProfileId
                val updatedProfiles = current.appProfiles.map { prof ->
                    if (prof.id == activeId) prof.copy(selectedApps = updatedApps) else prof
                }

                current.copy(
                    selectedApps = updatedApps,
                    appProfiles = updatedProfiles,
                )
            }
        }
    }

    fun selectAll(packages: List<String>) {
        viewModelScope.launch {
            repository.updateSettings { current ->
                val updatedApps = current.selectedApps + packages
                val activeId = current.activeAppProfileId
                val updatedProfiles = current.appProfiles.map { prof ->
                    if (prof.id == activeId) prof.copy(selectedApps = updatedApps) else prof
                }
                current.copy(selectedApps = updatedApps, appProfiles = updatedProfiles)
            }
        }
    }

    fun clearSelection() {
        viewModelScope.launch {
            repository.updateSettings { current ->
                val activeId = current.activeAppProfileId
                val updatedProfiles = current.appProfiles.map { prof ->
                    if (prof.id == activeId) prof.copy(selectedApps = emptySet()) else prof
                }
                current.copy(selectedApps = emptySet(), appProfiles = updatedProfiles)
            }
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

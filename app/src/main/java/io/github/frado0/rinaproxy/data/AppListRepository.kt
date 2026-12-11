package io.github.frado0.rinaproxy.data

import android.Manifest
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import io.github.frado0.rinaproxy.data.model.AppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads installed apps that can take part in per-app proxying. */
class AppListRepository(context: Context) {

    private val appContext = context.applicationContext
    private val ownPackage = appContext.packageName

    /**
     * Only returns apps that request the INTERNET permission — apps without it are
     * pointless in the list, and [android.net.VpnService.Builder.addAllowedApplication]
     * would have no effect on them anyway.
     */
    suspend fun loadApps(): List<AppInfo> = withContext(Dispatchers.IO) {
        val pm = appContext.packageManager
        val packages = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
        packages.asSequence()
            .filter { it.packageName != ownPackage }
            .filter { pkg ->
                pkg.requestedPermissions?.any { it == Manifest.permission.INTERNET } == true
            }
            .mapNotNull { pkg ->
                val info = pkg.applicationInfo ?: return@mapNotNull null
                AppInfo(
                    packageName = pkg.packageName,
                    label = runCatching { pm.getApplicationLabel(info).toString() }
                        .getOrDefault(pkg.packageName),
                    isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                )
            }
            .sortedWith(compareBy({ it.isSystem }, { it.label.lowercase() }))
            .toList()
    }
}

package io.github.frado0.rinaproxy.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.util.Log
import io.github.frado0.rinaproxy.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Reconnects on demand after boot or app update. */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val (profile, settings) = AppContainer.proxyRepository.snapshot()
                if (!settings.autoStart || profile == null) return@launch
                // Cannot start silently before the VPN permission has been granted; the user must connect manually once
                if (VpnService.prepare(appContext) != null) {
                    Log.i(TAG, "VPN permission not granted yet, skipping auto-connect")
                    return@launch
                }
                RinaProxyVpnService.start(appContext)
            } catch (e: Exception) {
                // Some system versions restrict starting foreground services during boot; fail quietly
                Log.w(TAG, "Auto-connect failed: ${e.message}")
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val TAG = "BootReceiver"
    }
}

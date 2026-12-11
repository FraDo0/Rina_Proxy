package io.github.frado0.rinaproxy.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Handles the "disconnect" action on the notification. */
class VpnControlReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_STOP) {
            RinaProxyVpnService.stop(context)
        }
    }

    companion object {
        const val ACTION_STOP = "io.github.frado0.rinaproxy.action.NOTIFICATION_STOP"
    }
}

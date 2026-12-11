package io.github.frado0.rinaproxy

import android.app.Application
import io.github.frado0.rinaproxy.vpn.VpnNotifications

class RinaProxyApp : Application() {

    override fun onCreate() {
        super.onCreate()
        AppContainer.init(this)
        VpnNotifications.ensureChannel(this)
    }
}

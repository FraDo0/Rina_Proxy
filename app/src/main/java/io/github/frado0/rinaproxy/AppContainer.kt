package io.github.frado0.rinaproxy

import android.content.Context
import io.github.frado0.rinaproxy.data.AppListRepository
import io.github.frado0.rinaproxy.data.ProxyRepository

/**
 * Minimal dependency container.
 *
 * This app has a single process, two repositories and one foreground service;
 * Hilt would be overhead, so a hand-written container is enough and fully controllable.
 */
object AppContainer {

    private lateinit var appContext: Context

    val proxyRepository: ProxyRepository by lazy { ProxyRepository(appContext) }

    val appListRepository: AppListRepository by lazy { AppListRepository(appContext) }

    fun init(context: Context) {
        appContext = context.applicationContext
    }
}

package io.github.frado0.rinaproxy.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.Process
import androidx.core.content.getSystemService
import io.github.frado0.rinaproxy.vpn.net.SessionKey
import io.github.frado0.rinaproxy.vpn.net.toInetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap

/**
 * Determines which app initiated a given connection.
 *
 * Uses [ConnectivityManager.getConnectionOwnerUid] to look up the owner UID of a
 * 4-tuple; that API only exists on Android 12 (S)+, older systems show "unknown app".
 */
class AppResolver(context: Context) {

    private val connectivityManager = context.applicationContext.getSystemService<ConnectivityManager>()
    private val packageManager = context.applicationContext.packageManager

    /** UID → package name. The lookup crosses processes, so cache it to avoid paying the cost per connection. */
    private val packagesByUid = ConcurrentHashMap<Int, String>()

    val isSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun resolve(protocol: Int, key: SessionKey): String? {
        if (!isSupported) return null
        val manager = connectivityManager ?: return null

        val uid = try {
            manager.getConnectionOwnerUid(
                protocol,
                InetSocketAddress(key.sourceIp.toInetAddress(), key.sourcePort),
                InetSocketAddress(key.destIp.toInetAddress(), key.destPort),
            )
        } catch (e: Exception) {
            // Some custom ROMs throw SecurityException here; degrade to unknown
            return null
        }
        if (uid == Process.INVALID_UID || uid <= 0) return null

        val cached = packagesByUid[uid]
        if (cached != null) return cached.ifEmpty { null }

        val resolved = runCatching { packageManager.getPackagesForUid(uid)?.firstOrNull() }
            .getOrNull()
            .orEmpty()
        packagesByUid[uid] = resolved
        return resolved.ifEmpty { null }
    }
}

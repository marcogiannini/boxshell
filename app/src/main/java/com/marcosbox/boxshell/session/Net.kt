package com.marcosbox.boxshell.session

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager

/** Stato della rete del dispositivo. Si legge e si modifica solo dal thread principale. */
object Net {
    enum class Kind { NONE, WIFI, MOBILE, OTHER }

    /** Interruzione: [end] vale 0 finché la rete non torna. */
    class Drop(val start: Long, var end: Long = 0)

    var kind = Kind.OTHER; private set
    val online: Boolean get() = kind != Kind.NONE
    val drops = ArrayList<Drop>()

    private lateinit var wifi: WifiManager

    fun init(c: Context) {
        wifi = c.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val now = cm.activeNetwork
        kind = if (now == null) Kind.NONE else kind(cm.getNetworkCapabilities(now))
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = set(kind(cm.getNetworkCapabilities(network)))
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = set(kind(caps))
            override fun onLost(network: Network) = set(Kind.NONE)
        }, Sessions.main)
    }

    private fun kind(c: NetworkCapabilities?) = when {
        c == null -> Kind.OTHER
        c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Kind.WIFI
        c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Kind.MOBILE
        else -> Kind.OTHER
    }

    private fun set(k: Kind) {
        if (k == kind) return
        val was = online
        kind = k
        val t = System.currentTimeMillis()
        if (was && !online) { drops.add(Drop(t)); if (drops.size > 20) drops.removeAt(0) }
        if (!was && online) {
            drops.lastOrNull()?.let { if (it.end == 0L) it.end = t }
            Sessions.all.forEach { it.networkBack() }
        }
        Sessions.changed()
    }

    /** Forza del Wi-Fi da 0 a 3, oppure -1 se non si conosce. */
    fun level(): Int {
        if (kind != Kind.WIFI) return -1
        @Suppress("DEPRECATION") val r = try { wifi.connectionInfo?.rssi ?: 0 } catch (e: RuntimeException) { 0 }
        return when { r >= 0 || r <= -127 -> -1; r >= -60 -> 3; r >= -70 -> 2; r >= -80 -> 1; else -> 0 }
    }
}

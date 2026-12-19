package com.example.diagnostic

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import java.net.InetAddress

internal enum class AdbService(val type: String) {
    PAIR("_adb-tls-pairing._tcp."), CONNECT("_adb-tls-connect._tcp.")
}

internal data class NsdPorts(val pair: Int, val connect: Int)

/** Names identify live DNS-SD events only; they never establish device identity. */
internal class LocalCandidates(private val openedAt: Long) {
    private data class Entry(val kind: AdbService, val name: String, val id: Int, val port: Int?)
    private val entries = mutableMapOf<Pair<AdbService, String>, Entry>()
    private var nextId = 0
    private var lastChange = openedAt
    private var failed = false

    @Synchronized fun fail() { failed = true }
    @Synchronized fun found(kind: AdbService, name: String, now: Long): Int? {
        if (!active(now) || name.isBlank()) return null
        val key = kind to name
        if (key in entries) return null
        if (entries.size >= 24) { fail(); return null }
        val id = ++nextId
        entries[key] = Entry(kind, name, id, null)
        lastChange = now
        return id
    }

    @Synchronized fun lost(kind: AdbService, name: String, now: Long) {
        if (entries.remove(kind to name) != null) lastChange = now
    }

    @Synchronized fun resolved(kind: AdbService, name: String, id: Int, hosts: Set<String>, device: Set<String>, port: Int, now: Long) {
        val key = kind to name
        val entry = entries[key]?.takeIf { it.id == id } ?: return
        if (hosts.isEmpty() || hosts.any { it !in device } || port !in 1024..65535) entries.remove(key)
        else entries[key] = entry.copy(port = port)
        lastChange = now
    }

    @Synchronized fun active(now: Long): Boolean = !failed && now - openedAt in 0..90_000L

    private fun one(kind: AdbService): Int? = entries.values.filter { it.kind == kind }.singleOrNull()?.port

    @Synchronized fun select(now: Long): NsdPorts? {
        if (!active(now) || now - lastChange < 750L) return null
        val a = one(AdbService.PAIR) ?: return null
        val b = one(AdbService.CONNECT) ?: return null
        if (a == b) return null
        return NsdPorts(a, b)
    }

    /** A pairing service can be withdrawn as soon as pairing completes. Connect must still be unambiguous. */
    @Synchronized fun connectionStillSelected(port: Int, now: Long): Boolean =
        active(now) && one(AdbService.CONNECT) == port
}

internal class LocalNsd(
    context: Context,
    private val handler: Handler,
    private val onFailure: () -> Unit,
) {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private val candidates = LocalCandidates(SystemClock.elapsedRealtime())
    private val listeners = mutableListOf<NsdManager.DiscoveryListener>()
    private data class Pending(val role: AdbService, val name: String, val id: Int, val info: NsdServiceInfo)
    private val pending = ArrayDeque<Pending>()
    private var resolving = false
    @Volatile private var running = false
    private var device: Set<String> = emptySet()

    fun start(): Boolean {
        val initial = wifiAddresses()
        if (nsd == null || initial.isEmpty()) return false
        device = initial
        running = true
        return try {
            for (role in AdbService.entries) {
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(type: String) = Unit
                    override fun onDiscoveryStopped(type: String) = Unit
                    override fun onStartDiscoveryFailed(type: String, error: Int) { handler.post { fail() } }
                    override fun onStopDiscoveryFailed(type: String, error: Int) { handler.post { fail() } }
                    override fun onServiceLost(info: NsdServiceInfo) {
                        handler.post { if (running) candidates.lost(role, info.serviceName, SystemClock.elapsedRealtime()) }
                    }
                    override fun onServiceFound(info: NsdServiceInfo) {
                        handler.post {
                            if (!running || info.serviceType.trimEnd('.') != role.type.trimEnd('.')) return@post
                            val id = candidates.found(role, info.serviceName, SystemClock.elapsedRealtime()) ?: return@post
                            pending.addLast(Pending(role, info.serviceName, id, info))
                            if (pending.size > 24) fail() else resolveNext()
                        }
                    }
                }
                nsd.discoverServices(role.type, NsdManager.PROTOCOL_DNS_SD, listener)
                listeners.add(listener)
            }
            true
        } catch (_: Exception) { stop(); false }
    }

    @Suppress("DEPRECATION")
    private fun resolveNext() {
        if (!running || resolving || pending.isEmpty()) return
        val item = pending.removeFirst()
        resolving = true
        try {
            checkNotNull(nsd).resolveService(item.info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, error: Int) {
                    // A failed unresolved candidate cannot silently make a role unique.
                    handler.post { resolving = false; resolveNext() }
                }
                override fun onServiceResolved(info: NsdServiceInfo) {
                    handler.post {
                        resolving = false
                        if (!running) return@post
                        val hosts: List<InetAddress> = if (Build.VERSION.SDK_INT >= 34) info.hostAddresses else listOfNotNull(info.host)
                        val addresses = hosts.map { key(it) }.toSet()
                        candidates.resolved(item.role, item.name, item.id, addresses, device, info.port, SystemClock.elapsedRealtime())
                        resolveNext()
                    }
                }
            })
        } catch (_: Exception) { fail() }
    }

    fun select(): NsdPorts? = if (running && unchangedWifi()) candidates.select(SystemClock.elapsedRealtime()) else null
    fun connectStillValid(port: Int): Boolean =
        running && unchangedWifi() && candidates.connectionStillSelected(port, SystemClock.elapsedRealtime())

    private fun unchangedWifi() = device.isNotEmpty() && device == wifiAddresses()
    private fun key(address: InetAddress): String = address.address.joinToString(",")
    @Suppress("DEPRECATION")
    private fun wifiAddresses(): Set<String> {
        val manager = cm ?: return emptySet()
        return try {
            manager.allNetworks.flatMap { network ->
                if (manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) emptyList()
                else manager.getLinkProperties(network)?.linkAddresses.orEmpty().mapNotNull {
                    val a = it.address
                    if (a.isLoopbackAddress || a.isAnyLocalAddress || a.isMulticastAddress) null else key(a)
                }
            }.toSet()
        } catch (_: Exception) { emptySet() }
    }

    private fun fail() {
        if (!running) return
        candidates.fail()
        stop()
        onFailure()
    }

    fun stop() {
        running = false
        candidates.fail()
        listeners.forEach { runCatching { nsd?.stopServiceDiscovery(it) } }
        listeners.clear()
        pending.clear()
    }
}

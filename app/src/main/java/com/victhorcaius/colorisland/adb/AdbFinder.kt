/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.quietly
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/** The debugging service listens on another port each time, and tells the network which one. */
internal object AdbFinder {
    const val PAIRING = "_adb-tls-pairing._tcp"
    const val CONNECT = "_adb-tls-connect._tcp"
    private const val TAG = "AdbFinder"

    /** The ports this phone itself announces for [type], as they come. Looks for as long as somebody listens. */
    fun ports(context: Context, type: String): Flow<Int> = callbackFlow {
        val manager = context.getSystemService(NsdManager::class.java)
        // Older versions look at one service at a time and refuse the next one meanwhile
        val waiting = ArrayDeque<NsdServiceInfo>()
        var busy = false
        fun next() {
            val service = synchronized(waiting) {
                if (busy) return
                waiting.poll()?.also { busy = true }
            } ?: return
            val answer = object : NsdManager.ResolveListener {
                private fun done() {
                    synchronized(waiting) { busy = false }
                    next()
                }

                override fun onResolveFailed(info: NsdServiceInfo, code: Int) {
                    AppLogRecorder.w(TAG, "$type not resolved: $code")
                    done()
                }

                override fun onServiceResolved(info: NsdServiceInfo) {
                    @Suppress("DEPRECATION") val host = info.host
                    if (host != null && isOurs(host) && isTaken(info.port)) trySend(info.port)
                    done()
                }
            }
            @Suppress("DEPRECATION")
            quietly { manager.resolveService(service, answer) } ?: synchronized(waiting) { busy = false }
        }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) = Unit
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onStopDiscoveryFailed(type: String, code: Int) = Unit
            override fun onServiceLost(info: NsdServiceInfo) = Unit

            override fun onStartDiscoveryFailed(type: String, code: Int) {
                AppLogRecorder.w(TAG, "$type not looked for: $code")
                close()
            }

            override fun onServiceFound(info: NsdServiceInfo) {
                synchronized(waiting) { waiting.add(info) }
                next()
            }
        }
        manager.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
        awaitClose { quietly { manager.stopServiceDiscovery(listener) } }
    }.conflate()

    private fun isOurs(host: InetAddress): Boolean = quietly(false) {
        host.isLoopbackAddress || NetworkInterface.getNetworkInterfaces().asSequence().any { net ->
            net.inetAddresses.asSequence().any { it.hostAddress?.substringBefore('%') == host.hostAddress?.substringBefore('%') }
        }
    }

    /** Somebody listens there. What was announced can be long gone. */
    private fun isTaken(port: Int): Boolean = try {
        ServerSocket().use { it.bind(InetSocketAddress(LOOPBACK, port), 1) }
        false
    } catch (e: IOException) {
        true
    }

    /** Some phones announce nothing. Asking every port of the own phone takes a second or two. */
    suspend fun scan(key: AdbKey): AdbConnection? = coroutineScope {
        val next = AtomicInteger(PORTS.first)
        val found = AtomicReference<AdbConnection?>(null)
        var unknown: NotPaired? = null
        List(SCANNERS) {
            launch(Dispatchers.IO) {
                while (found.get() == null) {
                    val port = next.getAndIncrement()
                    if (port > PORTS.last) break
                    if (!answers(port)) continue
                    val line = AdbConnection(key)
                    try {
                        line.connect(port, timeoutMs = 6_000)
                        if (found.compareAndSet(null, line)) break
                    } catch (e: NotPaired) {
                        unknown = e
                    } catch (e: IOException) {
                        // Somebody else lives there
                    }
                    line.close()
                }
            }
        }.joinAll()
        found.get() ?: unknown?.let { throw it }
    }

    private fun answers(port: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(LOOPBACK, port), 200) }
        true
    } catch (e: IOException) {
        false
    }

    private val PORTS = 30_000..61_000
    private const val SCANNERS = 8
}

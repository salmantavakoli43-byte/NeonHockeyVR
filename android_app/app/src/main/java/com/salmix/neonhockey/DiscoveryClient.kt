package com.salmix.neonhockey

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import kotlin.concurrent.thread

object DiscoveryClient {
    private const val UDP_PORT = 4210

    fun discoverPc(playerId: Int, timeoutMs: Int = 2200, onResult: (String?) -> Unit) {
        thread(start = true) {
            var foundIp: String? = null
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket().apply {
                    broadcast = true
                    soTimeout = 450
                }
                val payload = "HOCKEY_HELLO:$playerId".toByteArray(Charsets.UTF_8)
                val targets = collectBroadcastAddresses()

                val deadline = System.currentTimeMillis() + timeoutMs
                val buf = ByteArray(256)

                while (System.currentTimeMillis() < deadline && foundIp == null) {
                    for (addr in targets) {
                        try {
                            socket.send(DatagramPacket(payload, payload.size, addr, UDP_PORT))
                        } catch (_: Exception) {
                        }
                    }

                    try {
                        val resp = DatagramPacket(buf, buf.size)
                        socket.receive(resp)
                        val msg = String(resp.data, 0, resp.length, Charsets.UTF_8).trim()
                        if (msg.startsWith("HOCKEY_SRV")) {
                            val parts = msg.split(":")
                            foundIp = if (parts.size >= 3 && parts[2].isNotBlank()) {
                                parts[2]
                            } else {
                                resp.address.hostAddress
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
            } catch (_: Exception) {
            } finally {
                try {
                    socket?.close()
                } catch (_: Exception) {
                }
            }
            onResult(foundIp)
        }
    }

    private fun collectBroadcastAddresses(): List<InetAddress> {
        val list = linkedSetOf<InetAddress>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (iface.isLoopback || !iface.isUp) continue
                for (ifaceAddr in iface.interfaceAddresses) {
                    val addr = ifaceAddr.address
                    val bcast = ifaceAddr.broadcast
                    if (addr is Inet4Address && bcast != null) {
                        list.add(bcast)
                    }
                }
            }
        } catch (_: Exception) {
        }
        try {
            list.add(InetAddress.getByName("255.255.255.255"))
        } catch (_: Exception) {
        }
        return list.toList()
    }
}

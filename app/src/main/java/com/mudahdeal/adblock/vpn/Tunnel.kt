package com.mudahdeal.adblock.vpn

import android.os.ParcelFileDescriptor

/** Antarmuka VPN beserta proxy DNS yang melayaninya. */
class Tunnel(private val descriptor: ParcelFileDescriptor, val proxy: DnsProxy) {
    private val thread = Thread(proxy, "dns-proxy").apply { start() }

    fun close() {
        proxy.stop()
        thread.join()
        descriptor.close()
    }
}

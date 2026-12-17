package com.mudahdeal.adblock.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.system.OsConstants.AF_INET6
import android.util.Log
import com.mudahdeal.adblock.AdBlockApp
import com.mudahdeal.adblock.BuildConfig
import com.mudahdeal.adblock.R
import com.mudahdeal.adblock.ui.MainActivity
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit

/** VPN lokal yang hanya menerima permintaan DNS. Trafik lain tetap lewat jaringan biasa. */
class AdBlockVpnService : VpnService() {
    private val app get() = application as AdBlockApp
    private val worker = Executors.newSingleThreadScheduledExecutor()
    private val connectivity by lazy { getSystemService(ConnectivityManager::class.java) }
    private val fallbackServers by lazy { BuildConfig.FALLBACK_DNS.split(',').map(InetAddress::getByName) }

    @Volatile
    private var tunnel: Tunnel? = null

    @Volatile
    private var networkServers: List<InetAddress> = emptyList()
    private var currentNetwork: Network? = null

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
            if (network == currentNetwork && properties.dnsServers == networkServers) return
            currentNetwork = network
            networkServers = properties.dnsServers
            tunnel?.proxy?.setServers(upstreamServers())
        }
    }

    override fun onCreate() {
        super.onCreate()
        watchUnderlyingNetwork()
    }

    /**
     * Memantau Wi-Fi/seluler terbaik. registerDefaultNetworkCallback tidak dipakai karena setelah VPN
     * aktif ia melaporkan DNS milik VPN ini sendiri. NetworkRequest bawaannya sudah mengecualikan VPN.
     */
    private fun watchUnderlyingNetwork() {
        val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            connectivity.registerBestMatchingNetworkCallback(request, networkCallback, Handler(Looper.getMainLooper()))
        } else {
            connectivity.requestNetwork(request, networkCallback)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            shutDown()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, createNotification())
        if (intent?.action == ACTION_UPDATE_NOTIFICATION && isActive) {
            worker.execute(::hideUnwantedNotification)
            return START_STICKY
        }
        app.settings.isEnabled = true
        isActive = true
        worker.execute {
            restartTunnel(clearsDnsCache = true)
            hideUnwantedNotification()
        }
        return START_STICKY
    }

    /** Dipanggil sistem ketika pengguna mengaktifkan VPN lain atau mencabut izin. */
    override fun onRevoke() = shutDown()

    override fun onDestroy() {
        isActive = false
        connectivity.unregisterNetworkCallback(networkCallback)
        worker.execute(::closeTunnel)
        worker.shutdown()
        app.stats.save()
        super.onDestroy()
    }

    private fun shutDown() {
        app.settings.isEnabled = false
        isActive = false
        // Antarmuka VPN harus ditutup dulu; selama masih terbuka sistem menahan service tetap hidup.
        worker.execute {
            closeTunnel()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    /**
     * Android memakai ulang jaringan VPN beserta cache DNS-nya bila konfigurasinya sama, sehingga situs yang
     * baru dibuka tetap memakai jawaban lama. [clearsDnsCache] memaksa jaringan baru lewat konfigurasi perantara
     * yang berbeda. Perpindahannya menyisakan celah puluhan milidetik, jadi hanya dipakai saat pengaturan berubah.
     */
    private fun restartTunnel(clearsDnsCache: Boolean) {
        try {
            app.blocklists.load()
        } catch (e: IOException) {
            Log.e(TAG, "Blocklist gagal dimuat", e)
        }
        val needsBridge = clearsDnsCache && tunnel != null
        val isReplaced = (!needsBridge || replaceTunnel(isBridge = true)) && replaceTunnel(isBridge = false)
        if (!isReplaced) shutDown()
    }

    /** Membuat VPN baru lalu menutup yang lama; false bila Android menolak. */
    private fun replaceTunnel(isBridge: Boolean): Boolean {
        val previous = tunnel
        val descriptor = createTunnel(isBridge) ?: return false
        isEncryptedDnsFailing = false
        val newProxy = DnsProxy(
            tunnel = descriptor.fileDescriptor,
            filter = app.filter,
            onBlocked = app.stats::recordBlocked,
            onFailure = ::recoverTunnel,
            encryptedServer = EncryptedDnsServer.byName(app.settings.encryptedDns),
            onEncryptedHealthChanged = { isHealthy -> isEncryptedDnsFailing = !isHealthy },
        )
        tunnel = Tunnel(descriptor, newProxy)
        newProxy.setServers(upstreamServers())
        // VPN lama ditutup paling akhir. Bila ditutup lebih dulu, HP sempat tanpa filter dan situs bisa lolos.
        previous?.close()
        return true
    }

    /** Tanpa ini, proxy yang mati akan membuat seluruh HP kehilangan DNS. */
    private fun recoverTunnel() {
        try {
            worker.schedule({ if (isActive) restartTunnel(clearsDnsCache = false) }, RECOVERY_DELAY_SECONDS, TimeUnit.SECONDS)
        } catch (e: RejectedExecutionException) {
            Log.d(TAG, "Service sudah berhenti")
        }
    }

    private fun closeTunnel() {
        tunnel?.close()
        tunnel = null
    }

    private fun createTunnel(isBridge: Boolean): ParcelFileDescriptor? {
        val builder = Builder()
            .setSession(getString(R.string.app_name))
            .setMtu(DnsProxy.MTU)
            .setBlocking(true)
            .addAddress(TUNNEL_ADDRESS, SINGLE_HOST)
            .addDnsServer(TUNNEL_DNS)
            .addRoute(TUNNEL_DNS, SINGLE_HOST)
            .allowFamily(AF_INET6)
            .setConfigureIntent(openAppIntent())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) builder.setMetered(false)
        if (isBridge) builder.allowBypass()
        (app.settings.excludedApps + packageName).forEach { builder.exclude(it) }
        return try {
            builder.establish()
        } catch (e: RuntimeException) {
            Log.e(TAG, "VPN gagal dibuat", e)
            null
        }
    }

    private fun Builder.exclude(packageName: String) {
        try {
            addDisallowedApplication(packageName)
        } catch (e: PackageManager.NameNotFoundException) {
            Log.d(TAG, "Aplikasi sudah dihapus: $packageName")
        }
    }

    /** DNS jaringan dipakai lebih dulu agar login Wi-Fi publik dan alamat lokal tetap berfungsi. */
    private fun upstreamServers() = (networkServers + fallbackServers).distinct()

    /**
     * Android mewajibkan notifikasi saat service dimulai. Setelah VPN terpasang, sistem sendiri yang menahan
     * service tetap hidup, jadi notifikasinya boleh dihapus.
     */
    private fun hideUnwantedNotification() {
        if (tunnel != null && !app.settings.showsNotification) stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun createNotification(): Notification {
        val channel = NotificationChannel(CHANNEL_ID, getString(R.string.channel_name), NotificationManager.IMPORTANCE_MIN)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(getString(R.string.notification_title))
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .build()
    }

    private fun openAppIntent() = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        private const val TAG = "AdBlockVpnService"
        private const val ACTION_STOP = "com.mudahdeal.adblock.STOP"
        private const val ACTION_UPDATE_NOTIFICATION = "com.mudahdeal.adblock.UPDATE_NOTIFICATION"
        private const val CHANNEL_ID = "status"
        private const val NOTIFICATION_ID = 1
        private const val TUNNEL_ADDRESS = "10.111.222.1"
        private const val TUNNEL_DNS = "10.111.222.2"
        private const val SINGLE_HOST = 32
        private const val RECOVERY_DELAY_SECONDS = 1L

        @Volatile
        var isActive = false
            private set

        @Volatile
        var isEncryptedDnsFailing = false
            private set

        /** Menampilkan atau menghapus notifikasi sesuai pengaturan, tanpa menyentuh VPN yang sedang berjalan. */
        fun updateNotification(context: Context) {
            if (isActive) context.startForegroundService(Intent(context, AdBlockVpnService::class.java).setAction(ACTION_UPDATE_NOTIFICATION))
        }

        /** Pengguna bisa mematikan notifikasi aplikasi ini atau salurannya di setelan Android. */
        fun isNotificationAllowed(context: Context): Boolean {
            val manager = context.getSystemService(NotificationManager::class.java)
            val isChannelOff = manager.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE
            return manager.areNotificationsEnabled() && !isChannelOff
        }

        /** Menyalakan perlindungan, atau memuat ulang pengaturan bila sudah menyala. */
        fun start(context: Context) {
            context.startForegroundService(Intent(context, AdBlockVpnService::class.java))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, AdBlockVpnService::class.java).setAction(ACTION_STOP))
        }
    }
}

package com.jiresse.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.content.pm.ServiceInfo

class JiresseVpnService : VpnService() {
    private var vpnInterface: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CONNECT -> connect()
            ACTION_DISCONNECT -> disconnect()
            else -> stopSelf(startId)
        }
        return Service.START_NOT_STICKY
    }

    override fun onRevoke() {
        disconnect()
    }

    private fun connect() {
        try {
            createNotificationChannel()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    createNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, createNotification())
            }

            vpnInterface = Builder()
                .setSession("Jiresse VPN Demo")
                .addAddress("10.0.0.2", 32)
                .setMtu(1500)
                .establish()

            if (vpnInterface == null) {
                throw IllegalStateException("Android could not establish the VPN interface")
            }
            reportState(connected = true, status = "Demo interface active")
        } catch (exception: Exception) {
            vpnInterface?.close()
            vpnInterface = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            reportState(connected = false, status = exception.message ?: "Unable to start VPN demo")
            stopSelf()
        }
    }

    private fun disconnect() {
        vpnInterface?.close()
        vpnInterface = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        reportState(connected = false, status = "Disconnected")
        stopSelf()
    }

    private fun reportState(connected: Boolean, status: String) {
        getSharedPreferences(PREFERENCES, MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CONNECTED, connected)
            .apply()
        sendBroadcast(
            Intent(ACTION_STATE)
                .setPackage(packageName)
                .putExtra(EXTRA_CONNECTED, connected)
                .putExtra(EXTRA_STATUS, status)
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "VPN connection",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("Jiresse VPN demo")
            .setContentText("Local demo interface active")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val ACTION_CONNECT = "com.jiresse.vpn.CONNECT"
        const val ACTION_DISCONNECT = "com.jiresse.vpn.DISCONNECT"
        const val ACTION_STATE = "com.jiresse.vpn.STATE"
        const val EXTRA_CONNECTED = "connected"
        const val EXTRA_STATUS = "status"
        const val PREFERENCES = "jiresse_vpn"
        const val KEY_CONNECTED = "connected"

        private const val CHANNEL_ID = "vpn_connection"
        private const val NOTIFICATION_ID = 1
    }
}

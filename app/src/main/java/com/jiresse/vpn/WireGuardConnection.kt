package com.jiresse.vpn

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wireguard.android.backend.BackendException
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import java.io.BufferedReader
import java.io.StringReader
import java.util.concurrent.Executors

object WireGuardConnection {
    var isConnected by mutableStateOf(false)
        private set
    var isBusy by mutableStateOf(false)
        private set
    var statusMessage by mutableStateOf("Paste your full WireGuard config, then save it.")
        private set

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var backend: GoBackend? = null
    private val tunnel = object : Tunnel {
        override fun getName(): String = "Jiresse"

        override fun onStateChange(newState: Tunnel.State) {
            mainHandler.post {
                isConnected = newState == Tunnel.State.UP
                if (!isBusy) {
                    statusMessage = if (isConnected) "Connected" else "Disconnected"
                }
            }
        }
    }

    fun connect(context: Context, configText: String) {
        if (isBusy || isConnected) {
            return
        }
        isBusy = true
        statusMessage = "Connecting..."
        executor.execute {
            try {
                val config = Config.parse(BufferedReader(StringReader(configText)))
                val activeBackend = backend ?: GoBackend(context.applicationContext).also { backend = it }
                val state = activeBackend.setState(tunnel, Tunnel.State.UP, config)
                if (state != Tunnel.State.UP) {
                    throw IllegalStateException("WireGuard did not start the tunnel.")
                }
                updateState(connected = true, busy = false, message = "Connected")
            } catch (exception: Exception) {
                val stillConnected = backend?.getState(tunnel) == Tunnel.State.UP
                updateState(
                    connected = stillConnected,
                    busy = false,
                    message = connectionErrorMessage(exception)
                )
            }
        }
    }

    fun disconnect() {
        if (isBusy || !isConnected) {
            return
        }
        isBusy = true
        statusMessage = "Disconnecting..."
        executor.execute {
            try {
                backend?.setState(tunnel, Tunnel.State.DOWN, null)
                updateState(connected = false, busy = false, message = "Disconnected")
            } catch (exception: Exception) {
                val stillConnected = backend?.getState(tunnel) == Tunnel.State.UP
                updateState(
                    connected = stillConnected,
                    busy = false,
                    message = "Could not disconnect: ${exception.message ?: "Try again."}"
                )
            }
        }
    }

    fun showStatus(message: String) {
        mainHandler.post { statusMessage = message }
    }

    private fun updateState(connected: Boolean, busy: Boolean, message: String) {
        mainHandler.post {
            isConnected = connected
            isBusy = busy
            statusMessage = message
        }
    }

    private fun connectionErrorMessage(exception: Exception): String =
        when (exception) {
            is BackendException -> when (exception.reason) {
                BackendException.Reason.VPN_NOT_AUTHORIZED ->
                    "VPN permission was not granted. Tap Connect and allow it."
                BackendException.Reason.DNS_RESOLUTION_FAILURE ->
                    "Could not find the VPN server. Check the endpoint and internet connection."
                BackendException.Reason.UNABLE_TO_START_VPN ->
                    "Android could not start the VPN service."
                BackendException.Reason.TUN_CREATION_ERROR ->
                    "Android could not create the VPN connection."
                BackendException.Reason.GO_ACTIVATION_ERROR_CODE ->
                    "The WireGuard engine could not start the tunnel."
                BackendException.Reason.TUNNEL_MISSING_CONFIG ->
                    "No WireGuard config was provided."
                else -> "Could not start WireGuard: ${exception.reason.name.lowercase()}."
            }
            else -> "Could not connect: ${exception.message ?: "Check the config and try again."}"
        }
}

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
import com.wireguard.config.BadConfigException
import com.wireguard.config.Config
import java.io.BufferedReader
import java.io.StringReader
import java.util.concurrent.Executors

object WireGuardConnection {
    var isConnected by mutableStateOf(false)
        private set
    var isBusy by mutableStateOf(false)
        private set
    var statusMessage by mutableStateOf("Collez votre configuration WireGuard pour commencer.")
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
                    statusMessage = if (isConnected) "Protection active." else "Protection inactive."
                }
            }
        }
    }

    fun connect(context: Context, configText: String) {
        if (isBusy || isConnected) {
            return
        }
        isBusy = true
        statusMessage = "Connexion en cours…"
        executor.execute {
            try {
                val config = Config.parse(BufferedReader(StringReader(configText)))
                val activeBackend = backend ?: GoBackend(context.applicationContext).also { backend = it }
                val state = activeBackend.setState(tunnel, Tunnel.State.UP, config)
                if (state != Tunnel.State.UP) {
                    throw IllegalStateException("WireGuard n’a pas démarré le tunnel.")
                }
                updateState(connected = true, busy = false, message = "Protection active.")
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
        statusMessage = "Déconnexion en cours…"
        executor.execute {
            try {
                backend?.setState(tunnel, Tunnel.State.DOWN, null)
                updateState(connected = false, busy = false, message = "Protection inactive.")
            } catch (exception: Exception) {
                val stillConnected = backend?.getState(tunnel) == Tunnel.State.UP
                updateState(
                    connected = stillConnected,
                    busy = false,
                    message = "Déconnexion impossible. Vérifiez l’état du VPN puis réessayez."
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
                    "Autorisation VPN refusée. Appuyez sur « Se connecter » puis autorisez l’accès."
                BackendException.Reason.DNS_RESOLUTION_FAILURE ->
                    "Serveur VPN introuvable. Vérifiez le point de terminaison et votre connexion Internet."
                BackendException.Reason.UNABLE_TO_START_VPN ->
                    "Android n’a pas pu démarrer le service VPN."
                BackendException.Reason.TUN_CREATION_ERROR ->
                    "Android n’a pas pu créer la connexion VPN."
                BackendException.Reason.GO_ACTIVATION_ERROR_CODE ->
                    "Le moteur WireGuard n’a pas pu démarrer le tunnel."
                BackendException.Reason.TUNNEL_MISSING_CONFIG ->
                    "Configuration WireGuard manquante."
                else -> "Le moteur WireGuard a rencontré une erreur. Vérifiez la configuration."
            }
            is BadConfigException ->
                "Erreur de configuration WireGuard. Vérifiez les paramètres saisis."
            else ->
                "Connexion impossible : ${exception.message ?: "vérifiez la configuration puis réessayez."}"
        }
}

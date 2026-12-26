package com.jiresse.vpn

import android.app.Activity
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.wireguard.config.BadConfigException
import com.wireguard.config.Config
import java.io.BufferedReader
import java.io.StringReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val configStore by lazy { WireGuardConfigStore(applicationContext) }
    private var configText by mutableStateOf("")
    private var isLoadingConfig by mutableStateOf(true)
    private var isSavingConfig by mutableStateOf(false)
    private var pendingConfig: String? = null

    private val vpnPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val config = pendingConfig
            pendingConfig = null
            if (result.resultCode == Activity.RESULT_OK && config != null) {
                WireGuardConnection.connect(applicationContext, config)
            } else {
                WireGuardConnection.showStatus("VPN permission was not granted. Tap Connect and allow it.")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadSavedConfig()
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF176B58),
                    onPrimary = Color.White,
                    background = Color(0xFFF4F7F6),
                    surface = Color.White
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val busy = isLoadingConfig || isSavingConfig || WireGuardConnection.isBusy
                    val connected = WireGuardConnection.isConnected
                    val statusColor = if (
                        WireGuardConnection.statusMessage.startsWith("Could not") ||
                        WireGuardConnection.statusMessage.startsWith("Config error") ||
                        WireGuardConnection.statusMessage.startsWith("VPN permission")
                    ) {
                        Color(0xFFB3261E)
                    } else {
                        MaterialTheme.colorScheme.primary
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .imePadding()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "Jiresse VPN",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (connected) "Connected" else if (WireGuardConnection.isBusy) "Connecting..." else "Disconnected",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = WireGuardConnection.statusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = statusColor
                        )
                        OutlinedTextField(
                            value = configText,
                            onValueChange = { configText = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 260.dp),
                            enabled = !connected && !busy,
                            label = { Text("WireGuard configuration") },
                            placeholder = {
                                Text("[Interface]\nPrivateKey = ...\nAddress = ...\n\n[Peer]\nPublicKey = ...\nEndpoint = ...")
                            },
                            supportingText = {
                                Text("Your private key is encrypted on this device when saved.")
                            },
                            minLines = 12,
                            maxLines = 24,
                            shape = RoundedCornerShape(14.dp)
                        )
                        OutlinedButton(
                            onClick = { saveConfig() },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy && !connected,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Save configuration")
                        }
                        Button(
                            onClick = {
                                if (connected) {
                                    WireGuardConnection.disconnect()
                                } else {
                                    connect()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (connected) Color(0xFFB3261E) else MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Text(if (connected) "Disconnect" else "Connect")
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Paste the full config from your WireGuard provider. Android will ask you to allow VPN access before connecting.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    private fun loadSavedConfig() {
        lifecycleScope.launch {
            try {
                val savedConfig = withContext(Dispatchers.IO) { configStore.load() }
                if (savedConfig != null) {
                    configText = savedConfig
                    WireGuardConnection.showStatus("Saved configuration loaded.")
                } else {
                    WireGuardConnection.showStatus("Paste your full WireGuard config, then save it.")
                }
            } catch (exception: Exception) {
                WireGuardConnection.showStatus(
                    "Saved config could not be opened. Paste the config again and save it."
                )
            } finally {
                isLoadingConfig = false
            }
        }
    }

    private fun saveConfig() {
        saveConfigText(configText) {
            WireGuardConnection.showStatus("Configuration saved securely.")
        }
    }

    private fun connect() {
        val config = configText
        if (config.isBlank()) {
            WireGuardConnection.showStatus("Paste your full WireGuard config before connecting.")
            return
        }

        saveConfigText(config) {
            val permissionIntent = VpnService.prepare(this)
            if (permissionIntent == null) {
                WireGuardConnection.connect(applicationContext, config)
            } else {
                pendingConfig = config
                vpnPermissionLauncher.launch(permissionIntent)
            }
        }
    }

    private fun saveConfigText(config: String, onSaved: () -> Unit) {
        if (config.isBlank()) {
            WireGuardConnection.showStatus("Paste your full WireGuard config first.")
            return
        }
        if (isSavingConfig || WireGuardConnection.isBusy || WireGuardConnection.isConnected) {
            return
        }

        isSavingConfig = true
        WireGuardConnection.showStatus("Checking and saving configuration...")
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    Config.parse(BufferedReader(StringReader(config)))
                    configStore.save(config)
                }
                onSaved()
            } catch (exception: Exception) {
                WireGuardConnection.showStatus(configErrorMessage(exception))
            } finally {
                isSavingConfig = false
            }
        }
    }

    private fun configErrorMessage(exception: Exception): String =
        when (exception) {
            is BadConfigException -> {
                val section = exception.section.name.lowercase()
                val location = exception.location.name
                    .takeIf { it.isNotEmpty() }
                    ?.lowercase()
                    ?.replace('_', ' ')
                val detail = when (exception.reason) {
                    BadConfigException.Reason.INVALID_KEY -> "has an invalid key"
                    BadConfigException.Reason.INVALID_NUMBER -> "has an invalid number"
                    BadConfigException.Reason.INVALID_VALUE -> "has an invalid value"
                    BadConfigException.Reason.MISSING_ATTRIBUTE -> "is missing a required setting"
                    BadConfigException.Reason.MISSING_SECTION -> "is missing a required section"
                    BadConfigException.Reason.SYNTAX_ERROR -> "has invalid syntax"
                    BadConfigException.Reason.UNKNOWN_ATTRIBUTE -> "contains an unknown setting"
                    BadConfigException.Reason.UNKNOWN_SECTION -> "contains an unknown section"
                }
                val where = location?.let { " '$it'" } ?: ""
                "Config error: the $section section$where $detail."
            }
            else -> "Could not save config: ${exception.message ?: "Check the text and try again."}"
        }
}

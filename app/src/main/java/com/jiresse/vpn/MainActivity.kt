package com.jiresse.vpn

import android.app.Activity
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.wireguard.config.BadConfigException
import com.wireguard.config.Config
import java.io.BufferedReader
import java.io.IOException
import java.io.StringReader
import java.security.GeneralSecurityException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AppTab(val label: String, val glyph: String) {
    ACCUEIL("Accueil", "⌂"),
    HISTORIQUE("Historique", "◷"),
    PROFIL("Profil", "●"),
    ALERTES("Alertes", "!")
}

private object AppColors {
    val Navy = Color(0xFF071321)
    val Card = Color(0xFF102137)
    val CardRaised = Color(0xFF172B43)
    val Cyan = Color(0xFF42D8F4)
    val CyanMuted = Color(0xFF163C4D)
    val Text = Color(0xFFF3F8FD)
    val Muted = Color(0xFF93A8BE)
    val Error = Color(0xFFFF8790)
    val Green = Color(0xFF54D6A0)
}

class MainActivity : ComponentActivity() {
    private val configStore by lazy { WireGuardConfigStore(applicationContext) }
    private var configText by mutableStateOf("")
    private var isLoadingConfig by mutableStateOf(true)
    private var isSavingConfig by mutableStateOf(false)
    private var showConfiguration by mutableStateOf(false)
    private var selectedTab by mutableStateOf(AppTab.ACCUEIL)
    private var pendingConfig: String? = null

    private val vpnPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val config = pendingConfig
            pendingConfig = null
            if (result.resultCode == Activity.RESULT_OK && config != null) {
                WireGuardConnection.connect(applicationContext, config)
            } else {
                WireGuardConnection.showStatus("Autorisation VPN refusée. Appuyez sur « Se connecter » pour réessayer.")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadSavedConfig()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AppColors.Cyan,
                    onPrimary = AppColors.Navy,
                    secondary = AppColors.Cyan,
                    background = AppColors.Navy,
                    onBackground = AppColors.Text,
                    surface = AppColors.Card,
                    onSurface = AppColors.Text
                )
            ) {
                Scaffold(
                    containerColor = AppColors.Navy,
                    bottomBar = {
                        if (!showConfiguration) {
                            NavigationBar(
                                containerColor = AppColors.Card,
                                contentColor = AppColors.Muted
                            ) {
                                AppTab.values().forEach { tab ->
                                    NavigationBarItem(
                                        selected = selectedTab == tab,
                                        onClick = { selectedTab = tab },
                                        icon = {
                                            Text(
                                                text = tab.glyph,
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        },
                                        label = { Text(tab.label) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = AppColors.Cyan,
                                            selectedTextColor = AppColors.Cyan,
                                            indicatorColor = AppColors.CyanMuted,
                                            unselectedIconColor = AppColors.Muted,
                                            unselectedTextColor = AppColors.Muted
                                        )
                                    )
                                }
                            }
                        }
                    }
                ) { contentPadding ->
                    when {
                        showConfiguration -> ConfigurationScreen(
                            modifier = Modifier.padding(contentPadding),
                            configText = configText,
                            connected = WireGuardConnection.isConnected,
                            busy = isBusy(),
                            statusMessage = WireGuardConnection.statusMessage,
                            onConfigChanged = { configText = it },
                            onBack = { showConfiguration = false },
                            onSave = { saveConfig() },
                            onConnect = { connect() },
                            onDisconnect = { WireGuardConnection.disconnect() }
                        )
                        else -> when (selectedTab) {
                            AppTab.ACCUEIL -> HomeScreen(
                                modifier = Modifier.padding(contentPadding),
                                connected = WireGuardConnection.isConnected,
                                busy = isBusy(),
                                statusMessage = WireGuardConnection.statusMessage,
                                onProfileClick = { showConfiguration = true },
                                onConnect = { connect() },
                                onDisconnect = { WireGuardConnection.disconnect() },
                                onJournalClick = { selectedTab = AppTab.HISTORIQUE }
                            )
                            AppTab.HISTORIQUE -> HistoryScreen(Modifier.padding(contentPadding))
                            AppTab.PROFIL -> ProfileScreen(
                                modifier = Modifier.padding(contentPadding),
                                connected = WireGuardConnection.isConnected,
                                onEditConfig = { showConfiguration = true }
                            )
                            AppTab.ALERTES -> AlertsScreen(
                                modifier = Modifier.padding(contentPadding),
                                statusMessage = WireGuardConnection.statusMessage
                            )
                        }
                    }
                }
            }
        }
    }

    private fun isBusy(): Boolean =
        isLoadingConfig || isSavingConfig || WireGuardConnection.isBusy

    private fun loadSavedConfig() {
        lifecycleScope.launch {
            try {
                val savedConfig = withContext(Dispatchers.IO) { configStore.load() }
                if (savedConfig != null) {
                    configText = savedConfig
                    if (!WireGuardConnection.isConnected) {
                        WireGuardConnection.showStatus("Configuration chargée depuis cet appareil.")
                    }
                } else if (!WireGuardConnection.isConnected) {
                    WireGuardConnection.showStatus("Ajoutez votre configuration WireGuard pour commencer.")
                }
            } catch (_: Exception) {
                WireGuardConnection.showStatus(
                    "Configuration enregistrée illisible. Collez-la à nouveau puis enregistrez-la."
                )
            } finally {
                isLoadingConfig = false
            }
        }
    }

    private fun saveConfig() {
        saveConfigText(configText) {
            WireGuardConnection.showStatus("Configuration enregistrée et chiffrée sur cet appareil.")
        }
    }

    private fun connect() {
        val config = configText
        if (config.isBlank()) {
            WireGuardConnection.showStatus("Collez votre configuration WireGuard avant de vous connecter.")
            showConfiguration = true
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
            WireGuardConnection.showStatus("Collez votre configuration WireGuard avant de l'enregistrer.")
            showConfiguration = true
            return
        }
        if (isSavingConfig || WireGuardConnection.isBusy || WireGuardConnection.isConnected) {
            return
        }

        isSavingConfig = true
        WireGuardConnection.showStatus("Vérification et enregistrement de la configuration…")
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
                val section = when (exception.section) {
                    BadConfigException.Section.CONFIG -> "configuration"
                    BadConfigException.Section.INTERFACE -> "interface"
                    BadConfigException.Section.PEER -> "pair"
                }
                val location = when (exception.location) {
                    BadConfigException.Location.TOP_LEVEL -> null
                    BadConfigException.Location.ADDRESS -> "adresse"
                    BadConfigException.Location.ALLOWED_IPS -> "IP autorisées"
                    BadConfigException.Location.DNS -> "DNS"
                    BadConfigException.Location.ENDPOINT -> "point de terminaison"
                    BadConfigException.Location.EXCLUDED_APPLICATIONS -> "applications exclues"
                    BadConfigException.Location.INCLUDED_APPLICATIONS -> "applications incluses"
                    BadConfigException.Location.LISTEN_PORT -> "port d'écoute"
                    BadConfigException.Location.MTU -> "MTU"
                    BadConfigException.Location.PERSISTENT_KEEPALIVE -> "keepalive"
                    BadConfigException.Location.PRE_SHARED_KEY -> "clé prépartagée"
                    BadConfigException.Location.PRIVATE_KEY -> "clé privée"
                    BadConfigException.Location.PUBLIC_KEY -> "clé publique"
                }
                val detail = when (exception.reason) {
                    BadConfigException.Reason.INVALID_KEY -> "contient une clé invalide"
                    BadConfigException.Reason.INVALID_NUMBER -> "contient un nombre invalide"
                    BadConfigException.Reason.INVALID_VALUE -> "contient une valeur invalide"
                    BadConfigException.Reason.MISSING_ATTRIBUTE -> "requiert un paramètre"
                    BadConfigException.Reason.MISSING_SECTION -> "est manquante"
                    BadConfigException.Reason.SYNTAX_ERROR -> "a une syntaxe incorrecte"
                    BadConfigException.Reason.UNKNOWN_ATTRIBUTE -> "contient un paramètre inconnu"
                    BadConfigException.Reason.UNKNOWN_SECTION -> "contient une section inconnue"
                }
                val where = location?.let { " ($it)" } ?: ""
                "Erreur de configuration : la section $section$where $detail."
            }
            is GeneralSecurityException ->
                "Impossible de chiffrer la configuration sur cet appareil."
            is IOException ->
                "Impossible d'enregistrer la configuration sur cet appareil."
            else ->
                "Erreur lors de l'enregistrement : ${exception.message ?: "vérifiez la configuration puis réessayez."}"
        }
}

@Composable
private fun HomeScreen(
    modifier: Modifier = Modifier,
    connected: Boolean,
    busy: Boolean,
    statusMessage: String,
    onProfileClick: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onJournalClick: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Jiresse VPN",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = AppColors.Text
        )
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onProfileClick),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = AppColors.Card)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .background(AppColors.CyanMuted, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("W", color = AppColors.Cyan, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CHANGER DE CONFIGURATION",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppColors.Muted,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = "Profil principal",
                        style = MaterialTheme.typography.titleMedium,
                        color = AppColors.Text,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text("›", color = AppColors.Cyan, fontSize = 30.sp)
            }
        }

        ProtectionPill(connected)
        ShieldButton(
            connected = connected,
            enabled = !busy,
            onClick = if (connected) onDisconnect else onConnect
        )
        Text(
            text = if (connected) "Votre connexion est protégée" else "Appuyez pour vous connecter",
            style = MaterialTheme.typography.titleMedium,
            color = AppColors.Text,
            textAlign = TextAlign.Center
        )
        if (busy || isErrorStatus(statusMessage)) {
            Text(
                text = statusMessage,
                style = MaterialTheme.typography.bodySmall,
                color = if (isErrorStatus(statusMessage)) AppColors.Error else AppColors.Muted,
                textAlign = TextAlign.Center
            )
        }
        Button(
            onClick = if (connected) onDisconnect else onConnect,
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = AppColors.Cyan,
                contentColor = AppColors.Navy,
                disabledContainerColor = AppColors.Cyan.copy(alpha = 0.45f)
            )
        ) {
            Text(
                text = when {
                    busy -> "Connexion en cours…"
                    connected -> "Se déconnecter"
                    else -> "Se connecter"
                },
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        }
        OutlinedButton(
            onClick = onJournalClick,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("Journal d’activité", color = AppColors.Text)
        }
        PingCard()
        QuotaCard()
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ProtectionPill(connected: Boolean) {
    Surface(
        color = if (connected) Color(0xFF123D3D) else AppColors.CardRaised,
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "●",
                color = if (connected) AppColors.Green else AppColors.Muted,
                fontSize = 11.sp
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (connected) "Protection active" else "Protection inactive",
                color = if (connected) AppColors.Green else AppColors.Muted,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ShieldButton(connected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(172.dp)
            .background(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF183B53), AppColors.Card)
                ),
                shape = CircleShape
            )
            .border(1.dp, AppColors.Cyan.copy(alpha = 0.5f), CircleShape)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(82.dp)) {
            val shield = Path().apply {
                moveTo(size.width * 0.5f, size.height * 0.06f)
                lineTo(size.width * 0.86f, size.height * 0.21f)
                lineTo(size.width * 0.82f, size.height * 0.57f)
                quadraticTo(
                    size.width * 0.77f,
                    size.height * 0.82f,
                    size.width * 0.5f,
                    size.height * 0.96f
                )
                quadraticTo(
                    size.width * 0.23f,
                    size.height * 0.82f,
                    size.width * 0.18f,
                    size.height * 0.57f
                )
                lineTo(size.width * 0.14f, size.height * 0.21f)
                close()
            }
            drawPath(
                path = shield,
                color = AppColors.Cyan,
                style = Stroke(width = 5f, cap = StrokeCap.Round)
            )
            if (connected) {
                drawLine(
                    color = AppColors.Cyan,
                    start = androidx.compose.ui.geometry.Offset(size.width * 0.32f, size.height * 0.51f),
                    end = androidx.compose.ui.geometry.Offset(size.width * 0.46f, size.height * 0.65f),
                    strokeWidth = 5f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = AppColors.Cyan,
                    start = androidx.compose.ui.geometry.Offset(size.width * 0.46f, size.height * 0.65f),
                    end = androidx.compose.ui.geometry.Offset(size.width * 0.7f, size.height * 0.38f),
                    strokeWidth = 5f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
private fun PingCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.Card)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("PING", color = AppColors.Muted, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(5.dp))
                Text("Latence du serveur", color = AppColors.Text, style = MaterialTheme.typography.bodyMedium)
            }
            Text("— ms", color = AppColors.Cyan, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun QuotaCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.Card)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "QUOTA DU FORFAIT",
                    modifier = Modifier.weight(1f),
                    color = AppColors.Muted,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
                Text("Valeurs d’exemple", color = AppColors.Muted, style = MaterialTheme.typography.labelSmall)
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text("82,4", color = AppColors.Cyan, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text("GB restants", color = AppColors.Text, modifier = Modifier.padding(bottom = 5.dp))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(AppColors.CardRaised)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.176f)
                        .background(AppColors.Cyan, CircleShape)
                )
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                Text("17,6 GB utilisés", color = AppColors.Muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.weight(1f))
                Text("100 GB au total", color = AppColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
            Text("Expire le 31/01/2027", color = AppColors.Text, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ConfigurationScreen(
    modifier: Modifier = Modifier,
    configText: String,
    connected: Boolean,
    busy: Boolean,
    statusMessage: String,
    onConfigChanged: (String) -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        TextButton(onClick = onBack) {
            Text("‹  Retour", color = AppColors.Cyan, fontSize = 16.sp)
        }
        Text(
            "Configuration WireGuard",
            color = AppColors.Text,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Profil principal · WireGuard",
            color = AppColors.Muted,
            style = MaterialTheme.typography.bodyMedium
        )
        OutlinedTextField(
            value = configText,
            onValueChange = onConfigChanged,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 260.dp),
            enabled = !connected && !busy,
            label = { Text("Fichier de configuration complet") },
            placeholder = {
                Text("[Interface]\nPrivateKey = …\nAddress = …\n\n[Peer]\nPublicKey = …\nEndpoint = …")
            },
            supportingText = {
                Text("La clé privée est chiffrée sur cet appareil après l’enregistrement.")
            },
            minLines = 12,
            maxLines = 24,
            shape = RoundedCornerShape(16.dp)
        )
        Text(
            statusMessage,
            color = if (isErrorStatus(statusMessage)) AppColors.Error else AppColors.Muted,
            style = MaterialTheme.typography.bodySmall
        )
        OutlinedButton(
            onClick = onSave,
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy && !connected,
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("Enregistrer la configuration", color = AppColors.Text)
        }
        Button(
            onClick = if (connected) onDisconnect else onConnect,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            enabled = !busy,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = AppColors.Cyan,
                contentColor = AppColors.Navy
            )
        ) {
            Text(
                when {
                    busy -> "Connexion en cours…"
                    connected -> "Se déconnecter"
                    else -> "Se connecter"
                },
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun HistoryScreen(modifier: Modifier = Modifier) {
    InfoScreen(
        modifier = modifier,
        title = "Historique",
        eyebrow = "JOURNAL D’ACTIVITÉ",
        message = "Votre historique de connexion apparaîtra ici."
    )
}

@Composable
private fun ProfileScreen(
    modifier: Modifier = Modifier,
    connected: Boolean,
    onEditConfig: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Profil", color = AppColors.Text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = AppColors.Card),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("PROFIL PRINCIPAL", color = AppColors.Muted, style = MaterialTheme.typography.labelSmall)
                Text("WireGuard", color = AppColors.Text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    if (connected) "Protection active" else "Protection inactive",
                    color = if (connected) AppColors.Green else AppColors.Muted
                )
                Text("Configuration chiffrée sur cet appareil", color = AppColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        OutlinedButton(onClick = onEditConfig, modifier = Modifier.fillMaxWidth()) {
            Text("Modifier la configuration", color = AppColors.Text)
        }
    }
}

@Composable
private fun AlertsScreen(modifier: Modifier = Modifier, statusMessage: String) {
    val hasError = isErrorStatus(statusMessage)
    InfoScreen(
        modifier = modifier,
        title = "Alertes",
        eyebrow = if (hasError) "ATTENTION" else "TOUT EST EN ORDRE",
        message = if (hasError) statusMessage else "Aucune alerte pour le moment."
    )
}

@Composable
private fun InfoScreen(
    modifier: Modifier = Modifier,
    title: String,
    eyebrow: String,
    message: String
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text(title, color = AppColors.Text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = AppColors.Card),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(eyebrow, color = if (eyebrow == "ATTENTION") AppColors.Error else AppColors.Cyan, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Text(message, color = AppColors.Text, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

private fun isErrorStatus(message: String): Boolean =
    message.startsWith("Impossible") ||
        message.startsWith("Erreur") ||
        message.startsWith("Autorisation VPN refusée") ||
        message.startsWith("Connexion impossible") ||
        message.startsWith("Déconnexion impossible") ||
        message.startsWith("Serveur VPN introuvable") ||
        message.startsWith("Android n’a pas pu") ||
        message.startsWith("Le moteur WireGuard") ||
        message.startsWith("Configuration WireGuard manquante") ||
        message.startsWith("Configuration enregistrée illisible")

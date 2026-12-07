package com.example.stockfishchess.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.stockfishchess.R
import com.example.stockfishchess.nearby.DiscoveredHost
import com.example.stockfishchess.nearby.NearbyConnectionManager
import com.example.stockfishchess.nearby.NearbyConnectionState
import com.example.stockfishchess.nearby.NearbyPermissions
import com.example.stockfishchess.ui.components.AppBackButtonRow
import com.example.stockfishchess.ui.components.TimeControlSelector
import com.example.stockfishchess.ui.theme.LocalAppColors
import com.github.bhlangonijr.chesslib.Side

enum class HostColorChoice(val label: String) {
    WHITE("White"),
    BLACK("Black"),
    RANDOM("Random");

    fun resolve(): Side = when (this) {
        WHITE -> Side.WHITE
        BLACK -> Side.BLACK
        RANDOM -> if (kotlin.random.Random.nextBoolean()) Side.WHITE else Side.BLACK
    }
}

private enum class LobbyRole {
    HOST, JOIN
}

@Composable
fun NearbyLobbyScreen(
    connectionManager: NearbyConnectionManager,
    selectedTimeMinutes: Int,
    selectedTimeIncrementSeconds: Int,
    onTimeControlChange: (minutes: Int, incrementSeconds: Int) -> Unit,
    selectedHostColor: HostColorChoice,
    onHostColorChange: (HostColorChoice) -> Unit,
    allowHints: Boolean,
    onAllowHintsChange: (Boolean) -> Unit,
    playerName: String,
    onPlayerNameChange: (String) -> Unit,
    onFeedback: () -> Unit = {},
    onBack: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val connectionState by connectionManager.state.collectAsState()
    val localNotice by connectionManager.localNotice.collectAsState()
    val isBluetoothEnabled by connectionManager.isBluetoothEnabled.collectAsState()
    val isWifiEnabled by connectionManager.isWifiEnabled.collectAsState()
    val hasAnyRadio = isBluetoothEnabled || isWifiEnabled

    var selectedRole by rememberSaveable { mutableStateOf(LobbyRole.HOST) }
    var hasPermissions by remember { mutableStateOf(NearbyPermissions.hasAllPermissions(context)) }
    var permissionDeniedOnce by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.all { it } && NearbyPermissions.hasAllPermissions(context)
        hasPermissions = granted
        if (!granted) {
            permissionDeniedOnce = true
        }
    }

    DisposableEffect(lifecycleOwner, connectionManager) {
        connectionManager.refreshRadioStates()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermissions = NearbyPermissions.hasAllPermissions(context)
                connectionManager.refreshRadioStates()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(connectionManager) {
        onDispose {
            if (connectionManager.state.value !is NearbyConnectionState.Connected) {
                connectionManager.stopBrowsing()
            }
        }
    }

    val isBusy = connectionState is NearbyConnectionState.Advertising ||
        connectionState is NearbyConnectionState.Discovering ||
        connectionState is NearbyConnectionState.Connecting ||
        connectionState is NearbyConnectionState.ConfirmingConnection

    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter
    ) {
        val horizontalPadding = if (maxWidth < 360.dp) 14.dp else 24.dp
        val stackTwoColOptions = fontScale >= 1.5f && maxWidth < 360.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp)
                .padding(horizontal = horizontalPadding, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AppBackButtonRow(
                onBack = {
                    onFeedback()
                    connectionManager.stopBrowsing()
                    onBack()
                }
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Nearby Multiplayer",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Play with another phone nearby via Bluetooth & Wi-Fi Direct",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.accent,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Permission Banner if needed
            if (!hasPermissions) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                    border = BorderStroke(1.5.dp, colors.activeCardBorder)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "Nearby Permissions Required",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "SmartChess needs Bluetooth, Nearby Wi-Fi, and Local Network permissions to discover and connect directly to your opponent's phone without internet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textBody
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ElevatedButton(
                                onClick = {
                                    onFeedback()
                                    permissionLauncher.launch(
                                        NearbyPermissions.requiredPermissions().toTypedArray()
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.elevatedButtonColors(
                                    containerColor = colors.buttonPrimaryBg,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("Grant Permissions", fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                            }
                            if (permissionDeniedOnce) {
                                TextButton(
                                    onClick = {
                                        onFeedback()
                                        val intent = Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts("package", context.packageName, null)
                                        )
                                        context.startActivity(intent)
                                    },
                                    colors = ButtonDefaults.textButtonColors(contentColor = colors.accent)
                                ) {
                                    Text("Settings", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Radio Banner (ONLY shown when BOTH Bluetooth and Wi-Fi are turned off)
            if (hasPermissions && !hasAnyRadio) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (colors.isDark) Color(0xFF3A1822) else Color(0xFFFFEBEE)
                    ),
                    border = BorderStroke(1.25.dp, Color(0xFFE57373))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                    ) {
                        Text(
                            text = "Bluetooth & Wi-Fi Are Off",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (colors.isDark) Color(0xFFFFCDD2) else Color(0xFFB71C1C)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Turn on Bluetooth or Wi-Fi to discover and play with a nearby phone.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (colors.isDark) Color(0xFFFFE5E7) else Color(0xFF8E1B1B)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        val openBluetooth: () -> Unit = {
                            onFeedback()
                            runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                                .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) } }
                        }
                        val openWifi: () -> Unit = {
                            onFeedback()
                            runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
                                .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) } }
                        }
                        if (stackTwoColOptions) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ElevatedButton(
                                    onClick = openBluetooth,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.elevatedButtonColors(
                                        containerColor = colors.buttonPrimaryBg,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                                ) {
                                    Text("Bluetooth Settings", fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                                }
                                ElevatedButton(
                                    onClick = openWifi,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.elevatedButtonColors(
                                        containerColor = colors.buttonPrimaryBg,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                                ) {
                                    Text("Wi-Fi Settings", fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ElevatedButton(
                                    onClick = openBluetooth,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.elevatedButtonColors(
                                        containerColor = colors.buttonPrimaryBg,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                                ) {
                                    Text("Bluetooth", fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                                }
                                ElevatedButton(
                                    onClick = openWifi,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.elevatedButtonColors(
                                        containerColor = colors.buttonPrimaryBg,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                                ) {
                                    Text("Wi-Fi", fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Error / Disconnected / Declined Banner
            val bannerMessage = when (val s = connectionState) {
                is NearbyConnectionState.Error -> s.message
                is NearbyConnectionState.Disconnected -> s.reason
                else -> localNotice
            }
            if (bannerMessage != null && (!hasPermissions || hasAnyRadio)) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (colors.isDark) Color(0xFF3A1822) else Color(0xFFFFEBEE)
                    ),
                    border = BorderStroke(1.dp, Color(0xFFE57373))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = bannerMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (colors.isDark) Color(0xFFFFCDD2) else Color(0xFFB71C1C),
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                onFeedback()
                                connectionManager.clearError()
                            }
                        ) {
                            Text(
                                text = "Dismiss",
                                color = if (colors.isDark) Color.White else Color(0xFFB71C1C)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Player Name Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Your Display Name",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = playerName,
                        onValueChange = { if (it.length <= 24) onPlayerNameChange(it) },
                        enabled = !isBusy,
                        singleLine = true,
                        placeholder = { Text(Build.MODEL.ifBlank { "Player" }, color = colors.textSecondary) },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.chipSelectedBorder,
                            unfocusedBorderColor = colors.cardBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            disabledTextColor = colors.textSecondary,
                            cursorColor = colors.accent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Role Selector (Host / Join)
            val roleOptions = listOf(
                LobbyRole.HOST to "Host Game",
                LobbyRole.JOIN to "Join Game"
            )
            if (stackTwoColOptions) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    roleOptions.forEach { (role, label) ->
                        val isSelected = selectedRole == role
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = !isBusy) {
                                    if (selectedRole != role) {
                                        onFeedback()
                                        connectionManager.clearError()
                                        selectedRole = role
                                    }
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                            )
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 14.dp, horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else colors.textBody,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    roleOptions.forEach { (role, label) ->
                        val isSelected = selectedRole == role
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = !isBusy) {
                                    if (selectedRole != role) {
                                        onFeedback()
                                        connectionManager.clearError()
                                        selectedRole = role
                                    }
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                            )
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else colors.textBody,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (selectedRole == LobbyRole.HOST) {
                HostConfigSection(
                    selectedTimeMinutes = selectedTimeMinutes,
                    selectedTimeIncrementSeconds = selectedTimeIncrementSeconds,
                    onTimeControlChange = { minutes, incrementSeconds ->
                        onTimeControlChange(minutes, incrementSeconds)
                        onFeedback()
                    },
                    selectedHostColor = selectedHostColor,
                    onHostColorChange = {
                        onHostColorChange(it)
                        onFeedback()
                    },
                    allowHints = allowHints,
                    onAllowHintsChange = {
                        onAllowHintsChange(it)
                        onFeedback()
                    },
                    enabled = !isBusy
                )

                Spacer(modifier = Modifier.height(16.dp))

                when (val s = connectionState) {
                    is NearbyConnectionState.Advertising -> {
                        WaitingStatusCard(
                            title = "Hosting as \"${s.hostName}\"",
                            subtitle = "Waiting for your opponent to tap Join Game on their phone..."
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        ElevatedButton(
                            onClick = {
                                onFeedback()
                                connectionManager.stopBrowsing()
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.elevatedButtonColors(
                                containerColor = Color(0xFFB3261E),
                                contentColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                        ) {
                            Text("Stop Hosting", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        }
                    }

                    is NearbyConnectionState.Connecting -> {
                        WaitingStatusCard(
                            title = "Connecting to ${s.peerName}...",
                            subtitle = "Establishing secure local link..."
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        ElevatedButton(
                            onClick = {
                                onFeedback()
                                connectionManager.disconnect(notifyPeer = false)
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.elevatedButtonColors(
                                containerColor = Color(0xFFB3261E),
                                contentColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                        ) {
                            Text("Cancel", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        }
                    }

                    is NearbyConnectionState.Connected -> {
                        WaitingStatusCard(
                            title = "Connected to ${s.peerName}",
                            subtitle = "Starting your chess match..."
                        )
                    }

                    else -> {
                        ElevatedButton(
                            onClick = {
                                onFeedback()
                                if (!hasPermissions) {
                                    permissionLauncher.launch(
                                        NearbyPermissions.requiredPermissions().toTypedArray()
                                    )
                                } else {
                                    connectionManager.startHosting(playerName.ifBlank { Build.MODEL })
                                }
                            },
                            enabled = !hasPermissions || hasAnyRadio,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.elevatedButtonColors(
                                containerColor = colors.buttonPrimaryBg,
                                contentColor = Color.White,
                                disabledContainerColor = colors.buttonDisabledBg,
                                disabledContentColor = colors.buttonDisabledText
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        ) {
                            Text("Start Hosting", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        }
                    }
                }
            } else {
                // Join Game Section
                when (val s = connectionState) {
                    is NearbyConnectionState.Discovering -> {
                        DiscoveredHostsCard(
                            hosts = s.hosts,
                            onSelectHost = { host ->
                                onFeedback()
                                connectionManager.requestConnection(host.endpointId, host.name)
                            }
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        ElevatedButton(
                            onClick = {
                                onFeedback()
                                connectionManager.stopBrowsing()
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.elevatedButtonColors(
                                containerColor = colors.chipUnselectedBg,
                                contentColor = colors.textPrimary
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                        ) {
                            Text("Stop Scanning", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        }
                    }

                    is NearbyConnectionState.Connecting -> {
                        WaitingStatusCard(
                            title = "Connecting to ${s.peerName}...",
                            subtitle = "Waiting for host confirmation..."
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        ElevatedButton(
                            onClick = {
                                onFeedback()
                                connectionManager.disconnect(notifyPeer = false)
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.elevatedButtonColors(
                                containerColor = Color(0xFFB3261E),
                                contentColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                        ) {
                            Text("Cancel", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        }
                    }

                    is NearbyConnectionState.Connected -> {
                        WaitingStatusCard(
                            title = "Connected to ${s.peerName}",
                            subtitle = "Receiving game settings from host..."
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        ElevatedButton(
                            onClick = {
                                onFeedback()
                                connectionManager.disconnect(notifyPeer = true)
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.elevatedButtonColors(
                                containerColor = Color(0xFFB3261E),
                                contentColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                        ) {
                            Text("Cancel", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        }
                    }

                    else -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                            border = BorderStroke(1.dp, colors.cardBorder)
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text(
                                    text = "Join a Nearby Host",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Ask your opponent to tap \"Start Hosting\" on their phone, then scan below. Time control, colors, and engine hints are chosen by the host.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        ElevatedButton(
                            onClick = {
                                onFeedback()
                                if (!hasPermissions) {
                                    permissionLauncher.launch(
                                        NearbyPermissions.requiredPermissions().toTypedArray()
                                    )
                                } else {
                                    connectionManager.startDiscovering(playerName.ifBlank { Build.MODEL })
                                }
                            },
                            enabled = !hasPermissions || hasAnyRadio,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.elevatedButtonColors(
                                containerColor = colors.buttonPrimaryBg,
                                contentColor = Color.White,
                                disabledContainerColor = colors.buttonDisabledBg,
                                disabledContentColor = colors.buttonDisabledText
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        ) {
                            Text("Scan for Nearby Games", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // Connection confirmation dialog with 4-digit auth code
    val confirming = connectionState as? NearbyConnectionState.ConfirmingConnection
    if (confirming != null) {
        AlertDialog(
            onDismissRequest = { /* Require explicit accept or decline */ },
            containerColor = colors.dialogBg,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textBody,
            title = {
                Text(
                    text = when {
                        confirming.localAccepted -> "Waiting for Opponent"
                        confirming.isIncoming -> "Opponent Found"
                        else -> "Confirm Match"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    if (confirming.localAccepted) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (colors.isDark) Color(0x2822C55E) else Color(0x1E15803D),
                            border = BorderStroke(
                                1.dp,
                                if (colors.isDark) Color(0x884ADE80) else Color(0x6615803D)
                            )
                        ) {
                            Text(
                                text = "✓ Match Accepted",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (colors.isDark) Color(0xFF4ADE80) else Color(0xFF15803D),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = colors.accent,
                                strokeWidth = 2.5.dp
                            )
                            Text(
                                text = "Waiting for ${confirming.peerName} to accept to start the game...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textBody
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    } else {
                        Text(
                            text = if (confirming.isIncoming) {
                                "${confirming.peerName} wants to join your chess game."
                            } else {
                                "Connecting to ${confirming.peerName}."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textBody,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    Text(
                        text = "Verification Code",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.chipUnselectedBg,
                        border = BorderStroke(1.5.dp, colors.activeCardBorder)
                    ) {
                        Text(
                            text = confirming.authDigits,
                            fontSize = if (fontScale >= 1.5f) 22.sp else 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = if (fontScale >= 1.4f) 3.sp else 6.sp,
                            color = colors.accent,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                        )
                    }
                    if (!confirming.localAccepted) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Confirm this code matches on both phones.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onFeedback()
                        connectionManager.rejectConnection(confirming.endpointId)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFF6E6E))
                ) {
                    Text(
                        text = if (confirming.localAccepted) "Cancel" else "Decline",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            confirmButton = {
                ElevatedButton(
                    enabled = !confirming.localAccepted,
                    onClick = {
                        onFeedback()
                        connectionManager.acceptConnection(confirming.endpointId)
                    },
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = colors.buttonPrimaryBg,
                        contentColor = Color.White,
                        disabledContainerColor = if (colors.isDark) Color(0x3322C55E) else Color(0x2615803D),
                        disabledContentColor = if (colors.isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
                    )
                ) {
                    Text(
                        text = if (confirming.localAccepted) "Accepted ✓" else "Accept & Play",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
    }
}

@Composable
internal fun HostConfigSection(
    selectedTimeMinutes: Int,
    selectedTimeIncrementSeconds: Int,
    onTimeControlChange: (minutes: Int, incrementSeconds: Int) -> Unit,
    selectedHostColor: HostColorChoice,
    onHostColorChange: (HostColorChoice) -> Unit,
    allowHints: Boolean,
    onAllowHintsChange: (Boolean) -> Unit,
    enabled: Boolean
) {
    val colors = LocalAppColors.current

    // Time Control Card
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "Time Control",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(14.dp))
            TimeControlSelector(
                selectedMinutes = selectedTimeMinutes,
                selectedIncrementSeconds = selectedTimeIncrementSeconds,
                onSelect = onTimeControlChange,
                enabled = enabled
            )
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    // Play As Card
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "Play As",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(14.dp))
            val hostFontScale = LocalDensity.current.fontScale
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackColorChoices = hostFontScale >= 1.25f || maxWidth < 310.dp
                if (stackColorChoices) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HostColorChoice.entries.forEach { choice ->
                            val isSelected = selectedHostColor == choice
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = enabled) { onHostColorChange(choice) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFF93A8D6))
                                            .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(6.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            painter = painterResource(
                                                id = when (choice) {
                                                    HostColorChoice.WHITE -> R.drawable.piece_wk
                                                    HostColorChoice.BLACK -> R.drawable.piece_bk
                                                    HostColorChoice.RANDOM -> R.drawable.piece_rk
                                                }
                                            ),
                                            contentDescription = "${choice.label} King",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = choice.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else colors.textBody
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HostColorChoice.entries.forEach { choice ->
                            val isSelected = selectedHostColor == choice
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = enabled) { onHostColorChange(choice) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFF93A8D6))
                                            .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(6.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            painter = painterResource(
                                                id = when (choice) {
                                                    HostColorChoice.WHITE -> R.drawable.piece_wk
                                                    HostColorChoice.BLACK -> R.drawable.piece_bk
                                                    HostColorChoice.RANDOM -> R.drawable.piece_rk
                                                }
                                            ),
                                            contentDescription = "${choice.label} King",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = choice.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else colors.textBody,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    // Engine Hints Card
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "Engine Hints",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(14.dp))
            val hintsFontScale = LocalDensity.current.fontScale
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackHints = hintsFontScale >= 1.5f && maxWidth < 310.dp
                val hintChoices = listOf(true to "Allow Hints", false to "No Hints")
                if (stackHints) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        hintChoices.forEach { (optionEnabled, label) ->
                            val isSelected = allowHints == optionEnabled
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = enabled) { onAllowHintsChange(optionEnabled) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                )
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else colors.textBody,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        hintChoices.forEach { (optionEnabled, label) ->
                            val isSelected = allowHints == optionEnabled
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = enabled) { onAllowHintsChange(optionEnabled) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) colors.chipSelectedBg else colors.chipUnselectedBg,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
                                )
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else colors.textBody,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WaitingStatusCard(
    title: String,
    subtitle: String
) {
    val colors = LocalAppColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
        border = BorderStroke(1.5.dp, colors.activeCardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = colors.accent,
                strokeWidth = 3.dp
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun DiscoveredHostsCard(
    hosts: List<DiscoveredHost>,
    onSelectHost: (DiscoveredHost) -> Unit
) {
    val colors = LocalAppColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = colors.accent,
                    strokeWidth = 2.5.dp
                )
                Text(
                    text = if (hosts.isEmpty()) "Searching for nearby hosts..." else "Nearby Games Found (${hosts.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (hosts.isEmpty()) {
                Text(
                    text = "Make sure the other phone is nearby with SmartChess open on Host Game.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    hosts.forEach { host ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectHost(host) },
                            shape = RoundedCornerShape(14.dp),
                            color = colors.chipUnselectedBg,
                            border = BorderStroke(1.dp, colors.chipSelectedBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = host.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "Tap to join match",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                Text(
                                    text = "Join →",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.accent
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

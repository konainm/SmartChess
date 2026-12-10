package com.example.stockfishchess.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.stockfishchess.online.OnlineConnectionManager
import com.example.stockfishchess.online.OnlineConnectionState
import com.example.stockfishchess.ui.components.AppBackButtonRow
import com.example.stockfishchess.ui.theme.LocalAppColors
import kotlinx.coroutines.delay

private enum class OnlineLobbyRole {
    HOST, JOIN
}

@Composable
fun OnlineLobbyScreen(
    connectionManager: OnlineConnectionManager,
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
    val fontScale = LocalDensity.current.fontScale
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val connectionState by connectionManager.state.collectAsState()
    val isInternetAvailable by connectionManager.isInternetAvailable.collectAsState()

    var selectedRole by rememberSaveable { mutableStateOf(OnlineLobbyRole.HOST) }
    var joinCodeField by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }

    val scrollState = rememberScrollState()
    var wasInternetAvailable by remember { mutableStateOf(isInternetAvailable) }

    DisposableEffect(lifecycleOwner, connectionManager) {
        connectionManager.refreshNetworkState()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                connectionManager.refreshNetworkState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Live connectivity backstop while the Online Lobby is open so toggling Wi-Fi / mobile data
    // from Quick Settings updates the offline banner promptly even if a system callback races.
    LaunchedEffect(connectionManager) {
        while (true) {
            delay(1_000L)
            connectionManager.refreshNetworkState()
        }
    }

    // Bring the "No Internet Connection" banner into view if connectivity drops while scrolled down.
    LaunchedEffect(isInternetAvailable) {
        if (wasInternetAvailable && !isInternetAvailable) {
            scrollState.animateScrollTo(0)
        }
        wasInternetAvailable = isInternetAvailable
    }

    DisposableEffect(connectionManager) {
        onDispose {
            if (connectionManager.state.value !is OnlineConnectionState.Connected) {
                connectionManager.cancelHostingOrJoining()
            }
        }
    }

    val isBusy = connectionState is OnlineConnectionState.CreatingRoom ||
        connectionState is OnlineConnectionState.WaitingForGuest ||
        connectionState is OnlineConnectionState.JoiningRoom

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(scrollState),
        contentAlignment = Alignment.TopCenter
    ) {
        val screenWidth = maxWidth
        val horizontalPadding = if (screenWidth < 360.dp) 14.dp else 24.dp
        val cardPadding = if (screenWidth < 360.dp) 14.dp else 20.dp
        val stackTwoColOptions = fontScale >= 1.35f || screenWidth < 340.dp
        val effectiveContentWidthDp = (screenWidth.value - horizontalPadding.value * 2f).coerceAtMost(620f)
        val innerCardWidthDp = (effectiveContentWidthDp - cardPadding.value * 2f).coerceAtLeast(180f)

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
                    connectionManager.cancelHostingOrJoining()
                    onBack()
                }
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Online Multiplayer",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Play 2P over the internet with a 6-character room code",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.accent,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Live No-Internet Banner
            if (!isInternetAvailable) {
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
                            .padding(cardPadding)
                    ) {
                        Text(
                            text = "No Internet Connection",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (colors.isDark) Color(0xFFFFCDD2) else Color(0xFFB71C1C)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Connect to Wi-Fi or mobile data to host or join an online match.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (colors.isDark) Color(0xFFFFE5E7) else Color(0xFF8E1B1B)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        ElevatedButton(
                            onClick = {
                                onFeedback()
                                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                                } else {
                                    Intent(Settings.ACTION_WIRELESS_SETTINGS)
                                }
                                runCatching { context.startActivity(intent) }
                                    .onFailure {
                                        runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                                    }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.elevatedButtonColors(
                                containerColor = colors.buttonPrimaryBg,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                        ) {
                            Text(
                                text = "Network Settings",
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Error / Disconnected Banner
            val bannerMessage = when (val s = connectionState) {
                is OnlineConnectionState.Error -> s.message
                is OnlineConnectionState.Disconnected -> s.reason
                else -> null
            }
            if (bannerMessage != null && isInternetAvailable) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (colors.isDark) Color(0xFF3A1822) else Color(0xFFFFEBEE)
                    ),
                    border = BorderStroke(1.dp, Color(0xFFE57373))
                ) {
                    if (stackTwoColOptions) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = cardPadding, vertical = 12.dp)
                        ) {
                            Text(
                                text = bannerMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (colors.isDark) Color(0xFFFFCDD2) else Color(0xFFB71C1C)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(
                                onClick = {
                                    onFeedback()
                                    connectionManager.clearError()
                                },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text(
                                    text = "Dismiss",
                                    color = if (colors.isDark) Color.White else Color(0xFFB71C1C)
                                )
                            }
                        }
                    } else {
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
                Column(modifier = Modifier.padding(cardPadding)) {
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
                OnlineLobbyRole.HOST to "Host Game",
                OnlineLobbyRole.JOIN to "Join Game"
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    roleOptions.forEach { (role, label) ->
                        val isSelected = selectedRole == role
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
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

            if (selectedRole == OnlineLobbyRole.HOST) {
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
                    is OnlineConnectionState.CreatingRoom -> {
                        OnlineStatusCard(
                            title = "Creating Room...",
                            subtitle = "Setting up your online match...",
                            cardPadding = cardPadding
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        ElevatedButton(
                            onClick = {
                                onFeedback()
                                connectionManager.cancelHostingOrJoining()
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.elevatedButtonColors(
                                containerColor = Color(0xFFB3261E),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                        ) {
                            Text(
                                text = "Cancel",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    is OnlineConnectionState.WaitingForGuest -> {
                        val formattedCode = OnlineConnectionManager.formatRoomCode(s.roomCode)
                        val codeFontSp = ((innerCardWidthDp / 9.2f) / fontScale).coerceIn(13f, 30f).sp
                        val codeLetterSpacingSp = if (fontScale >= 1.4f || screenWidth < 360.dp) 1.5.sp else 4.sp
                        val codePillHorizontalPadding = if (fontScale >= 1.4f || screenWidth < 360.dp) 14.dp else 22.dp
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                            elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                            border = BorderStroke(1.5.dp, colors.activeCardBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(cardPadding),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = colors.accent,
                                        strokeWidth = 2.5.dp
                                    )
                                    Text(
                                        text = "Waiting for Opponent",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Share this room code with the other player to start the game:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = colors.chipUnselectedBg,
                                    border = BorderStroke(1.5.dp, colors.activeCardBorder)
                                ) {
                                    Text(
                                        text = formattedCode,
                                        fontSize = codeFontSp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = codeLetterSpacingSp,
                                        color = colors.accent,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(
                                            horizontal = codePillHorizontalPadding,
                                            vertical = 12.dp
                                        )
                                    )
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                val copyAction: () -> Unit = {
                                    onFeedback()
                                    clipboardManager.setText(AnnotatedString(formattedCode))
                                    Toast.makeText(context, "Room code copied", Toast.LENGTH_SHORT).show()
                                }
                                val shareAction: () -> Unit = {
                                    onFeedback()
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Join my SmartChess online match! Open Online Multiplayer → Join Game and enter room code: $formattedCode"
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Room Code"))
                                }
                                if (stackTwoColOptions) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = copyAction,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, colors.cardBorder),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                                        ) {
                                            Text("Copy Code", fontWeight = FontWeight.SemiBold)
                                        }
                                        ElevatedButton(
                                            onClick = shareAction,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.elevatedButtonColors(
                                                containerColor = colors.buttonPrimaryBg,
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                                        ) {
                                            Text("Share Invite", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(IntrinsicSize.Max),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = copyAction,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, colors.cardBorder),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .heightIn(min = 44.dp)
                                        ) {
                                            Text("Copy Code", fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                                        }
                                        ElevatedButton(
                                            onClick = shareAction,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.elevatedButtonColors(
                                                containerColor = colors.buttonPrimaryBg,
                                                contentColor = Color.White
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .heightIn(min = 44.dp)
                                        ) {
                                            Text("Share Invite", fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        ElevatedButton(
                            onClick = {
                                onFeedback()
                                connectionManager.cancelHostingOrJoining()
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.elevatedButtonColors(
                                containerColor = Color(0xFFB3261E),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                        ) {
                            Text(
                                text = "Cancel Room",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    is OnlineConnectionState.Connected -> {
                        OnlineStatusCard(
                            title = "Connected to ${s.peerName}",
                            subtitle = "Starting your chess match...",
                            cardPadding = cardPadding
                        )
                    }

                    else -> {
                        ElevatedButton(
                            onClick = {
                                onFeedback()
                                connectionManager.startHosting(playerName.ifBlank { Build.MODEL })
                            },
                            enabled = isInternetAvailable,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.elevatedButtonColors(
                                containerColor = colors.buttonPrimaryBg,
                                contentColor = Color.White,
                                disabledContainerColor = colors.buttonDisabledBg,
                                disabledContentColor = colors.buttonDisabledText
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                        ) {
                            Text(
                                text = "Create Online Room",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                // Join Game Section
                when (val s = connectionState) {
                    is OnlineConnectionState.JoiningRoom -> {
                        OnlineStatusCard(
                            title = "Joining ${OnlineConnectionManager.formatRoomCode(s.roomCode)}...",
                            subtitle = "Connecting to your opponent...",
                            cardPadding = cardPadding
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        ElevatedButton(
                            onClick = {
                                onFeedback()
                                connectionManager.cancelHostingOrJoining()
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.elevatedButtonColors(
                                containerColor = Color(0xFFB3261E),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                        ) {
                            Text(
                                text = "Cancel",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    is OnlineConnectionState.Connected -> {
                        OnlineStatusCard(
                            title = "Connected to ${s.peerName}",
                            subtitle = "Receiving game settings from host...",
                            cardPadding = cardPadding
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                        ) {
                            Text(
                                text = "Cancel",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    else -> {
                        val isCodeReady = OnlineConnectionManager.isValidRoomCode(joinCodeField.text)
                        val pasteCodeAction: () -> Unit = {
                            onFeedback()
                            val clip = clipboardManager.getText()?.text.orEmpty()
                            val extracted = extractCodeFromText(clip)
                            if (extracted.isNotEmpty()) {
                                joinCodeField = TextFieldValue(
                                    text = extracted,
                                    selection = TextRange(extracted.length)
                                )
                                connectionManager.clearError()
                            } else {
                                Toast.makeText(context, "No room code in clipboard", Toast.LENGTH_SHORT).show()
                            }
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                            elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                            border = BorderStroke(1.dp, colors.cardBorder)
                        ) {
                            Column(modifier = Modifier.padding(cardPadding)) {
                                Text(
                                    text = "Enter Room Code",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Enter the 6-character room code shared by the other player. Time control, colors, and hints are chosen by the host.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                OutlinedTextField(
                                    value = joinCodeField,
                                    onValueChange = { incoming ->
                                        val cleaned = OnlineConnectionManager.normalizeRoomCode(incoming.text)
                                        val rawStart = incoming.selection.start.coerceIn(0, incoming.text.length)
                                        val rawEnd = incoming.selection.end.coerceIn(0, incoming.text.length)
                                        val mappedStart = OnlineConnectionManager
                                            .normalizeRoomCode(incoming.text.substring(0, rawStart))
                                            .length
                                            .coerceAtMost(cleaned.length)
                                        val mappedEnd = OnlineConnectionManager
                                            .normalizeRoomCode(incoming.text.substring(0, rawEnd))
                                            .length
                                            .coerceAtMost(cleaned.length)
                                        joinCodeField = TextFieldValue(
                                            text = cleaned,
                                            selection = TextRange(mappedStart, mappedEnd)
                                        )
                                        connectionManager.clearError()
                                    },
                                    singleLine = true,
                                    visualTransformation = RoomCodeVisualTransformation,
                                    placeholder = { Text("ABC-DEF", color = colors.textSecondary) },
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Characters,
                                        autoCorrectEnabled = false,
                                        keyboardType = KeyboardType.Ascii,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            if (isCodeReady && isInternetAvailable) {
                                                onFeedback()
                                                connectionManager.joinRoom(
                                                    rawCode = joinCodeField.text,
                                                    playerName = playerName.ifBlank { Build.MODEL }
                                                )
                                            }
                                        }
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = colors.chipSelectedBorder,
                                        unfocusedBorderColor = colors.cardBorder,
                                        focusedTextColor = colors.textPrimary,
                                        unfocusedTextColor = colors.textPrimary,
                                        cursorColor = colors.accent
                                    ),
                                    trailingIcon = if (!stackTwoColOptions) {
                                        {
                                            TextButton(onClick = pasteCodeAction) {
                                                Text("Paste", color = colors.accent, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (stackTwoColOptions) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    OutlinedButton(
                                        onClick = pasteCodeAction,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, colors.cardBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 44.dp)
                                    ) {
                                        Text(
                                            text = "Paste Room Code",
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        ElevatedButton(
                            onClick = {
                                onFeedback()
                                connectionManager.joinRoom(
                                    rawCode = joinCodeField.text,
                                    playerName = playerName.ifBlank { Build.MODEL }
                                )
                            },
                            enabled = isCodeReady && isInternetAvailable,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.elevatedButtonColors(
                                containerColor = colors.buttonPrimaryBg,
                                contentColor = Color.White,
                                disabledContainerColor = colors.buttonDisabledBg,
                                disabledContentColor = colors.buttonDisabledText
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                        ) {
                            Text(
                                text = "Join Match",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun OnlineStatusCard(
    title: String,
    subtitle: String,
    cardPadding: Dp = 20.dp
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
                .padding(cardPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = colors.accent,
                strokeWidth = 3.dp
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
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

private fun extractCodeFromText(raw: String): String {
    val match = Regex("[A-Za-z2-9]{3}-?[A-Za-z2-9]{3}").find(raw)
    return if (match != null) {
        OnlineConnectionManager.normalizeRoomCode(match.value)
    } else {
        OnlineConnectionManager.normalizeRoomCode(raw)
    }
}

internal object RoomCodeVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val formatted = if (raw.length > 3) {
            "${raw.substring(0, 3)}-${raw.substring(3)}"
        } else {
            raw
        }
        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, raw.length)
                return if (raw.length <= 3 || clamped <= 3) clamped else clamped + 1
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, formatted.length)
                return if (raw.length <= 3 || clamped <= 3) clamped else clamped - 1
            }
        }
        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }
}

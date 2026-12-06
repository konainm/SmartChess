package com.example.stockfishchess.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stockfishchess.game.GameMode
import com.example.stockfishchess.game.PgnImporter
import com.example.stockfishchess.game.SavedGame
import com.example.stockfishchess.ui.components.AppBackButtonRow
import com.example.stockfishchess.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SavedGamesScreen(
    savedGames: List<SavedGame>,
    onViewGame: (SavedGame) -> Unit,
    onResumeGame: (SavedGame) -> Unit,
    onImportPgnGame: (SavedGame) -> Unit,
    onExportPgn: (SavedGame) -> Unit,
    onDeleteGame: (SavedGame) -> Unit,
    onFeedback: () -> Unit = {},
    onBack: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    var gamePendingDelete by remember { mutableStateOf<SavedGame?>(null) }
    var showImportDialog by rememberSaveable { mutableStateOf(false) }
    var importTitleInput by rememberSaveable { mutableStateOf("") }
    // Keep potentially large PGN text out of savedInstanceState Bundle to avoid TransactionTooLargeException
    var importPgnInput by remember { mutableStateOf("") }
    var importError by rememberSaveable { mutableStateOf<String?>(null) }
    var isImportingPgn by remember { mutableStateOf(false) }

    val dateFormatter = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }

    val openPgnFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val readResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            readBoundedUtf8(stream, PgnImporter.MAX_PGN_CHARS)
                        }
                    }
                }
                readResult.onSuccess { content ->
                    if (!content.isNullOrBlank()) {
                        importPgnInput = content
                        importError = null
                    } else {
                        importError = "Selected file is empty."
                    }
                }.onFailure { err ->
                    importError = err.message ?: "Could not read selected file."
                }
            }
        }
    }

    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val horizontalPadding = if (maxWidth < 360.dp) 12.dp else 20.dp
        val stackCardHeader = fontScale >= 1.35f || maxWidth < 330.dp
        val stackCardActions = fontScale >= 1.25f || maxWidth < 350.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .padding(horizontal = horizontalPadding, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AppBackButtonRow(
                onBack = {
                    onFeedback()
                    onBack()
                },
                trailingContent = {
                    ElevatedButton(
                        onClick = {
                            onFeedback()
                            importTitleInput = ""
                            importPgnInput = ""
                            importError = null
                            showImportDialog = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.elevatedButtonColors(
                            containerColor = colors.buttonPrimaryBg,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "+ Import PGN",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Saved Games",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (savedGames.isEmpty()) {
                    "Save matches or import any PGN to analyze with Stockfish"
                } else {
                    if (savedGames.size == 1) "1 saved game" else "${savedGames.size} saved games"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.accent,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(18.dp))

            if (savedGames.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                    elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 30.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No Saved Games Yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Save an active game via the three-dots menu (⋮), or import any PGN from the web to analyze with Stockfish.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        ElevatedButton(
                            onClick = {
                                onFeedback()
                                importTitleInput = ""
                                importPgnInput = ""
                                importError = null
                                showImportDialog = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.elevatedButtonColors(
                                containerColor = colors.buttonPrimaryBg,
                                contentColor = Color.White
                            )
                        ) {
                            Text("Import PGN", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    items(savedGames, key = { it.id }, contentType = { "saved_game" }) { game ->
                        val modeBadge = when {
                            game.isImportedPgn -> "IMPORTED PGN"
                            game.mode == GameMode.ONE_PLAYER -> "VS ENGINE"
                            game.mode == GameMode.TWO_PLAYER -> "LOCAL"
                            game.mode == GameMode.ONLINE_TWO_PLAYER -> "ONLINE"
                            else -> "NEARBY"
                        }
                        val savedDateText = remember(game.savedAtMs) {
                            dateFormatter.format(Date(game.savedAtMs))
                        }
                        val canResume = !game.isImportedPgn &&
                            !game.mode.isRemoteMultiplayer &&
                            game.resultTag == "*"

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onFeedback()
                                    onViewGame(game)
                                },
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.cardBg),
                    elevation = CardDefaults.cardElevation(defaultElevation = colors.cardElevation),
                            border = BorderStroke(1.dp, colors.cardBorder)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                if (stackCardHeader) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = game.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (colors.isDark) Color(0xFF1A3056) else Color(0xFFDCE8FF)
                                        ) {
                                            Text(
                                                text = modeBadge,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.6.sp,
                                                color = if (colors.isDark) Color(0xFF8CF0FF) else Color(0xFF183B9C),
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = game.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f).padding(end = 10.dp)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (colors.isDark) Color(0xFF1A3056) else Color(0xFFDCE8FF)
                                        ) {
                                            Text(
                                                text = modeBadge,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.6.sp,
                                                color = if (colors.isDark) Color(0xFF8CF0FF) else Color(0xFF183B9C),
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                Text(
                                    text = game.statusSummary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textBody,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (game.isImportedPgn && !game.playedDate.isNullOrBlank()) {
                                        "Game Played: ${game.playedDate} • Saved: $savedDateText"
                                    } else {
                                        "Saved: $savedDateText"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                if (stackCardActions) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ElevatedButton(
                                            onClick = {
                                                onFeedback()
                                                if (canResume) onResumeGame(game) else onViewGame(game)
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.elevatedButtonColors(
                                                containerColor = colors.buttonPrimaryBg,
                                                contentColor = Color.White
                                            ),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = if (canResume) "Resume" else "View",
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    onFeedback()
                                                    onExportPgn(game)
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                border = BorderStroke(1.dp, colors.cardBorder),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    text = "Export PGN",
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.sp,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                            TextButton(
                                                onClick = {
                                                    onFeedback()
                                                    gamePendingDelete = game
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFF6E6E))
                                            ) {
                                                Text(
                                                    text = "Delete",
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (canResume) {
                                            ElevatedButton(
                                                onClick = {
                                                    onFeedback()
                                                    onResumeGame(game)
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.elevatedButtonColors(
                                                    containerColor = colors.buttonPrimaryBg,
                                                    contentColor = Color.White
                                                ),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    text = "Resume",
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.sp
                                                )
                                            }
                                        } else {
                                            ElevatedButton(
                                                onClick = {
                                                    onFeedback()
                                                    onViewGame(game)
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.elevatedButtonColors(
                                                    containerColor = colors.buttonPrimaryBg,
                                                    contentColor = Color.White
                                                ),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    text = "View",
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                onFeedback()
                                                onExportPgn(game)
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, colors.cardBorder),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "Export PGN",
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        TextButton(
                                            onClick = {
                                                onFeedback()
                                                gamePendingDelete = game
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                            colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFF6E6E))
                                        ) {
                                            Text(
                                                text = "Delete",
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp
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
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = colors.dialogBg,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textBody,
            title = { Text("Import PGN", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "Paste any standard PGN from Chess.com, Lichess, or the web—or pick a .pgn file from your device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    if (fontScale >= 1.35f) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onFeedback()
                                    val clipText = clipboardManager.getText()?.text
                                    when {
                                        clipText.isNullOrBlank() -> importError = "Clipboard is empty."
                                        clipText.length > PgnImporter.MAX_PGN_CHARS ->
                                            importError = "Clipboard PGN is too large (max ${PgnImporter.MAX_PGN_CHARS / 1024} KB)."
                                        else -> {
                                            importPgnInput = clipText
                                            importError = null
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.cardBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Paste", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = {
                                    onFeedback()
                                    openPgnFileLauncher.launch(arrayOf("application/x-chess-pgn", "text/plain", "*/*"))
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.cardBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Pick .pgn File", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onFeedback()
                                    val clipText = clipboardManager.getText()?.text
                                    when {
                                        clipText.isNullOrBlank() -> importError = "Clipboard is empty."
                                        clipText.length > PgnImporter.MAX_PGN_CHARS ->
                                            importError = "Clipboard PGN is too large (max ${PgnImporter.MAX_PGN_CHARS / 1024} KB)."
                                        else -> {
                                            importPgnInput = clipText
                                            importError = null
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.cardBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Paste", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    onFeedback()
                                    openPgnFileLauncher.launch(arrayOf("application/x-chess-pgn", "text/plain", "*/*"))
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.cardBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Pick .pgn File", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = importTitleInput,
                        onValueChange = { if (it.length <= 48) importTitleInput = it },
                        singleLine = true,
                        label = { Text("Title (optional)", color = colors.textSecondary) },
                        placeholder = { Text("Auto-filled from PGN headers", color = colors.textSecondary) },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.chipSelectedBorder,
                            unfocusedBorderColor = colors.cardBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            cursorColor = colors.accent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = importPgnInput,
                        onValueChange = {
                            importPgnInput = it
                            if (importError != null) importError = null
                        },
                        minLines = 5,
                        maxLines = 8,
                        label = { Text("PGN text", color = colors.textSecondary) },
                        placeholder = { Text("1. e4 e5 2. Nf3 Nc6 ...", color = colors.textSecondary) },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.chipSelectedBorder,
                            unfocusedBorderColor = colors.cardBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            cursorColor = colors.accent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (importError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = importError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (colors.isDark) Color(0xFFFF8A80) else Color(0xFFB71C1C),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onFeedback()
                        showImportDialog = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.accent)
                ) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                ElevatedButton(
                    enabled = !isImportingPgn,
                    onClick = {
                        onFeedback()
                        val rawPgn = importPgnInput
                        val title = importTitleInput
                        isImportingPgn = true
                        scope.launch {
                            val parsed = withContext(Dispatchers.Default) {
                                PgnImporter.parseToSavedGame(
                                    rawPgn = rawPgn,
                                    customTitle = title
                                )
                            }
                            isImportingPgn = false
                            parsed.onSuccess { importedGame ->
                                showImportDialog = false
                                onImportPgnGame(importedGame)
                            }.onFailure { err ->
                                importError = err.message ?: "Invalid PGN."
                            }
                        }
                    },
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = colors.buttonPrimaryBg,
                        contentColor = Color.White
                    )
                ) {
                    Text(if (isImportingPgn) "Importing..." else "Import & View", fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    val pendingDelete = gamePendingDelete
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { gamePendingDelete = null },
            containerColor = colors.dialogBg,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textBody,
            title = { Text("Delete Saved Game?", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to delete \"${pendingDelete.title}\"? This cannot be undone.") },
            dismissButton = {
                TextButton(
                    onClick = {
                        onFeedback()
                        gamePendingDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.accent)
                ) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                ElevatedButton(
                    onClick = {
                        onFeedback()
                        gamePendingDelete = null
                        onDeleteGame(pendingDelete)
                    },
                    colors = ButtonDefaults.elevatedButtonColors(
                        containerColor = Color(0xFFB3261E),
                        contentColor = Color.White
                    )
                ) {
                    Text("Delete")
                }
            }
        )
    }
}

private fun readBoundedUtf8(stream: InputStream, maxBytes: Int): String {
    val buffer = ByteArray(8 * 1024)
    val output = ByteArrayOutputStream()
    var total = 0
    while (true) {
        val read = stream.read(buffer)
        if (read == -1) break
        total += read
        if (total > maxBytes) {
            throw IllegalArgumentException("Selected file is too large (max ${maxBytes / 1024} KB).")
        }
        output.write(buffer, 0, read)
    }
    return output.toString(StandardCharsets.UTF_8.name())
}

package com.example.stockfishchess.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.stockfishchess.BuildConfig
import com.example.stockfishchess.nearby.NearbyProtocol
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Constants
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class GameMode {
    ONE_PLAYER, TWO_PLAYER, NEARBY_TWO_PLAYER
}

enum class BoardPieceOrientation(val label: String, val subtitle: String) {
    FACE_WHITE("Face White", "All face White"),
    FACE_TO_FACE("Face-to-Face", "Opposite"),
    FACE_BLACK("Face Black", "All face Black")
}

class GameViewModel : ViewModel() {
    private val _board = MutableStateFlow(Board())
    val board: StateFlow<Board> = _board.asStateFlow()

    private val _gameMode = MutableStateFlow(GameMode.TWO_PLAYER)
    val gameMode: StateFlow<GameMode> = _gameMode.asStateFlow()

    private val _playerSide = MutableStateFlow(Side.WHITE)
    val playerSide: StateFlow<Side> = _playerSide.asStateFlow()

    private val _engineElo = MutableStateFlow(3650)
    val engineElo: StateFlow<Int> = _engineElo.asStateFlow()

    private val _pieceOrientationIn2P = MutableStateFlow(BoardPieceOrientation.FACE_WHITE)
    val pieceOrientationIn2P: StateFlow<BoardPieceOrientation> = _pieceOrientationIn2P.asStateFlow()

    private val _engineMaxThinkTimeMs = MutableStateFlow<Long?>(null)
    val engineMaxThinkTimeMs: StateFlow<Long?> = _engineMaxThinkTimeMs.asStateFlow()

    private val _allowHints = MutableStateFlow(true)
    val allowHints: StateFlow<Boolean> = _allowHints.asStateFlow()

    private val _hintMove = MutableStateFlow<Move?>(null)
    val hintMove: StateFlow<Move?> = _hintMove.asStateFlow()

    private val fens = mutableListOf<String>()
    private val moves = mutableListOf<Move>()
    private val moveRecordList = mutableListOf<MoveRecord>()

    private val _moveHistory = MutableStateFlow<List<Move>>(emptyList())
    val moveHistory: StateFlow<List<Move>> = _moveHistory.asStateFlow()

    private val _moveRecords = MutableStateFlow<List<MoveRecord>>(emptyList())
    val moveRecords: StateFlow<List<MoveRecord>> = _moveRecords.asStateFlow()

    private val _currentViewIndex = MutableStateFlow(0)
    val currentViewIndex: StateFlow<Int> = _currentViewIndex.asStateFlow()

    private val _displayedBoard = MutableStateFlow(Board())
    val displayedBoard: StateFlow<Board> = _displayedBoard.asStateFlow()

    private val _displayedBoardFen = MutableStateFlow(Constants.startStandardFENPosition)
    val displayedBoardFen: StateFlow<String> = _displayedBoardFen.asStateFlow()

    private var cachedTargetsFen: String? = null
    private var cachedLegalTargetsBySquare: Map<Square, Set<Square>> = emptyMap()

    val timerManager = TimerManager(viewModelScope)

    private val _isGameOver = MutableStateFlow(false)
    val isGameOver: StateFlow<Boolean> = _isGameOver.asStateFlow()

    private val _gameOverMessage = MutableStateFlow("")
    val gameOverMessage: StateFlow<String> = _gameOverMessage.asStateFlow()

    // Nearby 2-player state
    private val _localPlayerName = MutableStateFlow("You")
    val localPlayerName: StateFlow<String> = _localPlayerName.asStateFlow()

    private val _opponentName = MutableStateFlow("Opponent")
    val opponentName: StateFlow<String> = _opponentName.asStateFlow()

    private val _peerDisconnected = MutableStateFlow(false)
    val peerDisconnected: StateFlow<Boolean> = _peerDisconnected.asStateFlow()

    private val _pendingDrawOfferFromOpponent = MutableStateFlow(false)
    val pendingDrawOfferFromOpponent: StateFlow<Boolean> = _pendingDrawOfferFromOpponent.asStateFlow()

    private val _drawOfferSent = MutableStateFlow(false)
    val drawOfferSent: StateFlow<Boolean> = _drawOfferSent.asStateFlow()

    private val _pendingRematchFromOpponent = MutableStateFlow(false)
    val pendingRematchFromOpponent: StateFlow<Boolean> = _pendingRematchFromOpponent.asStateFlow()

    private val _rematchRequested = MutableStateFlow(false)
    val rematchRequested: StateFlow<Boolean> = _rematchRequested.asStateFlow()

    private val _nearbyNotice = MutableStateFlow<String?>(null)
    val nearbyNotice: StateFlow<String?> = _nearbyNotice.asStateFlow()

    // Saved-game Viewer / Replay mode state
    private val _isReplayMode = MutableStateFlow(false)
    val isReplayMode: StateFlow<Boolean> = _isReplayMode.asStateFlow()

    private val _canResumeFromReplay = MutableStateFlow(false)
    val canResumeFromReplay: StateFlow<Boolean> = _canResumeFromReplay.asStateFlow()

    private val _replayWhiteLabel = MutableStateFlow<String?>(null)
    val replayWhiteLabel: StateFlow<String?> = _replayWhiteLabel.asStateFlow()

    private val _replayBlackLabel = MutableStateFlow<String?>(null)
    val replayBlackLabel: StateFlow<String?> = _replayBlackLabel.asStateFlow()

    private var lastLoadedSavedGame: SavedGame? = null

    init {
        viewModelScope.launch {
            timerManager.isGameOver.collect { timeout ->
                if (timeout) {
                    _isGameOver.value = true
                    val winner = if (_board.value.sideToMove == Side.WHITE) "Black" else "White"
                    _gameOverMessage.value = "Time out! $winner wins."
                }
            }
        }
    }

    private var lastTimeMinutes: Int = 0
    private var lastCustomFen: String? = null

    fun getLastTimeMinutes(): Int = lastTimeMinutes

    fun startGame(
        mode: GameMode,
        timeMinutes: Int,
        playerColor: Side = Side.WHITE,
        customFen: String? = null,
        elo: Int = 3650,
        pieceOrientation: BoardPieceOrientation = BoardPieceOrientation.FACE_WHITE,
        allowHints: Boolean = true,
        engineMaxThinkTimeSeconds: Int? = null,
        localPlayerName: String = "You",
        opponentName: String = "Opponent"
    ) {
        _gameMode.value = mode
        _playerSide.value = playerColor
        _engineElo.value = elo.coerceIn(500, 3650)
        _allowHints.value = allowHints
        _engineMaxThinkTimeMs.value = engineMaxThinkTimeSeconds?.let { it.coerceIn(1, 60) * 1000L }
        _pieceOrientationIn2P.value = if (mode == GameMode.TWO_PLAYER) {
            pieceOrientation
        } else {
            BoardPieceOrientation.FACE_WHITE
        }
        _localPlayerName.value = localPlayerName.ifBlank { "You" }
        _opponentName.value = opponentName.ifBlank { "Opponent" }
        _peerDisconnected.value = false
        _pendingDrawOfferFromOpponent.value = false
        _drawOfferSent.value = false
        _pendingRematchFromOpponent.value = false
        _rematchRequested.value = false
        _nearbyNotice.value = null
        _isReplayMode.value = false
        _canResumeFromReplay.value = false
        _replayWhiteLabel.value = null
        _replayBlackLabel.value = null
        lastLoadedSavedGame = null

        val safeTimeMinutes = timeMinutes.coerceIn(0, 180)
        lastTimeMinutes = safeTimeMinutes
        val safeCustomFen = customFen?.takeIf { FenValidator.isValid(it) }
        lastCustomFen = safeCustomFen

        val newBoard = Board()
        if (safeCustomFen != null) {
            runCatching { newBoard.loadFromFen(safeCustomFen) }
        }
        _board.value = newBoard

        fens.clear()
        moves.clear()
        moveRecordList.clear()
        fens.add(newBoard.fen)
        _moveHistory.value = emptyList()
        _moveRecords.value = emptyList()
        _currentViewIndex.value = 0
        _displayedBoard.value = newBoard.clone()
        _displayedBoardFen.value = fens.first()
        cachedTargetsFen = null

        _isGameOver.value = false
        _gameOverMessage.value = ""
        _hintMove.value = null

        timerManager.start(safeTimeMinutes)
        timerManager.switchTurn(newBoard.sideToMove == Side.WHITE)
    }

    fun resetGame() {
        startGame(
            mode = _gameMode.value,
            timeMinutes = lastTimeMinutes,
            playerColor = _playerSide.value,
            customFen = lastCustomFen,
            elo = _engineElo.value,
            pieceOrientation = _pieceOrientationIn2P.value,
            allowHints = _allowHints.value,
            engineMaxThinkTimeSeconds = _engineMaxThinkTimeMs.value?.let { (it / 1000L).toInt() },
            localPlayerName = _localPlayerName.value,
            opponentName = _opponentName.value
        )
    }

    fun startNearbyRematch(
        newPlayerColor: Side,
        timeMinutes: Int = lastTimeMinutes,
        allowHints: Boolean = _allowHints.value
    ) {
        startGame(
            mode = GameMode.NEARBY_TWO_PLAYER,
            timeMinutes = timeMinutes,
            playerColor = newPlayerColor,
            allowHints = allowHints,
            localPlayerName = _localPlayerName.value,
            opponentName = _opponentName.value
        )
    }

    fun setHintMove(move: Move?) {
        _hintMove.value = move
    }

    fun makeMove(move: Move): Boolean {
        if (_isGameOver.value || _isReplayMode.value) return false

        val currentBoard = _board.value

        if (_gameMode.value == GameMode.NEARBY_TWO_PLAYER) {
            if (_peerDisconnected.value) return false
            if (_currentViewIndex.value != moves.size) return false
            if (currentBoard.sideToMove != _playerSide.value) return false
        } else if (_currentViewIndex.value < moves.size) {
            // If we are viewing a past move in offline modes and make a new move, truncate history
            moves.subList(_currentViewIndex.value, moves.size).clear()
            moveRecordList.subList(_currentViewIndex.value, moveRecordList.size).clear()
            fens.subList(_currentViewIndex.value + 1, fens.size).clear()
            currentBoard.loadFromFen(fens.last())
        }

        val legalMoves = try {
            MoveGenerator.generateLegalMoves(currentBoard)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) android.util.Log.e("GameViewModel", "Error generating legal moves", e)
            emptyList()
        }
        val isLegal = legalMoves.contains(move)
        if (BuildConfig.DEBUG) {
            android.util.Log.d("GameViewModel", "Attempting move: $move, isLegal: $isLegal")
        }

        if (isLegal) {
            val boardBefore = currentBoard.clone()
            currentBoard.doMove(move)
            val record = PgnFormatter.formatMove(boardBefore, move, legalMoves, currentBoard)
            moves.add(move)
            moveRecordList.add(record)
            fens.add(currentBoard.fen)

            _board.value = currentBoard.clone()
            _moveHistory.value = moves.toList()
            _moveRecords.value = moveRecordList.toList()
            _currentViewIndex.value = moves.size
            _displayedBoard.value = currentBoard.clone()
            _displayedBoardFen.value = fens.last()
            cachedTargetsFen = null
            _hintMove.value = null
            _pendingDrawOfferFromOpponent.value = false
            _drawOfferSent.value = false

            timerManager.switchTurn(currentBoard.sideToMove == Side.WHITE)

            checkGameOver(currentBoard)
            return true
        }
        return false
    }

    fun applyRemoteMove(
        uci: String,
        expectedMoveNumber: Int,
        whiteTimeMs: Long,
        blackTimeMs: Long
    ): Boolean {
        if (_gameMode.value != GameMode.NEARBY_TWO_PLAYER || _isGameOver.value) return false
        if (expectedMoveNumber != moves.size + 1) return false

        val currentBoard = _board.value
        if (currentBoard.sideToMove == _playerSide.value) return false

        val move = NearbyProtocol.parseUciMove(uci, currentBoard.sideToMove) ?: return false
        val legalMoves = try {
            MoveGenerator.generateLegalMoves(currentBoard)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) android.util.Log.e("GameViewModel", "Error generating legal moves for remote move", e)
            emptyList()
        }
        if (!legalMoves.contains(move)) return false

        val boardBefore = currentBoard.clone()
        currentBoard.doMove(move)
        val record = PgnFormatter.formatMove(boardBefore, move, legalMoves, currentBoard)
        moves.add(move)
        moveRecordList.add(record)
        fens.add(currentBoard.fen)

        _board.value = currentBoard.clone()
        _moveHistory.value = moves.toList()
        _moveRecords.value = moveRecordList.toList()
        _currentViewIndex.value = moves.size
        _displayedBoard.value = currentBoard.clone()
        _displayedBoardFen.value = fens.last()
        cachedTargetsFen = null
        _hintMove.value = null
        _pendingDrawOfferFromOpponent.value = false
        _drawOfferSent.value = false

        // Keep local player's clock authoritative and prevent opponent from inflating their own clock
        val currentWhite = timerManager.whiteTimeMs.value
        val currentBlack = timerManager.blackTimeMs.value
        val localIsWhite = _playerSide.value == Side.WHITE
        val safeWhiteTime = if (localIsWhite) currentWhite else whiteTimeMs.coerceIn(0L, currentWhite + 2_000L)
        val safeBlackTime = if (!localIsWhite) currentBlack else blackTimeMs.coerceIn(0L, currentBlack + 2_000L)
        timerManager.syncClock(
            whiteTimeMs = safeWhiteTime,
            blackTimeMs = safeBlackTime,
            isWhiteTurn = currentBoard.sideToMove == Side.WHITE
        )

        checkGameOver(currentBoard)
        return true
    }

    fun resignNearbyGame() {
        if (_isGameOver.value) return
        val winner = if (_playerSide.value == Side.WHITE) "Black" else "White"
        _isGameOver.value = true
        _gameOverMessage.value = "You resigned. $winner wins."
        _pendingDrawOfferFromOpponent.value = false
        _drawOfferSent.value = false
        timerManager.stop()
    }

    fun onOpponentResigned() {
        if (_isGameOver.value) return
        _isGameOver.value = true
        _gameOverMessage.value = "${_opponentName.value} resigned. You win!"
        _pendingDrawOfferFromOpponent.value = false
        _drawOfferSent.value = false
        timerManager.stop()
    }

    fun onDrawOfferSent() {
        if (!_isGameOver.value) {
            _drawOfferSent.value = true
        }
    }

    fun onDrawOfferReceived() {
        if (!_isGameOver.value) {
            _pendingDrawOfferFromOpponent.value = true
        }
    }

    fun onDrawAccepted() {
        if (_isGameOver.value) return
        if (!_pendingDrawOfferFromOpponent.value && !_drawOfferSent.value) return
        _pendingDrawOfferFromOpponent.value = false
        _drawOfferSent.value = false
        _isGameOver.value = true
        _gameOverMessage.value = "Draw agreed!"
        timerManager.stop()
    }

    fun onDrawDeclined() {
        _drawOfferSent.value = false
        _nearbyNotice.value = "${_opponentName.value} declined your draw offer."
    }

    fun dismissIncomingDrawOffer() {
        _pendingDrawOfferFromOpponent.value = false
    }

    fun onRematchRequestedByLocal() {
        _rematchRequested.value = true
    }

    fun onRematchRequestedByOpponent() {
        _pendingRematchFromOpponent.value = true
    }

    fun onRematchDeclined() {
        _rematchRequested.value = false
        _nearbyNotice.value = "${_opponentName.value} declined the rematch."
    }

    fun dismissIncomingRematch() {
        _pendingRematchFromOpponent.value = false
    }

    fun onOpponentDisconnected(reason: String) {
        _peerDisconnected.value = true
        _pendingDrawOfferFromOpponent.value = false
        _drawOfferSent.value = false
        _pendingRematchFromOpponent.value = false
        _rematchRequested.value = false
        timerManager.stop()
        if (!_isGameOver.value) {
            _isGameOver.value = true
            _gameOverMessage.value = reason
        } else {
            _nearbyNotice.value = reason
        }
    }

    fun clearNearbyNotice() {
        _nearbyNotice.value = null
    }

    private fun getPlayerDisplayNames(): Pair<String, String> {
        val mode = _gameMode.value
        val side = _playerSide.value
        val engineName = "Stockfish 19 (${_engineElo.value})"
        val whiteName = when {
            mode == GameMode.ONE_PLAYER && side == Side.BLACK -> engineName
            mode == GameMode.NEARBY_TWO_PLAYER && side == Side.WHITE -> _localPlayerName.value
            mode == GameMode.NEARBY_TWO_PLAYER -> _opponentName.value
            else -> "White"
        }
        val blackName = when {
            mode == GameMode.ONE_PLAYER && side == Side.WHITE -> engineName
            mode == GameMode.NEARBY_TWO_PLAYER && side == Side.BLACK -> _localPlayerName.value
            mode == GameMode.NEARBY_TWO_PLAYER -> _opponentName.value
            else -> "Black"
        }
        return whiteName to blackName
    }

    private fun currentResultTag(): String {
        if (!_isGameOver.value) return "*"
        val msg = _gameOverMessage.value
        return when {
            msg.contains("White wins", ignoreCase = true) -> "1-0"
            msg.contains("Black wins", ignoreCase = true) -> "0-1"
            msg.contains("You win", ignoreCase = true) ->
                if (_playerSide.value == Side.WHITE) "1-0" else "0-1"
            msg.contains("Draw", ignoreCase = true) || msg.contains("Stalemate", ignoreCase = true) -> "1/2-1/2"
            else -> "*"
        }
    }

    fun buildDefaultSaveTitle(): String {
        return when (_gameMode.value) {
            GameMode.ONE_PLAYER -> "vs Stockfish (${_engineElo.value} ELO)"
            GameMode.TWO_PLAYER -> "Pass & Play"
            GameMode.NEARBY_TWO_PLAYER -> "vs ${_opponentName.value}"
        }
    }

    fun createSavedGameSnapshot(customTitle: String? = null): SavedGame {
        val (whiteName, blackName) = getPlayerDisplayNames()
        val initialFen = fens.firstOrNull() ?: lastCustomFen ?: Constants.startStandardFENPosition
        val moveCount = moves.size
        val summary = if (_isGameOver.value && _gameOverMessage.value.isNotBlank()) {
            _gameOverMessage.value
        } else {
            val turnName = if (_board.value.sideToMove == Side.WHITE) "White" else "Black"
            val moveLabel = if (moveCount == 1) "1 move" else "$moveCount moves"
            "$moveLabel • $turnName to move"
        }
        return SavedGame(
            title = customTitle?.trim()?.takeIf { it.isNotEmpty() } ?: buildDefaultSaveTitle(),
            savedAtMs = System.currentTimeMillis(),
            mode = _gameMode.value,
            playerSide = _playerSide.value,
            engineElo = _engineElo.value,
            timeMinutes = lastTimeMinutes,
            whiteTimeMs = timerManager.whiteTimeMs.value,
            blackTimeMs = timerManager.blackTimeMs.value,
            initialFen = initialFen,
            uciMoves = moves.map { NearbyProtocol.toUci(it) },
            resultTag = currentResultTag(),
            statusSummary = summary,
            allowHints = _allowHints.value,
            pieceOrientation = _pieceOrientationIn2P.value,
            whitePlayerName = whiteName,
            blackPlayerName = blackName
        )
    }

    fun exportCurrentGamePgn(eventTitle: String? = null): String {
        val (whiteName, blackName) = getPlayerDisplayNames()
        val initialFen = fens.firstOrNull() ?: lastCustomFen
        return PgnFormatter.buildStandardPgn(
            records = moveRecordList.toList(),
            whiteName = whiteName,
            blackName = blackName,
            resultTag = currentResultTag(),
            eventName = eventTitle?.trim()?.takeIf { it.isNotEmpty() } ?: buildDefaultSaveTitle(),
            initialFen = initialFen
        )
    }

    fun loadSavedGame(savedGame: SavedGame, replayOnly: Boolean) {
        val canResume = !savedGame.isImportedPgn &&
            savedGame.mode != GameMode.NEARBY_TWO_PLAYER &&
            savedGame.resultTag == "*"
        val effectiveReplayOnly = replayOnly || !canResume

        val targetMode = if (savedGame.mode == GameMode.NEARBY_TWO_PLAYER) {
            GameMode.TWO_PLAYER
        } else {
            savedGame.mode
        }
        val customFen = savedGame.initialFen
            .takeIf { it.isNotBlank() && it != Constants.startStandardFENPosition }

        startGame(
            mode = targetMode,
            timeMinutes = savedGame.timeMinutes,
            playerColor = savedGame.playerSide,
            customFen = customFen,
            elo = savedGame.engineElo,
            pieceOrientation = savedGame.pieceOrientation,
            allowHints = savedGame.allowHints
        )

        val currentBoard = _board.value
        for (uci in savedGame.uciMoves) {
            val move = NearbyProtocol.parseUciMove(uci, currentBoard.sideToMove) ?: break
            val legalMoves = runCatching { MoveGenerator.generateLegalMoves(currentBoard) }.getOrDefault(emptyList())
            if (!legalMoves.contains(move)) break
            val boardBefore = currentBoard.clone()
            currentBoard.doMove(move)
            val record = PgnFormatter.formatMove(boardBefore, move, legalMoves, currentBoard)
            moves.add(move)
            moveRecordList.add(record)
            fens.add(currentBoard.fen)
        }

        _board.value = currentBoard.clone()
        _moveHistory.value = moves.toList()
        _moveRecords.value = moveRecordList.toList()
        _currentViewIndex.value = moves.size
        _displayedBoard.value = currentBoard.clone()
        _displayedBoardFen.value = fens.last()
        cachedTargetsFen = null

        timerManager.syncClock(
            whiteTimeMs = savedGame.whiteTimeMs,
            blackTimeMs = savedGame.blackTimeMs,
            isWhiteTurn = currentBoard.sideToMove == Side.WHITE
        )

        checkGameOver(currentBoard)
        if (!_isGameOver.value && savedGame.resultTag != "*") {
            _isGameOver.value = true
            _gameOverMessage.value = savedGame.statusSummary
            timerManager.stop()
        }

        lastLoadedSavedGame = savedGame
        _isReplayMode.value = effectiveReplayOnly
        _canResumeFromReplay.value = effectiveReplayOnly && canResume && !_isGameOver.value
        if (effectiveReplayOnly) {
            _replayWhiteLabel.value = savedGame.whitePlayerName
            _replayBlackLabel.value = savedGame.blackPlayerName
            timerManager.stop()
        }
    }

    fun resumeFromReplay(): Boolean {
        val saved = lastLoadedSavedGame ?: return false
        if (!_canResumeFromReplay.value) return false
        loadSavedGame(saved, replayOnly = false)
        return true
    }

    fun undoMove() {
        if (_gameMode.value == GameMode.NEARBY_TWO_PLAYER || _isReplayMode.value) return
        if (moves.isNotEmpty()) {
            val movesToUndo = if (_gameMode.value == GameMode.ONE_PLAYER && _board.value.sideToMove == _playerSide.value) 2 else 1
            
            repeat(movesToUndo) {
                if (moves.isNotEmpty()) {
                    moves.removeAt(moves.lastIndex)
                    if (moveRecordList.isNotEmpty()) moveRecordList.removeAt(moveRecordList.lastIndex)
                    if (fens.size > 1) fens.removeAt(fens.lastIndex)
                }
            }
            
            val currentBoard = _board.value
            runCatching { currentBoard.loadFromFen(fens.last()) }
            _board.value = currentBoard.clone()
            _moveHistory.value = moves.toList()
            _moveRecords.value = moveRecordList.toList()
            _currentViewIndex.value = moves.size
            _displayedBoard.value = currentBoard.clone()
            _displayedBoardFen.value = fens.last()
            cachedTargetsFen = null
            _hintMove.value = null
            
            timerManager.switchTurn(currentBoard.sideToMove == Side.WHITE)
            _isGameOver.value = false
            _gameOverMessage.value = ""
        }
    }

    fun getLegalTargets(square: Square?): Set<Square> {
        if (square == null) return emptySet()
        val currentFen = _displayedBoardFen.value
        if (cachedTargetsFen != currentFen) {
            val grouped = try {
                MoveGenerator.generateLegalMoves(_displayedBoard.value)
                    .groupBy({ it.from }, { it.to })
                    .mapValues { it.value.toSet() }
            } catch (_: Exception) {
                emptyMap()
            }
            cachedTargetsFen = currentFen
            cachedLegalTargetsBySquare = grouped
        }
        return cachedLegalTargetsBySquare[square] ?: emptySet()
    }

    fun navigateToMove(index: Int) {
        val safeIndex = index.coerceIn(0, moves.size)
        _currentViewIndex.value = safeIndex
        val targetFen = fens[safeIndex]
        val tempBoard = Board()
        runCatching { tempBoard.loadFromFen(targetFen) }
        _displayedBoard.value = tempBoard
        _displayedBoardFen.value = targetFen
        cachedTargetsFen = null
        _hintMove.value = null
    }

    fun getAllFens(): List<String> = fens.toList()

    private fun checkGameOver(board: Board) {
        if (board.isMated) {
            _isGameOver.value = true
            val winner = if (board.sideToMove == Side.WHITE) "Black" else "White"
            _gameOverMessage.value = "Checkmate! $winner wins."
            timerManager.stop()
        } else if (board.isStaleMate) {
            _isGameOver.value = true
            _gameOverMessage.value = "Stalemate! Draw."
            timerManager.stop()
        } else if (board.isDraw) {
            _isGameOver.value = true
            _gameOverMessage.value = "Draw!"
            timerManager.stop()
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerManager.stop()
    }
}

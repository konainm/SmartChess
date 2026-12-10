package com.example.stockfishchess.game

import androidx.compose.runtime.Immutable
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class GameMode {
    ONE_PLAYER, TWO_PLAYER, NEARBY_TWO_PLAYER, ONLINE_TWO_PLAYER;

    val isRemoteMultiplayer: Boolean
        get() = this == NEARBY_TWO_PLAYER || this == ONLINE_TWO_PLAYER
}

enum class BoardPieceOrientation(val label: String, val subtitle: String) {
    FACE_WHITE("Face White", "All face White"),
    FACE_TO_FACE("Face-to-Face", "Opposite"),
    FACE_BLACK("Face Black", "All face Black")
}

@Immutable
data class VariationState(
    val anchorPly: Int,
    val moves: List<Move>,
    val records: List<MoveRecord>,
    val fens: List<String>,
    val cursor: Int
) {
    val currentFen: String get() = fens[cursor]
    val lastMove: Move? get() = if (cursor > 0) moves[cursor - 1] else null
    val lastRecord: MoveRecord? get() = if (cursor > 0) records[cursor - 1] else null
    val canStepBack: Boolean get() = cursor > 0
    val canStepForward: Boolean get() = cursor < moves.size
}

class GameViewModel internal constructor(
    scopeOverride: CoroutineScope?
) : ViewModel() {
    constructor() : this(null)

    private val effectiveScope: CoroutineScope = scopeOverride ?: viewModelScope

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

    private val _queuedPreMove = MutableStateFlow<Move?>(null)
    val queuedPreMove: StateFlow<Move?> = _queuedPreMove.asStateFlow()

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

    val timerManager = TimerManager(effectiveScope)

    private val _isGameOver = MutableStateFlow(false)
    val isGameOver: StateFlow<Boolean> = _isGameOver.asStateFlow()

    private val _isPassAndPlayResigned = MutableStateFlow(false)
    val isPassAndPlayResigned: StateFlow<Boolean> = _isPassAndPlayResigned.asStateFlow()

    private val _gameOverMessage = MutableStateFlow("")
    val gameOverMessage: StateFlow<String> = _gameOverMessage.asStateFlow()

    private val _gameEndStampConsumed = MutableStateFlow(false)
    val gameEndStampConsumed: StateFlow<Boolean> = _gameEndStampConsumed.asStateFlow()

    fun markGameEndStampConsumed() {
        _gameEndStampConsumed.value = true
    }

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

    private val _disconnectAlertReason = MutableStateFlow<String?>(null)
    val disconnectAlertReason: StateFlow<String?> = _disconnectAlertReason.asStateFlow()

    fun dismissDisconnectAlert() {
        _disconnectAlertReason.value = null
    }

    // Saved-game Viewer / Replay mode state
    private val _isReplayMode = MutableStateFlow(false)
    val isReplayMode: StateFlow<Boolean> = _isReplayMode.asStateFlow()

    // Non-destructive "what-if" variation exploration inside Game Review (isReplayMode)
    private var variationAnchorPly: Int = -1
    private val variationMoves = mutableListOf<Move>()
    private val variationRecords = mutableListOf<MoveRecord>()
    private val variationFens = mutableListOf<String>()
    private var variationCursor: Int = 0
    private val _variationState = MutableStateFlow<VariationState?>(null)
    val variationState: StateFlow<VariationState?> = _variationState.asStateFlow()

    private val _canResumeFromReplay = MutableStateFlow(false)
    val canResumeFromReplay: StateFlow<Boolean> = _canResumeFromReplay.asStateFlow()

    private val _isImportedPgnReplay = MutableStateFlow(false)
    val isImportedPgnReplay: StateFlow<Boolean> = _isImportedPgnReplay.asStateFlow()

    private val _isPlayPositionSession = MutableStateFlow(false)
    val isPlayPositionSession: StateFlow<Boolean> = _isPlayPositionSession.asStateFlow()

    private var playPositionReturnPly: Int = 0

    private val _replayWhiteLabel = MutableStateFlow<String?>(null)
    val replayWhiteLabel: StateFlow<String?> = _replayWhiteLabel.asStateFlow()

    private val _replayBlackLabel = MutableStateFlow<String?>(null)
    val replayBlackLabel: StateFlow<String?> = _replayBlackLabel.asStateFlow()

    private var lastLoadedSavedGame: SavedGame? = null

    init {
        effectiveScope.launch {
            timerManager.isGameOver.collect { timeout ->
                if (timeout) {
                    _isGameOver.value = true
                    _hintMove.value = null
                    _queuedPreMove.value = null
                    val winner = if (_board.value.sideToMove == Side.WHITE) "Black" else "White"
                    _gameOverMessage.value = "Time Out! $winner Wins."
                }
            }
        }
    }

    private var lastTimeMinutes: Int = 0
    private var lastTimeIncrementSeconds: Int = 0
    private var lastCustomFen: String? = null

    fun getLastTimeMinutes(): Int = lastTimeMinutes

    fun getLastTimeIncrementSeconds(): Int = lastTimeIncrementSeconds

    fun startGame(
        mode: GameMode,
        timeMinutes: Int,
        timeIncrementSeconds: Int = 0,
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
        _engineElo.value = EngineStrength.clampElo(elo)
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
        _disconnectAlertReason.value = null
        _isReplayMode.value = false
        clearVariationInternal()
        _canResumeFromReplay.value = false
        _isImportedPgnReplay.value = false
        _isPlayPositionSession.value = false
        playPositionReturnPly = 0
        _replayWhiteLabel.value = null
        _replayBlackLabel.value = null
        lastLoadedSavedGame = null

        val safeTimeMinutes = timeMinutes.coerceIn(0, 180)
        val safeIncrementSeconds = if (safeTimeMinutes > 0) {
            timeIncrementSeconds.coerceIn(0, TimeControls.MAX_INCREMENT_SECONDS)
        } else {
            0
        }
        lastTimeMinutes = safeTimeMinutes
        lastTimeIncrementSeconds = safeIncrementSeconds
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
        _isPassAndPlayResigned.value = false
        _gameOverMessage.value = ""
        _gameEndStampConsumed.value = false
        _hintMove.value = null
        _queuedPreMove.value = null

        timerManager.start(safeTimeMinutes, safeIncrementSeconds)
        timerManager.switchTurn(newBoard.sideToMove == Side.WHITE)
    }

    fun resetGame() {
        val saved = lastLoadedSavedGame
        if (_isPlayPositionSession.value && saved != null) {
            val mode = _gameMode.value
            val color = _playerSide.value
            val elo = _engineElo.value
            val returnPly = playPositionReturnPly
            loadSavedGame(saved, replayOnly = true)
            navigateToMove(returnPly)
            playFromCurrentReplayPosition(mode = mode, playerColor = color, elo = elo)
            return
        }
        startGame(
            mode = _gameMode.value,
            timeMinutes = lastTimeMinutes,
            timeIncrementSeconds = lastTimeIncrementSeconds,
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
        timeIncrementSeconds: Int = lastTimeIncrementSeconds,
        allowHints: Boolean = _allowHints.value
    ) {
        val activeRemoteMode = if (_gameMode.value == GameMode.ONLINE_TWO_PLAYER) {
            GameMode.ONLINE_TWO_PLAYER
        } else {
            GameMode.NEARBY_TWO_PLAYER
        }
        startGame(
            mode = activeRemoteMode,
            timeMinutes = timeMinutes,
            timeIncrementSeconds = timeIncrementSeconds,
            playerColor = newPlayerColor,
            allowHints = allowHints,
            localPlayerName = _localPlayerName.value,
            opponentName = _opponentName.value
        )
    }

    fun setHintMove(move: Move?) {
        _hintMove.value = move
    }

    fun setPreMove(move: Move?): Boolean {
        if (move == null) {
            _queuedPreMove.value = null
            return true
        }
        val mode = _gameMode.value
        if (!PreMoveHelper.isModeEligible(mode)) return false
        if (_isReplayMode.value || _isGameOver.value) return false
        if (mode.isRemoteMultiplayer && _peerDisconnected.value) return false
        if (_currentViewIndex.value != moves.size) return false
        if (_board.value.sideToMove == _playerSide.value) return false
        _queuedPreMove.value = move
        return true
    }

    fun clearPreMove() {
        _queuedPreMove.value = null
    }

    /**
     * Consumes the currently queued pre-move (if any) and executes it immediately if it is
     * legal in the current board position. If the opponent's move made it illegal (e.g., check,
     * piece captured, path blocked), the pre-move is silently cancelled and `null` is returned.
     */
    fun tryExecuteQueuedPreMove(): Move? {
        val pending = _queuedPreMove.value ?: return null
        _queuedPreMove.value = null

        val mode = _gameMode.value
        if (!PreMoveHelper.isModeEligible(mode)) return null
        if (_isReplayMode.value || _isGameOver.value) return null
        if (mode.isRemoteMultiplayer && _peerDisconnected.value) return null

        val matched = PreMoveHelper.resolveLegalPreMove(_board.value, pending, _playerSide.value)
            ?: return null

        return if (makeMove(matched)) matched else null
    }

    /**
     * Swaps sides with Stockfish at the exact currently viewed position in 1P mode.
     * Returns the player's new side, or `null` if swapping is not applicable.
     */
    fun swapSidesWithEngine(): Side? {
        if (_gameMode.value != GameMode.ONE_PLAYER || _isReplayMode.value || _isGameOver.value) {
            return null
        }
        if (_currentViewIndex.value < moves.size) {
            navigateToMove(moves.size)
        }
        val newSide = _playerSide.value.flip()
        _playerSide.value = newSide
        _hintMove.value = null
        _queuedPreMove.value = null
        return newSide
    }

    fun makeMove(move: Move): Boolean {
        if (_isGameOver.value || _isReplayMode.value) return false
        if (_currentViewIndex.value != moves.size) return false

        val currentBoard = _board.value.clone()

        if (_gameMode.value.isRemoteMultiplayer) {
            if (_peerDisconnected.value) return false
            if (currentBoard.sideToMove != _playerSide.value) return false
        } else if (_gameMode.value == GameMode.ONE_PLAYER) {
            if (currentBoard.sideToMove != _playerSide.value) return false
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
            if (boardBefore.sideToMove == _playerSide.value) {
                _queuedPreMove.value = null
            }
            _pendingDrawOfferFromOpponent.value = false
            _drawOfferSent.value = false

            timerManager.onMoveCompleted(boardBefore.sideToMove)

            checkGameOver(currentBoard)
            return true
        }
        return false
    }

    fun applyEngineMove(move: Move): Boolean {
        if (_gameMode.value != GameMode.ONE_PLAYER || _isGameOver.value || _isReplayMode.value) return false

        val currentBoard = _board.value.clone()
        if (currentBoard.sideToMove == _playerSide.value) return false

        val legalMoves = try {
            MoveGenerator.generateLegalMoves(currentBoard)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) android.util.Log.e("GameViewModel", "Error generating legal moves for engine move", e)
            emptyList()
        }
        if (!legalMoves.contains(move)) return false

        val wasViewingLatest = _currentViewIndex.value == moves.size
        val boardBefore = currentBoard.clone()
        currentBoard.doMove(move)
        val record = PgnFormatter.formatMove(boardBefore, move, legalMoves, currentBoard)
        moves.add(move)
        moveRecordList.add(record)
        fens.add(currentBoard.fen)

        _board.value = currentBoard.clone()
        _moveHistory.value = moves.toList()
        _moveRecords.value = moveRecordList.toList()
        if (wasViewingLatest) {
            _currentViewIndex.value = moves.size
            _displayedBoard.value = currentBoard.clone()
            _displayedBoardFen.value = fens.last()
            cachedTargetsFen = null
        }
        _hintMove.value = null
        _pendingDrawOfferFromOpponent.value = false
        _drawOfferSent.value = false

        timerManager.onMoveCompleted(boardBefore.sideToMove)

        checkGameOver(currentBoard)
        return true
    }

    fun applyRemoteMove(
        uci: String,
        expectedMoveNumber: Int,
        whiteTimeMs: Long,
        blackTimeMs: Long
    ): Boolean {
        if (!_gameMode.value.isRemoteMultiplayer || _isGameOver.value) return false
        if (expectedMoveNumber != moves.size + 1) return false

        val currentBoard = _board.value.clone()
        if (currentBoard.sideToMove == _playerSide.value) return false

        val move = NearbyProtocol.parseUciMove(uci, currentBoard.sideToMove) ?: return false
        val legalMoves = try {
            MoveGenerator.generateLegalMoves(currentBoard)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) android.util.Log.e("GameViewModel", "Error generating legal moves for remote move", e)
            emptyList()
        }
        if (!legalMoves.contains(move)) return false

        val wasViewingLatest = _currentViewIndex.value == moves.size
        val boardBefore = currentBoard.clone()
        currentBoard.doMove(move)
        val record = PgnFormatter.formatMove(boardBefore, move, legalMoves, currentBoard)
        moves.add(move)
        moveRecordList.add(record)
        fens.add(currentBoard.fen)

        _board.value = currentBoard.clone()
        _moveHistory.value = moves.toList()
        _moveRecords.value = moveRecordList.toList()
        if (wasViewingLatest) {
            _currentViewIndex.value = moves.size
            _displayedBoard.value = currentBoard.clone()
            _displayedBoardFen.value = fens.last()
            cachedTargetsFen = null
        }
        _hintMove.value = null
        _pendingDrawOfferFromOpponent.value = false
        _drawOfferSent.value = false

        // Keep local player's clock authoritative and prevent opponent from inflating their own clock
        val currentWhite = timerManager.whiteTimeMs.value
        val currentBlack = timerManager.blackTimeMs.value
        val incrementBudgetMs = lastTimeIncrementSeconds.toLong() * 1000L + 2_000L
        val localIsWhite = _playerSide.value == Side.WHITE
        val safeWhiteTime = if (localIsWhite) currentWhite else whiteTimeMs.coerceIn(0L, currentWhite + incrementBudgetMs)
        val safeBlackTime = if (!localIsWhite) currentBlack else blackTimeMs.coerceIn(0L, currentBlack + incrementBudgetMs)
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
        _queuedPreMove.value = null
        _gameOverMessage.value = "You resigned. $winner wins."
        _pendingDrawOfferFromOpponent.value = false
        _drawOfferSent.value = false
        timerManager.stop()
    }

    fun resignPassAndPlayGame() {
        val mode = _gameMode.value
        if ((mode != GameMode.TWO_PLAYER && mode != GameMode.ONE_PLAYER) || _isReplayMode.value || _isGameOver.value) {
            return
        }
        val message = if (mode == GameMode.ONE_PLAYER) {
            val winner = if (_playerSide.value == Side.WHITE) "Black" else "White"
            "You resigned. $winner wins."
        } else {
            val resigningSide = if (_board.value.sideToMove == Side.WHITE) "White" else "Black"
            val winner = if (_board.value.sideToMove == Side.WHITE) "Black" else "White"
            "$resigningSide resigned. $winner wins."
        }
        _isGameOver.value = true
        _isPassAndPlayResigned.value = true
        _gameOverMessage.value = message
        _hintMove.value = null
        _queuedPreMove.value = null
        timerManager.stop()
    }

    fun resumePassAndPlayGame() {
        val mode = _gameMode.value
        if (!_isPassAndPlayResigned.value || (mode != GameMode.TWO_PLAYER && mode != GameMode.ONE_PLAYER)) return
        _isPassAndPlayResigned.value = false
        _isGameOver.value = false
        _gameOverMessage.value = ""
        _gameEndStampConsumed.value = false
        if (_currentViewIndex.value != moves.size) {
            navigateToMove(moves.size)
        }
        timerManager.resume(isWhiteTurn = _board.value.sideToMove == Side.WHITE)
    }

    fun onOpponentResigned() {
        if (_isGameOver.value) return
        _isGameOver.value = true
        _queuedPreMove.value = null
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
        _queuedPreMove.value = null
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
        val alreadyDisconnected = _peerDisconnected.value
        _peerDisconnected.value = true
        _queuedPreMove.value = null
        _pendingDrawOfferFromOpponent.value = false
        _drawOfferSent.value = false
        _pendingRematchFromOpponent.value = false
        _rematchRequested.value = false
        timerManager.stop()
        if (!_isGameOver.value) {
            _isGameOver.value = true
            _gameOverMessage.value = reason
        }
        if (!alreadyDisconnected) {
            _disconnectAlertReason.value = reason
        }
    }

    fun clearNearbyNotice() {
        _nearbyNotice.value = null
    }

    private fun getPlayerDisplayNames(): Pair<String, String> {
        val mode = _gameMode.value
        val side = _playerSide.value
        val engineName = "Stockfish 19 (${EngineStrength.formatCompactLabel(_engineElo.value)})"
        val whiteName = when {
            mode == GameMode.ONE_PLAYER && side == Side.BLACK -> engineName
            mode.isRemoteMultiplayer && side == Side.WHITE -> _localPlayerName.value
            mode.isRemoteMultiplayer -> _opponentName.value
            else -> "White"
        }
        val blackName = when {
            mode == GameMode.ONE_PLAYER && side == Side.WHITE -> engineName
            mode.isRemoteMultiplayer && side == Side.BLACK -> _localPlayerName.value
            mode.isRemoteMultiplayer -> _opponentName.value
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
            GameMode.ONE_PLAYER -> "vs Stockfish (${EngineStrength.formatCompactLabel(_engineElo.value)})"
            GameMode.TWO_PLAYER -> "Pass & Play"
            GameMode.NEARBY_TWO_PLAYER, GameMode.ONLINE_TWO_PLAYER -> "vs ${_opponentName.value}"
        }
    }

    fun createSavedGameSnapshot(customTitle: String? = null): SavedGame {
        val (whiteName, blackName) = getPlayerDisplayNames()
        val initialFen = fens.firstOrNull() ?: lastCustomFen ?: Constants.startStandardFENPosition
        val summary = if (_isGameOver.value && _gameOverMessage.value.isNotBlank()) {
            _gameOverMessage.value
        } else {
            val turnName = if (_board.value.sideToMove == Side.WHITE) "White" else "Black"
            val moveLabel = PgnFormatter.formatMoveCount(moves.size, initialFen)
            "$moveLabel • $turnName to move"
        }
        return SavedGame(
            title = customTitle?.trim()?.takeIf { it.isNotEmpty() } ?: buildDefaultSaveTitle(),
            savedAtMs = System.currentTimeMillis(),
            mode = _gameMode.value,
            playerSide = _playerSide.value,
            engineElo = _engineElo.value,
            timeMinutes = lastTimeMinutes,
            timeIncrementSeconds = lastTimeIncrementSeconds,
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

    fun getLastLoadedSavedGame(): SavedGame? = lastLoadedSavedGame

    fun clearLastLoadedSavedGameAnalysis(gameId: String) {
        val loaded = lastLoadedSavedGame ?: return
        if (loaded.id == gameId) {
            lastLoadedSavedGame = loaded.copy(analysisData = null)
        }
    }

    /**
     * Builds an immutable [GameAnalysisRequest] for the current game (either a finished live game
     * or a saved/imported game in Game Viewer). Only attaches [GameAnalysisRequest.savedGameId]
     * when analyzing a game that is actually saved on the device.
     */
    fun buildAnalysisRequest(persistedSavedGameId: String? = null): GameAnalysisRequest {
        val loaded = lastLoadedSavedGame
        val initialFen = fens.firstOrNull() ?: lastCustomFen ?: Constants.startStandardFENPosition
        val uciMoves = moves.map { NearbyProtocol.toUci(it) }

        val (whiteName, blackName) = when {
            _isReplayMode.value && loaded != null -> loaded.whitePlayerName to loaded.blackPlayerName
            _gameMode.value == GameMode.ONE_PLAYER -> {
                if (_playerSide.value == Side.WHITE) {
                    "You (White)" to "Engine (Black)"
                } else {
                    "Engine (White)" to "You (Black)"
                }
            }
            _gameMode.value.isRemoteMultiplayer -> {
                if (_playerSide.value == Side.WHITE) {
                    "${_localPlayerName.value} (White)" to "${_opponentName.value} (Black)"
                } else {
                    "${_opponentName.value} (White)" to "${_localPlayerName.value} (Black)"
                }
            }
            else -> "Player 1 (White)" to "Player 2 (Black)"
        }

        val isEngineGame = when {
            _isReplayMode.value && loaded != null -> loaded.mode == GameMode.ONE_PLAYER && !loaded.isImportedPgn
            else -> _gameMode.value == GameMode.ONE_PLAYER
        }
        val engineSide = if (isEngineGame) {
            val humanSide = if (_isReplayMode.value && loaded != null) loaded.playerSide else _playerSide.value
            humanSide.flip()
        } else {
            null
        }
        val engineElo = if (_isReplayMode.value && loaded != null) loaded.engineElo else _engineElo.value

        return GameAnalysisRequest(
            savedGameId = persistedSavedGameId,
            title = if (_isReplayMode.value && loaded != null) loaded.title else buildDefaultSaveTitle(),
            whiteName = whiteName,
            blackName = blackName,
            initialFen = initialFen,
            uciMoves = uciMoves,
            resultTag = if (_isReplayMode.value && loaded != null) loaded.resultTag else currentResultTag(),
            statusSummary = if (_isGameOver.value && _gameOverMessage.value.isNotBlank()) {
                _gameOverMessage.value
            } else if (_isReplayMode.value && loaded != null) {
                loaded.statusSummary
            } else {
                PgnFormatter.formatMoveCount(uciMoves.size, initialFen)
            },
            isEngineGame = isEngineGame,
            engineSide = engineSide,
            engineElo = engineElo
        )
    }

    /**
     * Opens the analyzed game inside the Game Viewer (replay mode) without writing anything to disk,
     * positioning the viewer at [targetPly] (default `0`).
     */
    fun enterReplayViewerFromAnalysis(result: GameAnalysisResult, targetPly: Int = 0) {
        val loaded = lastLoadedSavedGame
        if (_isReplayMode.value && loaded != null &&
            (result.request.savedGameId == null || loaded.id == result.request.savedGameId)
        ) {
            navigateToMove(targetPly.coerceIn(0, moves.size))
            return
        }

        val transientGame = SavedGame(
            id = result.request.savedGameId ?: "transient-analysis",
            title = result.request.title,
            savedAtMs = System.currentTimeMillis(),
            mode = if (result.request.isEngineGame) GameMode.ONE_PLAYER else GameMode.TWO_PLAYER,
            playerSide = result.request.engineSide?.flip() ?: Side.WHITE,
            engineElo = result.request.engineElo,
            timeMinutes = lastTimeMinutes,
            timeIncrementSeconds = lastTimeIncrementSeconds,
            whiteTimeMs = timerManager.whiteTimeMs.value,
            blackTimeMs = timerManager.blackTimeMs.value,
            initialFen = result.request.initialFen,
            uciMoves = result.request.uciMoves,
            resultTag = result.request.resultTag.takeIf { it != "*" } ?: "1/2-1/2",
            statusSummary = result.request.statusSummary,
            allowHints = _allowHints.value,
            pieceOrientation = _pieceOrientationIn2P.value,
            whitePlayerName = result.request.whiteName,
            blackPlayerName = result.request.blackName,
            isImportedPgn = false
        )
        loadSavedGame(transientGame, replayOnly = true, allowResume = false)
        navigateToMove(targetPly.coerceIn(0, moves.size))
    }

    fun loadSavedGame(savedGame: SavedGame, replayOnly: Boolean, allowResume: Boolean = true) {
        val canResume = allowResume &&
            !savedGame.isImportedPgn &&
            !savedGame.mode.isRemoteMultiplayer &&
            savedGame.resultTag == "*"
        val effectiveReplayOnly = replayOnly || !canResume

        val targetMode = if (savedGame.mode.isRemoteMultiplayer) {
            GameMode.TWO_PLAYER
        } else {
            savedGame.mode
        }
        val customFen = savedGame.initialFen
            .takeIf { it.isNotBlank() && it != Constants.startStandardFENPosition }

        startGame(
            mode = targetMode,
            timeMinutes = savedGame.timeMinutes,
            timeIncrementSeconds = savedGame.timeIncrementSeconds,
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
        _isImportedPgnReplay.value = effectiveReplayOnly && savedGame.isImportedPgn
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

    /**
     * Starts an active 1P vs Engine or 2P Pass & Play match directly from the currently viewed
     * ply in Game Viewer without altering the saved/imported PGN record.
     */
    fun playFromCurrentReplayPosition(
        mode: GameMode,
        playerColor: Side = Side.WHITE,
        elo: Int = 3650
    ): Boolean {
        if (!_isReplayMode.value) return false
        val activeVariation = _variationState.value
        val safeViewIdx = _currentViewIndex.value.coerceIn(0, moves.size)
        val anchorPly = activeVariation?.anchorPly?.coerceIn(0, moves.size) ?: safeViewIdx
        val targetFen = activeVariation?.currentFen ?: fens.getOrNull(safeViewIdx) ?: return false
        val targetBoard = Board().apply { runCatching { loadFromFen(targetFen) } }
        if (targetBoard.isMated || targetBoard.isStaleMate || targetBoard.isDraw) return false

        if (anchorPly < moves.size) {
            moves.subList(anchorPly, moves.size).clear()
            moveRecordList.subList(anchorPly, moveRecordList.size).clear()
            fens.subList(anchorPly + 1, fens.size).clear()
        }
        if (activeVariation != null && activeVariation.cursor > 0) {
            val varCount = activeVariation.cursor.coerceAtMost(activeVariation.moves.size)
            for (i in 0 until varCount) {
                moves.add(activeVariation.moves[i])
                moveRecordList.add(activeVariation.records[i])
                fens.add(activeVariation.fens[i + 1])
            }
        }
        clearVariationInternal()

        val effectiveMode = if (mode == GameMode.ONE_PLAYER) GameMode.ONE_PLAYER else GameMode.TWO_PLAYER
        _gameMode.value = effectiveMode
        _playerSide.value = playerColor
        _engineElo.value = EngineStrength.clampElo(elo)
        _allowHints.value = true
        _engineMaxThinkTimeMs.value = null
        _pieceOrientationIn2P.value = BoardPieceOrientation.FACE_WHITE

        _board.value = targetBoard
        _moveHistory.value = moves.toList()
        _moveRecords.value = moveRecordList.toList()
        _currentViewIndex.value = moves.size
        _displayedBoard.value = targetBoard.clone()
        _displayedBoardFen.value = targetFen
        cachedTargetsFen = null

        _isGameOver.value = false
        _isPassAndPlayResigned.value = false
        _gameOverMessage.value = ""
        _gameEndStampConsumed.value = false
        val importedSource = lastLoadedSavedGame?.takeIf { it.isImportedPgn }
        _hintMove.value = null
        _queuedPreMove.value = null
        _isReplayMode.value = false
        _canResumeFromReplay.value = false
        _isImportedPgnReplay.value = false
        _isPlayPositionSession.value = true
        playPositionReturnPly = anchorPly
        _replayWhiteLabel.value = importedSource?.whitePlayerName
        _replayBlackLabel.value = importedSource?.blackPlayerName

        lastTimeMinutes = 0
        lastTimeIncrementSeconds = 0
        timerManager.start(0)
        timerManager.stop()
        return true
    }

    /**
     * Exits an active Play Position analysis session and restores the original Game Viewer
     * at the ply the user branched from.
     */
    fun returnToReplayViewer(): Boolean {
        val saved = lastLoadedSavedGame ?: return false
        if (!_isPlayPositionSession.value) return false
        val returnPly = playPositionReturnPly
        loadSavedGame(saved, replayOnly = true)
        navigateToMove(returnPly)
        return true
    }

    fun undoMove() {
        if (_gameMode.value.isRemoteMultiplayer || _isReplayMode.value) return
        if (moves.isNotEmpty()) {
            val isOnePlayer = _gameMode.value == GameMode.ONE_PLAYER
            val isPlayersTurn = _board.value.sideToMove == _playerSide.value
            // Do not allow undoing when only the engine's opening move is on the board
            if (isOnePlayer && isPlayersTurn && moves.size == 1) return

            val movesToUndo = if (isOnePlayer && isPlayersTurn) 2 else 1
            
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
            _queuedPreMove.value = null
            
            timerManager.switchTurn(currentBoard.sideToMove == Side.WHITE)
            _isGameOver.value = false
            _gameOverMessage.value = ""
            _gameEndStampConsumed.value = false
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
        clearVariationInternal()
        val safeIndex = index.coerceIn(0, moves.size)
        _currentViewIndex.value = safeIndex
        val targetFen = fens[safeIndex]
        val tempBoard = Board()
        runCatching { tempBoard.loadFromFen(targetFen) }
        _displayedBoard.value = tempBoard
        _displayedBoardFen.value = targetFen
        cachedTargetsFen = null
        _hintMove.value = null
        if (safeIndex < moves.size) {
            _queuedPreMove.value = null
        }
    }

    private fun clearVariationInternal() {
        variationAnchorPly = -1
        variationMoves.clear()
        variationRecords.clear()
        variationFens.clear()
        variationCursor = 0
        _variationState.value = null
    }

    private fun publishVariationState() {
        if (variationAnchorPly < 0 || variationCursor <= 0 || variationMoves.isEmpty()) {
            _variationState.value = null
            return
        }
        val state = VariationState(
            anchorPly = variationAnchorPly,
            moves = variationMoves.toList(),
            records = variationRecords.toList(),
            fens = variationFens.toList(),
            cursor = variationCursor
        )
        _variationState.value = state
        val tempBoard = Board()
        runCatching { tempBoard.loadFromFen(state.currentFen) }
        _displayedBoard.value = tempBoard
        _displayedBoardFen.value = state.currentFen
        cachedTargetsFen = null
        _hintMove.value = null
    }

    /**
     * Plays a legal exploratory ("what-if") move on the Game Review board without mutating
     * the saved main-line game. If the user is on the main line and plays the exact move that
     * was played in the game, advances along the main line instead of creating a duplicate branch.
     *
     * Returns the resulting [MoveRecord] (for sound/haptic feedback), or `null` if illegal.
     */
    fun playVariationMove(move: Move): MoveRecord? {
        if (!_isReplayMode.value) return null
        val currentBoard = _displayedBoard.value
        val legalMoves = runCatching { MoveGenerator.generateLegalMoves(currentBoard) }.getOrDefault(emptyList())
        if (move !in legalMoves) return null

        // Matching the actual next move on the main line simply steps along the main line.
        if (variationAnchorPly < 0) {
            val idx = _currentViewIndex.value
            if (idx < moves.size && moves[idx] == move) {
                navigateToMove(idx + 1)
                return moveRecordList.getOrNull(idx)
            }
            variationAnchorPly = idx.coerceIn(0, moves.size)
            variationFens.clear()
            variationFens.add(fens[variationAnchorPly])
            variationMoves.clear()
            variationRecords.clear()
            variationCursor = 0
        } else if (variationCursor < variationMoves.size) {
            if (variationMoves[variationCursor] == move) {
                variationCursor++
                publishVariationState()
                return variationRecords[variationCursor - 1]
            }
            variationMoves.subList(variationCursor, variationMoves.size).clear()
            variationRecords.subList(variationCursor, variationRecords.size).clear()
            variationFens.subList(variationCursor + 1, variationFens.size).clear()
        }

        val boardBefore = currentBoard.clone()
        val boardAfter = currentBoard.clone()
        if (!runCatching { boardAfter.doMove(move) }.getOrDefault(false)) return null
        val record = PgnFormatter.formatMove(boardBefore, move, legalMoves, boardAfter)

        variationMoves.add(move)
        variationRecords.add(record)
        variationFens.add(boardAfter.fen)
        variationCursor = variationMoves.size
        publishVariationState()
        return record
    }

    fun playVariationUciMove(uci: String): MoveRecord? {
        if (!_isReplayMode.value) return null
        val move = NearbyProtocol.parseUciMove(uci, _displayedBoard.value.sideToMove) ?: return null
        return playVariationMove(move)
    }

    fun navigateVariationTo(targetCursor: Int) {
        if (variationAnchorPly < 0) return
        if (targetCursor <= 0) {
            exitVariation()
            return
        }
        variationCursor = targetCursor.coerceIn(1, variationMoves.size)
        publishVariationState()
    }

    fun exitVariation() {
        if (variationAnchorPly < 0) return
        val anchor = variationAnchorPly.coerceIn(0, moves.size)
        clearVariationInternal()
        navigateToMove(anchor)
    }

    /**
     * Returns `(startFen, uciMoves)` leading up to the currently displayed board position,
     * including any active Game Review variation moves so Stockfish has full repetition context.
     */
    fun getDisplayedPositionHistory(): Pair<String, List<String>> {
        val startFen = fens.firstOrNull() ?: Constants.startStandardFENPosition
        val activeVar = _variationState.value
        if (activeVar != null) {
            val mainPrefix = moves.take(activeVar.anchorPly.coerceIn(0, moves.size))
                .map { NearbyProtocol.toUci(it) }
            val varPrefix = activeVar.moves.take(activeVar.cursor)
                .map { NearbyProtocol.toUci(it) }
            return startFen to (mainPrefix + varPrefix)
        }
        val safeIdx = _currentViewIndex.value.coerceIn(0, moves.size)
        return startFen to moves.take(safeIdx).map { NearbyProtocol.toUci(it) }
    }

    fun getAllFens(): List<String> = fens.toList()

    private fun checkGameOver(board: Board) {
        if (board.isMated) {
            _isGameOver.value = true
            _queuedPreMove.value = null
            val winner = if (board.sideToMove == Side.WHITE) "Black" else "White"
            _gameOverMessage.value = "Checkmate! $winner wins."
            timerManager.stop()
        } else if (board.isStaleMate) {
            _isGameOver.value = true
            _queuedPreMove.value = null
            _gameOverMessage.value = "Stalemate! Draw."
            timerManager.stop()
        } else if (board.isDraw) {
            _isGameOver.value = true
            _queuedPreMove.value = null
            _gameOverMessage.value = when {
                board.isInsufficientMaterial -> "Draw! Insufficient material."
                board.isRepetition -> "Draw! Threefold repetition."
                board.halfMoveCounter >= 100 -> "Draw! 50-move rule."
                else -> "Draw!"
            }
            timerManager.stop()
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerManager.stop()
    }
}

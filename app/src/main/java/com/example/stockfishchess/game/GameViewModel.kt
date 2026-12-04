package com.example.stockfishchess.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class GameMode {
    ONE_PLAYER, TWO_PLAYER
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

    private val _moveHistory = MutableStateFlow<List<Move>>(emptyList())
    val moveHistory: StateFlow<List<Move>> = _moveHistory.asStateFlow()

    private val _currentViewIndex = MutableStateFlow(0)
    val currentViewIndex: StateFlow<Int> = _currentViewIndex.asStateFlow()

    private val _displayedBoard = MutableStateFlow(Board())
    val displayedBoard: StateFlow<Board> = _displayedBoard.asStateFlow()

    val timerManager = TimerManager(viewModelScope)

    private val _isGameOver = MutableStateFlow(false)
    val isGameOver: StateFlow<Boolean> = _isGameOver.asStateFlow()

    private val _gameOverMessage = MutableStateFlow("")
    val gameOverMessage: StateFlow<String> = _gameOverMessage.asStateFlow()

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

    fun startGame(
        mode: GameMode,
        timeMinutes: Int,
        playerColor: Side = Side.WHITE,
        customFen: String? = null,
        elo: Int = 3650,
        pieceOrientation: BoardPieceOrientation = BoardPieceOrientation.FACE_WHITE,
        allowHints: Boolean = true,
        engineMaxThinkTimeSeconds: Int? = null
    ) {
        _gameMode.value = mode
        _playerSide.value = playerColor
        _engineElo.value = elo
        _allowHints.value = allowHints
        _engineMaxThinkTimeMs.value = engineMaxThinkTimeSeconds?.let { it * 1000L }
        _pieceOrientationIn2P.value = if (mode == GameMode.TWO_PLAYER) {
            pieceOrientation
        } else {
            BoardPieceOrientation.FACE_WHITE
        }
        lastTimeMinutes = timeMinutes
        lastCustomFen = customFen

        val newBoard = Board()
        if (customFen != null) {
            newBoard.loadFromFen(customFen)
        }
        _board.value = newBoard

        fens.clear()
        moves.clear()
        fens.add(newBoard.fen)
        _moveHistory.value = emptyList()
        _currentViewIndex.value = 0
        _displayedBoard.value = newBoard.clone()

        _isGameOver.value = false
        _gameOverMessage.value = ""
        _hintMove.value = null

        timerManager.start(timeMinutes)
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
            engineMaxThinkTimeSeconds = _engineMaxThinkTimeMs.value?.let { (it / 1000L).toInt() }
        )
    }

    fun setHintMove(move: Move?) {
        _hintMove.value = move
    }

    fun makeMove(move: Move): Boolean {
        if (_isGameOver.value) return false

        val currentBoard = _board.value
        
        // If we are viewing a past move and make a new move, truncate history
        if (_currentViewIndex.value < moves.size) {
            moves.subList(_currentViewIndex.value, moves.size).clear()
            fens.subList(_currentViewIndex.value + 1, fens.size).clear()
            currentBoard.loadFromFen(fens.last())
        }

        val legalMoves = try {
            MoveGenerator.generateLegalMoves(currentBoard)
        } catch (e: Exception) {
            android.util.Log.e("GameViewModel", "Error generating legal moves", e)
            emptyList()
        }
        val isLegal = legalMoves.contains(move)
        android.util.Log.d("GameViewModel", "Attempting move: $move, isLegal: $isLegal")

        if (isLegal) {
            currentBoard.doMove(move)
            moves.add(move)
            fens.add(currentBoard.fen)
            
            _board.value = currentBoard.clone()
            _moveHistory.value = moves.toList()
            _currentViewIndex.value = moves.size
            _displayedBoard.value = currentBoard.clone()
            _hintMove.value = null

            timerManager.switchTurn(currentBoard.sideToMove == Side.WHITE)

            checkGameOver(currentBoard)
            return true
        }
        return false
    }

    fun undoMove() {
        if (moves.isNotEmpty()) {
            val movesToUndo = if (_gameMode.value == GameMode.ONE_PLAYER && _board.value.sideToMove == _playerSide.value) 2 else 1
            
            for (i in 0 until movesToUndo) {
                if (moves.isNotEmpty()) {
                    moves.removeLast()
                    fens.removeLast()
                }
            }
            
            val currentBoard = _board.value
            currentBoard.loadFromFen(fens.last())
            _board.value = currentBoard.clone()
            _moveHistory.value = moves.toList()
            _currentViewIndex.value = moves.size
            _displayedBoard.value = currentBoard.clone()
            _hintMove.value = null
            
            timerManager.switchTurn(currentBoard.sideToMove == Side.WHITE)
            _isGameOver.value = false
            _gameOverMessage.value = ""
        }
    }

    fun getLegalTargets(square: Square?): Set<Square> {
        if (square == null) return emptySet()
        return try {
            MoveGenerator.generateLegalMoves(_displayedBoard.value)
                .filter { it.from == square }
                .map { it.to }
                .toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun navigateToMove(index: Int) {
        val safeIndex = index.coerceIn(0, moves.size)
        _currentViewIndex.value = safeIndex
        val tempBoard = Board()
        tempBoard.loadFromFen(fens[safeIndex])
        _displayedBoard.value = tempBoard
        _hintMove.value = null
    }

    private fun checkGameOver(board: Board) {
        if (board.isMated) {
            _isGameOver.value = true
            val winner = if (board.sideToMove == Side.WHITE) "Black" else "White"
            _gameOverMessage.value = "Checkmate! $winner wins."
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

package com.example.stockfishchess.game

import com.github.bhlangonijr.chesslib.Side
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class TimerManager(private val scope: CoroutineScope) {
    private val _whiteTimeMs = MutableStateFlow(0L)
    val whiteTimeMs: StateFlow<Long> = _whiteTimeMs.asStateFlow()

    private val _blackTimeMs = MutableStateFlow(0L)
    val blackTimeMs: StateFlow<Long> = _blackTimeMs.asStateFlow()

    private val _isWhiteTurn = MutableStateFlow(true)

    private val _isGameOver = MutableStateFlow(false)
    val isGameOver: StateFlow<Boolean> = _isGameOver.asStateFlow()

    private val _isUnlimited = MutableStateFlow(false)
    val isUnlimited: StateFlow<Boolean> = _isUnlimited.asStateFlow()

    private var timerJob: Job? = null
    private var turnStartMs: Long = 0L
    private var incrementMs: Long = 0L

    val incrementSeconds: Int
        get() = (incrementMs / 1000L).toInt()

    fun start(timeMinutes: Int, incrementSeconds: Int = 0) {
        timerJob?.cancel()
        _isGameOver.value = false
        _isWhiteTurn.value = true
        turnStartMs = System.nanoTime() / 1_000_000L

        if (timeMinutes <= 0) {
            _isUnlimited.value = true
            incrementMs = 0L
            _whiteTimeMs.value = 0L
            _blackTimeMs.value = 0L
            startTimer()
            return
        }
        _isUnlimited.value = false
        incrementMs = incrementSeconds.coerceIn(0, TimeControls.MAX_INCREMENT_SECONDS).toLong() * 1000L
        val timeMs = timeMinutes.toLong().coerceIn(1L, 180L) * 60_000L
        _whiteTimeMs.value = timeMs
        _blackTimeMs.value = timeMs

        startTimer()
    }

    /**
     * Applies per-move increment strictly to [movedSide]'s own clock when they complete a move,
     * never touching the opponent's clock, then switches the active turn to the opponent.
     */
    fun onMoveCompleted(movedSide: Side) {
        if (!_isUnlimited.value && !_isGameOver.value && incrementMs > 0L) {
            if (movedSide == Side.WHITE) {
                _whiteTimeMs.value += incrementMs
            } else {
                _blackTimeMs.value += incrementMs
            }
        }
        switchTurn(isWhiteTurn = movedSide != Side.WHITE)
    }

    fun switchTurn(isWhiteTurn: Boolean) {
        _isWhiteTurn.value = isWhiteTurn
        if (_isUnlimited.value) {
            turnStartMs = System.nanoTime() / 1_000_000L
            if (isWhiteTurn) {
                _whiteTimeMs.value = 0L
            } else {
                _blackTimeMs.value = 0L
            }
        }
    }

    fun syncClock(whiteTimeMs: Long, blackTimeMs: Long, isWhiteTurn: Boolean) {
        if (!_isUnlimited.value) {
            _whiteTimeMs.value = whiteTimeMs.coerceAtLeast(0L)
            _blackTimeMs.value = blackTimeMs.coerceAtLeast(0L)
        }
        switchTurn(isWhiteTurn)
    }

    fun stop() {
        timerJob?.cancel()
    }

    /**
     * Resumes the clock from the exact millisecond it was stopped without resetting either player's time.
     */
    fun resume(isWhiteTurn: Boolean) {
        if (_isGameOver.value) return
        _isWhiteTurn.value = isWhiteTurn
        if (_isUnlimited.value) {
            val savedElapsed = if (isWhiteTurn) _whiteTimeMs.value else _blackTimeMs.value
            turnStartMs = (System.nanoTime() / 1_000_000L) - savedElapsed
        }
        startTimer()
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (!_isGameOver.value) {
                delay(100)
                if (_isUnlimited.value) {
                    val elapsed = (System.nanoTime() / 1_000_000L - turnStartMs).coerceAtLeast(0L)
                    if (_isWhiteTurn.value) {
                        _whiteTimeMs.value = elapsed
                    } else {
                        _blackTimeMs.value = elapsed
                    }
                } else {
                    if (_isWhiteTurn.value) {
                        val newTime = _whiteTimeMs.value - 100
                        if (newTime <= 0) {
                            _whiteTimeMs.value = 0
                            _isGameOver.value = true
                        } else {
                            _whiteTimeMs.value = newTime
                        }
                    } else {
                        val newTime = _blackTimeMs.value - 100
                        if (newTime <= 0) {
                            _blackTimeMs.value = 0
                            _isGameOver.value = true
                        } else {
                            _blackTimeMs.value = newTime
                        }
                    }
                }
            }
        }
    }
}

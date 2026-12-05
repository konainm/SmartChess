package com.example.stockfishchess.game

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

    fun start(timeMinutes: Int) {
        timerJob?.cancel()
        _isGameOver.value = false
        _isWhiteTurn.value = true
        turnStartMs = System.nanoTime() / 1_000_000L

        if (timeMinutes <= 0) {
            _isUnlimited.value = true
            _whiteTimeMs.value = 0L
            _blackTimeMs.value = 0L
            startTimer()
            return
        }
        _isUnlimited.value = false
        val timeMs = timeMinutes.toLong().coerceIn(1L, 180L) * 60_000L
        _whiteTimeMs.value = timeMs
        _blackTimeMs.value = timeMs

        startTimer()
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

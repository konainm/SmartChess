package com.example.stockfishchess.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.example.stockfishchess.R
import java.util.EnumMap
import java.util.concurrent.ConcurrentHashMap

enum class ChessSound {
    GAME_START,
    MOVE,
    CAPTURE,
    CASTLE,
    CHECK,
    CHECKMATE,
    DRAW
}

/**
 * Low-latency Tournament Walnut & Chess Clock earcon player backed by [SoundPool].
 */
class ChessSoundManager(context: Context) {
    private val appContext = context.applicationContext
    private val soundIds = EnumMap<ChessSound, Int>(ChessSound::class.java)
    private val loadedIds = ConcurrentHashMap.newKeySet<Int>()
    @Volatile
    private var pendingSoundId: Int? = null
    @Volatile
    private var released = false

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0 && !released) {
                loadedIds.add(sampleId)
                if (pendingSoundId == sampleId) {
                    pendingSoundId = null
                    runCatching {
                        soundPool.play(sampleId, 0.80f, 0.80f, 1, 0, 1.0f)
                    }
                }
            }
        }
        soundIds[ChessSound.GAME_START] = soundPool.load(appContext, R.raw.sfx_game_start, 1)
        soundIds[ChessSound.MOVE] = soundPool.load(appContext, R.raw.sfx_move, 1)
        soundIds[ChessSound.CAPTURE] = soundPool.load(appContext, R.raw.sfx_capture, 1)
        soundIds[ChessSound.CASTLE] = soundPool.load(appContext, R.raw.sfx_castle, 1)
        soundIds[ChessSound.CHECK] = soundPool.load(appContext, R.raw.sfx_check, 1)
        soundIds[ChessSound.CHECKMATE] = soundPool.load(appContext, R.raw.sfx_checkmate, 1)
        soundIds[ChessSound.DRAW] = soundPool.load(appContext, R.raw.sfx_draw, 1)
    }

    fun play(sound: ChessSound, enabled: Boolean) {
        if (!enabled || released) return
        val id = soundIds[sound] ?: return
        val volume = when (sound) {
            ChessSound.MOVE -> 0.74f
            ChessSound.CAPTURE -> 0.82f
            ChessSound.CASTLE -> 0.78f
            ChessSound.CHECK -> 0.84f
            ChessSound.CHECKMATE -> 0.88f
            ChessSound.DRAW -> 0.78f
            ChessSound.GAME_START -> 0.80f
        }
        if (id in loadedIds) {
            runCatching {
                soundPool.play(id, volume, volume, 1, 0, 1.0f)
            }
        } else {
            pendingSoundId = id
        }
    }

    fun release() {
        if (released) return
        released = true
        pendingSoundId = null
        loadedIds.clear()
        runCatching { soundPool.release() }
    }
}

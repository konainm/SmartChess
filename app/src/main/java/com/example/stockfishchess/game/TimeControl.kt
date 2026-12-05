package com.example.stockfishchess.game

enum class TimeControlCategory(val label: String) {
    BULLET("Bullet"),
    BLITZ("Blitz"),
    RAPID("Rapid")
}

data class TimeControlPreset(
    val minutes: Int,
    val incrementSeconds: Int,
    val label: String,
    val category: TimeControlCategory? = null
)

object TimeControls {
    const val MAX_INCREMENT_SECONDS = 180

    val BULLET = listOf(
        TimeControlPreset(minutes = 1, incrementSeconds = 0, label = "1 min", category = TimeControlCategory.BULLET),
        TimeControlPreset(minutes = 1, incrementSeconds = 1, label = "1 + 1", category = TimeControlCategory.BULLET),
        TimeControlPreset(minutes = 2, incrementSeconds = 1, label = "2 + 1", category = TimeControlCategory.BULLET)
    )

    val BLITZ = listOf(
        TimeControlPreset(minutes = 3, incrementSeconds = 0, label = "3 min", category = TimeControlCategory.BLITZ),
        TimeControlPreset(minutes = 5, incrementSeconds = 0, label = "5 min", category = TimeControlCategory.BLITZ),
        TimeControlPreset(minutes = 5, incrementSeconds = 2, label = "5 + 2", category = TimeControlCategory.BLITZ)
    )

    val RAPID = listOf(
        TimeControlPreset(minutes = 10, incrementSeconds = 0, label = "10 min", category = TimeControlCategory.RAPID),
        TimeControlPreset(minutes = 10, incrementSeconds = 5, label = "10 + 5", category = TimeControlCategory.RAPID),
        TimeControlPreset(minutes = 15, incrementSeconds = 10, label = "15 + 10", category = TimeControlCategory.RAPID)
    )

    val UNLIMITED = TimeControlPreset(minutes = 0, incrementSeconds = 0, label = "Unlimited", category = null)

    val DEFAULT = RAPID.first() // 10 min

    fun formatShort(minutes: Int, incrementSeconds: Int): String = when {
        minutes <= 0 -> "Unlimited"
        incrementSeconds > 0 -> "$minutes + $incrementSeconds"
        else -> "$minutes min"
    }
}

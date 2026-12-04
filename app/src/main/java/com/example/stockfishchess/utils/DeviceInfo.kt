package com.example.stockfishchess.utils

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import kotlin.math.roundToInt

data class DeviceHardwareInfo(
    val processorName: String,
    val cores: Int,
    val ramGb: Int
)

object DeviceInfo {
    fun getHardwareInfo(context: Context): DeviceHardwareInfo {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val ramGb = getTotalRamGb(context)
        return DeviceHardwareInfo(
            processorName = getSocName(),
            cores = cores,
            ramGb = ramGb
        )
    }

    private fun getTotalRamGb(context: Context): Int {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val totalBytes = memInfo.totalMem
            if (totalBytes > 0L) {
                (totalBytes / 1_000_000_000.0).roundToInt().coerceAtLeast(1)
            } else {
                0
            }
        } catch (_: Exception) {
            0
        }
    }

    private fun getSocName(): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val rawManuf = Build.SOC_MANUFACTURER.trim()
            val rawModel = Build.SOC_MODEL.trim()
            val validManuf = rawManuf.isNotEmpty() && !rawManuf.equals("unknown", ignoreCase = true)
            val validModel = rawModel.isNotEmpty() && !rawModel.equals("unknown", ignoreCase = true)

            if (validModel) {
                val friendlyModel = mapKnownSocModel(rawModel)
                val manufPrefix = when {
                    !validManuf -> ""
                    rawManuf.equals("QTI", ignoreCase = true) -> "Qualcomm"
                    else -> rawManuf
                }
                return if (manufPrefix.isNotEmpty() && !friendlyModel.contains(manufPrefix, ignoreCase = true)) {
                    "$manufPrefix $friendlyModel"
                } else {
                    friendlyModel
                }
            }
        }
        val hw = Build.HARDWARE.trim()
        return if (hw.isNotEmpty() && !hw.equals("unknown", ignoreCase = true)) {
            hw.replaceFirstChar { it.uppercase() }
        } else {
            Build.SUPPORTED_ABIS.firstOrNull() ?: "ARM64"
        }
    }

    private fun mapKnownSocModel(model: String): String {
        return when (model.uppercase()) {
            "SM8850" -> "Snapdragon 8 Elite Gen 5 (SM8850)"
            "SM8750" -> "Snapdragon 8 Elite (SM8750)"
            "SM8650" -> "Snapdragon 8 Gen 3 (SM8650)"
            "SM8550" -> "Snapdragon 8 Gen 2 (SM8550)"
            else -> model
        }
    }
}

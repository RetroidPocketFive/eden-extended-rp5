// SPDX-FileCopyrightText: Copyright 2026 Eden Emulator Project
// SPDX-License-Identifier: GPL-3.0-or-later

package org.yuzu.yuzu_emu.utils

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import java.io.File
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import org.yuzu.yuzu_emu.YuzuApplication

/**
 * Low-frequency, local Android context samples for correlating emulator slowdowns
 * with thermal and memory pressure. Samples are written to the existing app log;
 * no network transmission or sysfs polling is performed.
 */
object Rp5DiagnosticSampler {
    private const val SAMPLE_INTERVAL_MS = 5_000L
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    private var sampleCount = 0

    private val sampleRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            sample()
            handler.postDelayed(this, SAMPLE_INTERVAL_MS)
        }
    }

    fun start() {
        if (running) return
        running = true
        handler.removeCallbacks(sampleRunnable)
        handler.post(sampleRunnable)
    }

    fun stop() {
        running = false
        handler.removeCallbacks(sampleRunnable)
    }

    private fun sample() {
        val context = YuzuApplication.appContext
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        val processPssKb = Debug.getPss()
        val processMemory = Debug.MemoryInfo()
        Debug.getMemoryInfo(processMemory)
        val javaHeapUsedKb = (Runtime.getRuntime().totalMemory() -
            Runtime.getRuntime().freeMemory()) / 1024L
        val javaHeapMaxKb = Runtime.getRuntime().maxMemory() / 1024L
        val nativeHeapAllocatedKb = Debug.getNativeHeapAllocatedSize() / 1024L
        val processRssKb = runCatching {
            File("/proc/self/status").useLines { lines ->
                lines.firstOrNull { it.startsWith("VmRSS:") }
                    ?.substringAfter("VmRSS:")?.trim()?.substringBefore(" ")?.toLongOrNull() ?: -1L
            }
        }.getOrDefault(-1L)

        val batteryIntent = context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )
        val temperatureTenthsC = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        val batteryStatus = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = batteryStatus == BatteryManager.BATTERY_STATUS_CHARGING ||
            batteryStatus == BatteryManager.BATTERY_STATUS_FULL

        val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            powerManager.currentThermalStatus
        } else {
            -1
        }

        Log.info(
            "[RP5-Diagnostics] AndroidContext " +
                "elapsedRealtimeMs=${android.os.SystemClock.elapsedRealtime()} " +
                "thermalStatus=${thermalStatus} " +
                "batteryTempC=${if (temperatureTenthsC >= 0) temperatureTenthsC / 10.0 else "unavailable"} " +
                "charging=${charging} " +
                "processPssKb=${processPssKb} " +
                "processRssKb=${processRssKb} " +
                "dalvikPssKb=${processMemory.dalvikPss} " +
                "nativePssKb=${processMemory.nativePss} " +
                "otherPssKb=${processMemory.otherPss} " +
                "javaHeapUsedKb=${javaHeapUsedKb} javaHeapMaxKb=${javaHeapMaxKb} " +
                "nativeHeapAllocatedKb=${nativeHeapAllocatedKb} " +
                "systemAvailableMemKb=${memoryInfo.availMem / 1024L} " +
                "systemTotalMemKb=${memoryInfo.totalMem / 1024L} " +
                "systemThresholdKb=${memoryInfo.threshold / 1024L} " +
                "systemLowMemory=${memoryInfo.lowMemory}"
        )
        sampleCount++
        if (sampleCount % 6 == 0 || memoryInfo.lowMemory ||
            memoryInfo.availMem < memoryInfo.threshold) {
            Rp5Diagnostics.record(
                "MEMORY",
                "AndroidContext pssKb=$processPssKb rssKb=$processRssKb " +
                    "dalvikPssKb=${processMemory.dalvikPss} nativePssKb=${processMemory.nativePss} " +
                    "otherPssKb=${processMemory.otherPss} javaHeapUsedKb=$javaHeapUsedKb " +
                    "javaHeapMaxKb=$javaHeapMaxKb nativeHeapAllocatedKb=$nativeHeapAllocatedKb " +
                    "availableMemKb=${memoryInfo.availMem / 1024L} " +
                    "totalMemKb=${memoryInfo.totalMem / 1024L} " +
                    "thresholdKb=${memoryInfo.threshold / 1024L} lowMemory=${memoryInfo.lowMemory}"
            )
        }
    }
}

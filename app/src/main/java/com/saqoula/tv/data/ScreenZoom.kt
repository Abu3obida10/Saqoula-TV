package com.saqoula.tv.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 0.67.0: screen zoom for TV overscan. */
object ScreenZoom {
    private const val PREFS = "saqoula_screen_zoom"
    private const val KEY = "zoom_percent"

    const val MIN = 95
    const val MAX = 105
    const val STEP = 2

    var percent by mutableStateOf(100)
        private set

    fun load(context: Context) {
        val saved = runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY, 100)
        }.getOrDefault(100)
        percent = saved.coerceIn(MIN, MAX)
    }

    fun set(context: Context, value: Int) {
        val clamped = value.coerceIn(MIN, MAX)
        percent = clamped
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(KEY, clamped).apply()
        }
    }

    fun step(context: Context, delta: Int) = set(context, percent + delta)
}

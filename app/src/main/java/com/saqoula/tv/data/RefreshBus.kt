package com.saqoula.tv.data

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * زرار «تحديث» في الرئيسية (0.25.0).
 *
 * كل شاشة بتقرأ بيانات بتحط [tick] في مفاتيح LaunchedEffect بتاعها، فأول ما يتغير
 * بتعيد التحميل فورًا بدل ما تستنى الدورة اللي كل 5 دقايق. و[working] بيشغّل سهم
 * بيلف في الهيدر لحد ما التحديث يخلص، وفيه مهلة في الرئيسية بتقفله لو الشبكة اتعلقت.
 */
object RefreshBus {

    var tick by mutableStateOf(0)
        private set

    var working by mutableStateOf(false)
        private set

    private val main = Handler(Looper.getMainLooper())

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    // 0.92.3: also called from the background seeds - state changes on the main thread only.
    fun request() = onMain {
        tick += 1
        working = true
    }

    fun done() = onMain {
        working = false
    }
}

package com.saqoula.tv.net

import kotlinx.coroutines.channels.Channel

/**
 * حد أقصى 3 طلبات شبكة في نفس الوقت (0.25.0).
 *
 * جهاز التلفزيون 1 جيجا رام مش بيستحمل تحميل متوازي كبير (بيانات + صور + مواقيت +
 * تحديث التطبيق). التنفيذ قناة فيها 3 تصاريح: كل طلب بياخد تصريح ويرجّعه في الآخر،
 * فمهما الشاشات طلبت 20 حاجة مرة واحدة، اللي شغال على الشبكة 3 بس.
 */
object NetGate {

    const val MAX_PARALLEL = 3

    private val permits = Channel<Unit>(MAX_PARALLEL)

    init {
        repeat(MAX_PARALLEL) { permits.trySend(Unit) }
    }

    suspend fun <T> limit(block: suspend () -> T): T {
        permits.receive()
        try {
            return block()
        } finally {
            // trySend مش suspend فبيرجّع التصريح حتى لو الطلب اتلغى (تحديث أثناء التحميل).
            permits.trySend(Unit)
        }
    }
}

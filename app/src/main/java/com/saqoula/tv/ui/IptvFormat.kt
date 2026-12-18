package com.saqoula.tv.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import com.saqoula.tv.data.IptvKind
import com.saqoula.tv.data.IptvSource
import com.saqoula.tv.ui.theme.SaqoulaRadius
import java.util.Calendar
import java.util.Locale

/*
 * مقاسات شاشة IPTV — كل الأرقام من الرندر اللي صاحب المشروع وافق عليه:
 * صف قناة 30dp، صف جروب 28dp، خط 11–12sp، أزرار صغيرة 22–28dp.
 */
internal val IPTV_BAR_HEIGHT = 28.dp
internal val IPTV_FIELD_HEIGHT = 30.dp
internal val IPTV_GROUP_ROW_HEIGHT = 28.dp
internal val IPTV_CHANNEL_ROW_HEIGHT = 30.dp
internal val IPTV_PLAY_BUTTON_HEIGHT = 24.dp
internal val IPTV_LOGO_SIZE = 20.dp
internal val IPTV_BADGE_WIDTH = 16.dp
internal val IPTV_BADGE_HEIGHT = 14.dp
internal val IPTV_CARD_BUTTON_HEIGHT = 22.dp
internal val IPTV_SMALL_RADIUS = RoundedCornerShape(6.dp)
internal val IPTV_PANEL_SHAPE = RoundedCornerShape(SaqoulaRadius.M)

internal fun iptvCount(count: Int): String = String.format(Locale.US, "%,d", count)

/** «2:31 م» — نفس شكل الرندر. */
internal fun iptvClock(millis: Long): String {
    if (millis <= 0L) return "مش متاح"
    val calendar = Calendar.getInstance().apply { timeInMillis = millis }
    val hour24 = calendar.get(Calendar.HOUR_OF_DAY)
    val hour = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    val suffix = if (hour24 < 12) "ص" else "م"
    return String.format(Locale.US, "%d:%02d %s", hour, calendar.get(Calendar.MINUTE), suffix)
}

/** أيام الاشتراك الباقية: -1 = مش معروف، 0 = انتهى. */
internal fun iptvDaysLeft(expiresAtMs: Long): Long {
    if (expiresAtMs <= 0L) return -1L
    val diff = expiresAtMs - System.currentTimeMillis()
    if (diff <= 0L) return 0L
    return (diff + 86_399_999L) / 86_400_000L
}

/** سطر حالة المصدر في كارت القوايم (نص + هل الاشتراك خلص؟). */
internal fun iptvStatusLine(source: IptvSource): Pair<String, Boolean> {
    if (source.kind != IptvKind.XTREAM) {
        val text = if (source.builtAtMs > 0L) {
            "آخر تحديث ${iptvClock(source.builtAtMs)}"
        } else {
            "لسه ما اتحملتش"
        }
        return text to false
    }
    val days = iptvDaysLeft(source.expiresAtMs)
    val subscription = when {
        days < 0L -> "الاشتراك: مش معروف"
        days == 0L -> "انتهى الاشتراك"
        else -> "باقي $days يوم"
    }
    val updated = if (source.builtAtMs > 0L) " • ${iptvClock(source.builtAtMs)}" else ""
    return (subscription + updated) to (days == 0L)
}

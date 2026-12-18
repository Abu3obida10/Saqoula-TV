package com.saqoula.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SoftWhite

/** 0.90.8 — ارتفاع خانة البحث الموحّدة تحت الهيدر المضغوط. */
const val FAITH_SEARCH_DP = 36

/** تطبيع للبحث: يشيل التشكيل والتطويل ويوحّد الهمزات والتاء المربوطة والياء ويصغّر اللاتيني. */
fun faithNormalize(raw: String): String {
    val out = StringBuilder(raw.length)
    for (ch in raw) {
        when (ch) {
            in '\u064B'..'\u065F', '\u0670', '\u0640' -> Unit
            'أ', 'إ', 'آ', 'ٱ' -> out.append('ا')
            'ة' -> out.append('ه')
            'ى' -> out.append('ي')
            'ؤ' -> out.append('و')
            'ئ' -> out.append('ي')
            else -> out.append(ch)
        }
    }
    return out.toString().lowercase().trim()
}

/** حروف عربية ← لاتينية تقريبية عشان البحث الإنجليزي يلاقي الاسم العربي. */
private fun faithLatin(raw: String): String {
    val map: Map<Char, String> = mapOf(
        'ا' to "a", 'ب' to "b", 'ت' to "t", 'ث' to "th", 'ج' to "j", 'ح' to "h",
        'خ' to "kh", 'د' to "d", 'ذ' to "dh", 'ر' to "r", 'ز' to "z", 'س' to "s",
        'ش' to "sh", 'ص' to "s", 'ض' to "d", 'ط' to "t", 'ظ' to "z", 'ع' to "a",
        'غ' to "gh", 'ف' to "f", 'ق' to "q", 'ك' to "k", 'ل' to "l", 'م' to "m",
        'ن' to "n", 'ه' to "h", 'و' to "w", 'ي' to "y", 'ء' to "", ' ' to " ",
    )
    val normalized = faithNormalize(raw)
    val out = StringBuilder(normalized.length * 2)
    for (ch in normalized) {
        out.append(map[ch] ?: ch)
    }
    return out.toString()
}

/** هيكل الحروف: بيشيل الحركات اللاتينية (a e i o u y) والمسافات والتكرار. */
private fun faithSkeleton(raw: String): String {
    val latin = faithLatin(raw)
    val out = StringBuilder(latin.length)
    for (ch in latin) {
        if (ch == ' ' || ch == '-' || ch == '\'' || ch == '_') continue
        if (ch == 'a' || ch == 'e' || ch == 'i' || ch == 'o' || ch == 'u' || ch == 'y') continue
        if (out.isNotEmpty() && out[out.length - 1] == ch) continue
        out.append(ch)
    }
    return out.toString()
}

/**
 * هل الاسم يطابق البحث؟ بيتجاهل التشكيل والهمزات وفرق الحروف، والبحث اللاتيني
 * بيتقارن مع نطق الاسم العربي التقريبي عشان «shaatri» تلاقي «الشاطري».
 */
fun faithNameMatches(name: String, query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    val clean = repairArabicText(name)
    if (faithNormalize(clean).contains(faithNormalize(q))) return true
    val qLatin = q.any { it in 'a'..'z' || it in 'A'..'Z' }
    if (!qLatin) return false
    val qSkeleton = faithSkeleton(q)
    if (qSkeleton.length < 2) return false
    val nameSkeleton = faithSkeleton(clean)
    return nameSkeleton.contains(qSkeleton)
}

/** خانة البحث الموحّدة: 36dp تحت الهيدر المضغوط وبتفلتر القايمة فورًا. */
@Composable
fun FaithSearchField(
    query: String,
    placeholder: String,
    onQuery: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(FAITH_SEARCH_DP.dp)
            .background(CardNavy, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .clickable { runCatching { focusRequester.requestFocus() } }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (query.isEmpty()) {
            Text(text = placeholder, color = Muted, fontSize = 13.sp, maxLines = 1)
        }
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = TextStyle(color = SoftWhite, fontSize = 13.sp),
            cursorBrush = SolidColor(Gold),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused },
        )
    }
}

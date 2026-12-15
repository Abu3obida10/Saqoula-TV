# ---------- new layout objects + helpers ----------
NEW_HELPERS = '''
/**
 * 0.60.1 — الرئيسية بلا سكرول: كل باند وزنه من ارتفاع الشاشة، ومجموع الأوزان = 1.
 *
 *   هيدر 0.10 | كروت 0.42 | طقس وصلاة 0.16 | تطبيقات 0.13 | آية 0.05 | أخبار 0.04
 *   + فواصل 0.10 (11، 1، 28، 13 من 53)  =  1.00
 *
 * مفيش رقم ثابت بالـdp على العمود: 720p و4K بياخدوا نفس التوزيع بالظبط، وكل باند
 * بيحسب معامل تصغير لمحتواه من نسبته، فلو الشاشة صغّرت المحتوى صغّر معاها.
 */
internal object HomeBands {
    const val HEADER = 0.10f
    const val CARDS = 0.42f
    const val WEATHER_PRAYER = 0.16f
    const val APPS = 0.13f
    const val VERSE = 0.05f
    const val NEWS = 0.04f

    /** الفواصل: الباقي 0.10 موزّع بنسبة طول كل فاصل الأصلي (11 : 1 : 28 : 13). */
    private const val GAP_TOTAL = 0.10f
    const val GAP_CARDS_TO_WEATHER = GAP_TOTAL * 11f / 53f
    const val GAP_WEATHER_TO_APPS = GAP_TOTAL * 1f / 53f
    const val GAP_APPS_TO_VERSE = GAP_TOTAL * 28f / 53f
    const val GAP_VERSE_TO_NEWS = GAP_TOTAL * 13f / 53f

    /** مرجع ارتفاع محتوى كل باند بالـdp (مقاسات 0.59.0) — عليه بيتحسب معامل التصغير. */
    const val HEADER_REF_DP = 96f
    const val CARDS_REF_DP = 394f
    const val WEATHER_PRAYER_REF_DP = 158f
    const val APPS_REF_DP = 124f
    const val VERSE_REF_DP = 47f
    const val NEWS_REF_DP = 33f
}

/**
 * باند في الرئيسية: ارتفاعه وزنه من الشاشة، ومحتواه بيترسم بكثافة معدّلة =
 * (وزن الباند × ارتفاع الشاشة) ÷ ارتفاع مرجعه، فكل dp وsp جواه بيتمدد أو يتصغّر
 * بنفس النسبة. clipToBounds بيمنع أي عنصر يعدّي على الباند اللي تحته.
 */
@Composable
private fun ColumnScope.HomeBand(
    weight: Float,
    refDp: Float,
    screenHeightDp: Float,
    content: @Composable () -> Unit,
) {
    val scale = (weight * screenHeightDp / refDp).coerceIn(0.2f, 4f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .weight(weight)
            .clipToBounds(),
    ) {
        ScaledDensity(scale = scale, content = content)
    }
}

/** فاصل بين باندين — وزنه من الشاشة زي الباندات، مش رقم ثابت. */
@Composable
private fun ColumnScope.BandGap(weight: Float) {
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .weight(weight),
    )
}

/** بيعيد تعريف الكثافة، فكل dp وsp جوه الباند بيتحجّم بنفس النسبة. */
@Composable
private fun ScaledDensity(scale: Float, content: @Composable () -> Unit) {
    val base = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(base.density * scale, base.fontScale),
        content = content,
    )
}

'''

marker = "/** سرعة تمرير شريط الأخبار العاجلة: 40dp في الثانية. */"
if text.count(marker) != 1:
    raise SystemExit("FAIL news speed marker")
text = text.replace(marker, NEW_HELPERS + marker, 1)
print("ok helpers")

package com.saqoula.tv.data

/**
 * 0.90.x: تنبيه تجريبي للجزيرة الديناميكية — هدف وهمي لمدة 45 ثانية
 * (صورة اللاعب + الاسيست + الدقيقة الحمراء) بدل انتظار ماتش حقيقية.
 * بعد الـ45 ثانية بيرجع المحرك لحالته الطبيعية لوحده.
 */
object IslandTestAlert {

    const val DURATION_MS = 45_000L

    private const val TEST_GOAL_PHOTO =
        "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/assets/goals/4741942/5198.jpg"
    private const val TEST_ASSIST_PHOTO =
        "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/assets/goals/4789395/5213.jpg"

    @Volatile
    private var expiresAt: Long = 0L

    fun start(nowMs: Long = System.currentTimeMillis()) {
        expiresAt = nowMs + DURATION_MS
    }

    fun stop() {
        expiresAt = 0L
    }

    fun remainingMs(nowMs: Long = System.currentTimeMillis()): Long =
        (expiresAt - nowMs).coerceAtLeast(0L)

    fun active(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs < expiresAt

    fun alerts(nowMs: Long = System.currentTimeMillis()): List<IslandAlert> {
        if (!active(nowMs)) return emptyList()
        return listOf(
            IslandAlert(
                id = "test_goal",
                kind = IslandKind.GOAL,
                priority = 0,
                title = "🔴 هدف! ⚽ كيليان مبابي (د 67)",
                detail = "ريال مدريد 2 - 1 برشلونة · صناعة: فينيسيوس جونيور",
                icon = "⚽",
                score = "2 - 1",
                homeLogo = ClubDirectory.logoFor("ريال مدريد", "Real Madrid"),
                awayLogo = ClubDirectory.logoFor("برشلونة", "FC Barcelona", "Barcelona"),
                player = "كيليان مبابي",
                playerPhoto = TEST_GOAL_PHOTO,
                partner = "فينيسيوس جونيور",
                partnerPhoto = TEST_ASSIST_PHOTO,
                route = null,
                holdUntil = expiresAt,
            ),
        )
    }
}

from pathlib import Path

ms_path = Path("app/src/main/java/com/saqoula/tv/ui/MatchesScreen.kt")
ms = ms_path.read_text(encoding="utf-8")

def rep(text, old, new, label):
    if old not in text:
        raise SystemExit(f"PATCH FAILED: {label}")
    if text.count(old) != 1:
        raise SystemExit(f"PATCH FAILED: {label} found {text.count(old)} times")
    return text.replace(old, new, 1)

ms = rep(ms,
    "import java.time.format.DateTimeFormatter\n",
    "import java.time.format.DateTimeFormatter\nimport java.time.format.DecimalStyle\n",
    "import DecimalStyle")

ms = rep(ms,
    "private val matchClockFormat: DateTimeFormatter =\n    DateTimeFormatter.ofPattern(\"h:mm a\", matchLocale)\nprivate val matchDayFormat: DateTimeFormatter =\n    DateTimeFormatter.ofPattern(\"EEEE d MMM\", matchLocale)\nprivate val gregorianFormat: DateTimeFormatter =\n    DateTimeFormatter.ofPattern(\"EEEE d MMMM\", matchLocale)\n",
    "private val matchClockFormat: DateTimeFormatter =\n    DateTimeFormatter.ofPattern(\"h:mm a\", matchLocale)\n        .withDecimalStyle(DecimalStyle.STANDARD)\nprivate val matchDayFormat: DateTimeFormatter =\n    DateTimeFormatter.ofPattern(\"EEEE d MMM\", matchLocale)\n        .withDecimalStyle(DecimalStyle.STANDARD)\nprivate val gregorianFormat: DateTimeFormatter =\n    DateTimeFormatter.ofPattern(\"EEEE d MMMM\", matchLocale)\n        .withDecimalStyle(DecimalStyle.STANDARD)\n",
    "formatters")

ms = rep(ms,
    "    val rows = remember(\n        filterIndex,\n        activeFilter,\n",
    "    val rows = remember(\n        filterIndex,\n        dayOffset,\n        allDays,\n        activeFilter,\n",
    "rows remember keys")

ms = rep(ms,
    "        buildRows(\n            filterIndex = filterIndex,\n            filter = activeFilter,\n",
    "        buildRows(\n            filterIndex = filterIndex,\n            dayOffset = dayOffset,\n            filter = activeFilter,\n",
    "buildRows call")

ms = rep(ms,
    "                                text = emptyLabel(filterIndex),\n",
    "                                text = emptyLabel(filterIndex, dayOffset),\n",
    "emptyLabel call")

ms = rep(ms,
    "private fun buildRows(\n    filterIndex: Int,\n    filter: MatchesFilter,\n",
    "private fun buildRows(\n    filterIndex: Int,\n    dayOffset: Int,\n    filter: MatchesFilter,\n",
    "buildRows signature")

ms = rep(ms,
    "    val target: LocalDate? = when (filterIndex) {\n        TabIndexToday -> today\n        TabIndexYesterday -> today.minusDays(1)\n        TabIndexTomorrow -> today.plusDays(1)\n        else -> null\n    }\n",
    "    // يوم محدد بالظبط بتوقيت القاهرة: اليوم اللي عليه dayOffset مش أي يوم قريب منه.\n    val target: LocalDate? = if (filterIndex == TabIndexAll) {\n        null\n    } else {\n        today.plusDays(dayOffset.toLong())\n    }\n",
    "target day")

ms = rep(ms,
    "                    { entry -> if (entry.value.any { it.day == today }) 0 else 1 },\n",
    "                    { entry -> if (entry.value.any { it.day == target }) 0 else 1 },\n",
    "target sort")

ms = rep(ms,
    "private fun emptyLabel(filterIndex: Int): String = when (filterIndex) {\n    TabIndexToday -> \"مفيش مباريات النهاردة\"\n    TabIndexYesterday -> \"مفيش مباريات امبارح\"\n    TabIndexTomorrow -> \"مفيش مباريات بكرة\"\n    else -> \"مفيش مباريات متاحة دلوقتي\"\n}\n",
    "private fun emptyLabel(filterIndex: Int, dayOffset: Int): String = when {\n    filterIndex == TabIndexAll -> \"مفيش مباريات متاحة دلوقتي\"\n    dayOffset == 0 -> \"مفيش مباريات النهاردة\"\n    dayOffset == -1 -> \"مفيش مباريات امبارح\"\n    dayOffset == 1 -> \"مفيش مباريات بكرة\"\n    else -> \"مفيش مباريات في اليوم ده\"\n}\n",
    "emptyLabel def")

ms_path.write_text(ms, encoding="utf-8")
print("MatchesScreen.kt patched OK")

mr_path = Path("app/src/main/java/com/saqoula/tv/ui/MatchRefCard.kt")
mr = mr_path.read_text(encoding="utf-8")

mr = rep(mr,
    "            val left = kickoffMs?.let { it - nowMs }\n            clockLine = if (left != null && left > 0L) {\n                refCountdown(left)\n            } else {\n                refKickoffClock(fixture.kickoff)\n            }\n",
    "            val left = kickoffMs?.let { it - nowMs }\n            clockLine = if (left != null && left > 0L && left <= refRelativeCountdownMs) {\n                refCountdown(left)\n            } else {\n                refWeekdayClock(fixture.kickoff)\n            }\n",
    "fixture clockLine")

mr = rep(mr,
    "            val left = kickoffMs?.let { it - nowMs }\n            clockLine = if (left != null && left > 0L) {\n                refCountdown(left)\n            } else {\n                refKickoffClock(match.kickoff)\n            }\n",
    "            val left = kickoffMs?.let { it - nowMs }\n            clockLine = if (left != null && left > 0L && left <= refRelativeCountdownMs) {\n                refCountdown(left)\n            } else {\n                refWeekdayClock(match.kickoff)\n            }\n",
    "followed clockLine")

mr = rep(mr,
    "/** وقت الانطلاق لو المباراة بعيدة عن العدّاد («9:00 م»). */\nprivate fun refKickoffClock(raw: String?): String? {\n    val kickoff = raw?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() } ?: return null\n    return refClockFormat.format(kickoff.atZoneSameInstant(refCairo))\n}\n",
    "/** وقت الانطلاق لو المباراة بعيدة عن العدّاد («9:00 م»). */\nprivate fun refKickoffClock(raw: String?): String? {\n    val kickoff = raw?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() } ?: return null\n    return refClockFormat.format(kickoff.atZoneSameInstant(refCairo))\n}\n\n/** العدّاد النسبي للمباريات القريبة بس (≤ ساعتين)؛ بعد كده «الأحد 6:30 م». */\nprivate const val refRelativeCountdownMs = 2L * 60L * 60L * 1000L\n\n/** صيغة الموعد الجديدة: «الجمعة 6:45 م» بتوقيت القاهرة وبأرقام لاتينية. */\nprivate fun refWeekdayClock(raw: String?): String? {\n    val kickoff = raw?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() } ?: return null\n    val z = kickoff.atZoneSameInstant(refCairo)\n    val weekday = when (z.dayOfWeek.value) {\n        1 -> \"الاثنين\"\n        2 -> \"الثلاثاء\"\n        3 -> \"الأربعاء\"\n        4 -> \"الخميس\"\n        5 -> \"الجمعة\"\n        6 -> \"السبت\"\n        else -> \"الأحد\"\n    }\n    return \"$weekday ${cairoClockText(kickoff)}\"\n}\n",
    "refWeekdayClock helper")

mr_path.write_text(mr, encoding="utf-8")
print("MatchRefCard.kt patched OK")

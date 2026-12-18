package com.saqoula.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class IslandCoreTest {

    private val cairo = ZoneId.of("Africa/Cairo")
    private val now = LocalDateTime.of(2026, 12, 18, 18, 0)
    private val nowMs = now.atZone(cairo).toInstant().toEpochMilli()
    private val favorites = listOf("ريال مدريد", "الأهلي", "مانشستر يونايتد")

    private fun fixture(
        gameId: String? = "100",
        home: String = "Real Madrid",
        away: String = "Barcelona",
        homeAr: String? = "ريال مدريد",
        awayAr: String? = "برشلونة",
        competition: String? = "الدوري الإسباني",
        kickoff: String = "2026-12-18T20:00:00+02:00",
        status: String = "scheduled",
        homeScore: Int? = null,
        awayScore: Int? = null,
        lineupsAvailable: Boolean = false,
        goals: List<IslandGoal> = emptyList(),
    ) = IslandFixture(
        gameId = gameId,
        home = home,
        away = away,
        homeAr = homeAr,
        awayAr = awayAr,
        competition = competition,
        kickoffRaw = kickoff,
        status = status,
        homeScore = homeScore,
        awayScore = awayScore,
        channel = "بي إن سبورت 1",
        commentator = "عصام الشوالي",
        referee = null,
        lineupsAvailable = lineupsAvailable,
        goals = goals,
        homeLogo = "https://example.test/home.png",
        awayLogo = "https://example.test/away.png",
    )

    private fun tick(
        gameId: Long = 100L,
        statusGroup: Int = 3,
        statusText: String? = "2nd Half",
        minute: Int? = 67,
        homeScore: Int? = 2,
        awayScore: Int? = 1,
        addedTime: Int? = null,
    ) = LiveTick(
        gameId = gameId,
        statusGroup = statusGroup,
        statusText = statusText,
        minute = minute,
        addedTime = addedTime,
        clockDisplay = null,
        homeScore = homeScore,
        awayScore = awayScore,
        lastEvent = null,
        homeName = "Real Madrid",
        awayName = "Barcelona",
        kickoffMs = null,
        fetchedAt = nowMs,
    )

    private fun event(
        order: Int = 1,
        minute: Int = 66,
        kind: MatchEventKind = MatchEventKind.GOAL,
        side: MatchEventSide = MatchEventSide.HOME,
        player: String? = "Kylian Mbappe",
        partner: String? = "Vinicius Junior",
        playerPhoto: String? = null,
        partnerPhoto: String? = null,
    ) = MatchEvent(
        order = order,
        minute = minute,
        addedTime = 0,
        kind = kind,
        penalty = false,
        side = side,
        player = player,
        partner = partner,
        apiName = "Goal",
        playerPhoto = playerPhoto,
        partnerPhoto = partnerPhoto,
    )

    private fun weather() = Weather(
        city = "بني مزار، المنيا",
        now = WeatherNow(tempC = 22, condition = "صافي", feelsLikeC = 22),
        forecast = listOf(WeatherDay(day = "النهاردة", high = 26, low = 14)),
        updated = "6:00 م",
    )

    private fun alert(id: String, priority: Int, holdUntil: Long = 0L) = IslandAlert(
        id = id,
        kind = if (priority == 1) IslandKind.GOAL else IslandKind.FAVORITE_MATCH,
        priority = priority,
        title = "تنبيه $id",
        holdUntil = holdUntil,
    )

    @Test
    fun presenter_shows_then_hides_after_dwell() {
        val presenter = IslandPresenter()
        val list = listOf(alert("a", 7))

        presenter.update(list, nowMs, 6_000L)
        assertTrue(presenter.visible)
        assertEquals("a", presenter.current?.id)

        presenter.update(list, nowMs + 5_999L, 6_000L)
        assertTrue(presenter.visible)

        presenter.update(list, nowMs + 6_000L, 6_000L)
        assertFalse(presenter.visible)
        assertNull(presenter.current)

        presenter.update(emptyList(), nowMs + 7_000L, 6_000L)
        assertFalse(presenter.visible)
    }

    @Test
    fun presenter_rotates_between_alerts_then_hides() {
        val presenter = IslandPresenter()
        val list = listOf(alert("a", 7), alert("b", 8))

        presenter.update(list, nowMs, 6_000L)
        assertEquals("a", presenter.current?.id)
        assertTrue(presenter.visible)

        presenter.update(list, nowMs + 6_000L, 6_000L)
        assertEquals("b", presenter.current?.id)
        assertTrue(presenter.visible)

        presenter.update(list, nowMs + 12_000L, 6_000L)
        assertFalse(presenter.visible)
    }

    @Test
    fun presenter_focus_keeps_alert_open() {
        val presenter = IslandPresenter()
        val list = listOf(alert("a", 7))
        presenter.update(list, nowMs, 6_000L)
        presenter.onFocus(true)
        presenter.update(list, nowMs + 60_000L, 6_000L)
        assertTrue(presenter.visible)
        assertEquals("a", presenter.current?.id)

        presenter.onFocus(false)
        presenter.update(list, nowMs + 60_000L, 6_000L)
        assertFalse(presenter.visible)
    }

    @Test
    fun presenter_live_goal_interrupts_and_holds() {
        val presenter = IslandPresenter()
        val persistent = listOf(alert("a", 7))
        presenter.update(persistent, nowMs, 6_000L)
        assertEquals("a", presenter.current?.id)

        val goal = alert("goal", 1, holdUntil = nowMs + IslandCore.LIVE_HOLD_MS)
        presenter.update(listOf(alert("a", 7), goal), nowMs + 1_000L, 6_000L)
        assertEquals("goal", presenter.current?.id)
        assertTrue(presenter.visible)

        presenter.update(persistent, nowMs + 10_000L, 6_000L)
        assertEquals("goal", presenter.current?.id)
        assertTrue(presenter.visible)

        presenter.update(persistent, nowMs + IslandCore.LIVE_HOLD_MS + 1_000L, 6_000L)
        assertTrue(presenter.current?.id != "goal")
    }

    @Test
    fun non_favorite_fixture_emits_no_alert() {
        val match = fixture(
            gameId = "200",
            home = "Pyramids",
            away = "Al Hilal Omdurman",
            homeAr = "بيراميدز",
            awayAr = "الهلال السوداني",
            competition = "دوري أبطال أفريقيا",
            kickoff = "2026-12-18T18:30:00+02:00",
        )
        val alerts = IslandCore.alerts(
            now = now, nowMs = nowMs, fixtures = listOf(match), ticks = emptyList(),
            prayer = null, weather = null, events = null, weatherUntil = 0L,
            favorites = favorites, store = MemoryIslandStore(), scoreMemory = HashMap(), zone = cairo,
        )
        assertTrue(alerts.isEmpty())
    }

    @Test
    fun favorite_fixture_shows_today_alert_with_names_and_time() {
        val match = fixture(kickoff = "2026-12-18T22:00:00+02:00")
        val alerts = IslandCore.alerts(
            now = now, nowMs = nowMs, fixtures = listOf(match), ticks = emptyList(),
            prayer = null, weather = null, events = null, weatherUntil = 0L,
            favorites = favorites, store = MemoryIslandStore(), scoreMemory = HashMap(), zone = cairo,
        )
        val today = alerts.firstOrNull { it.kind == IslandKind.FAVORITE_MATCH }
        assertNotNull(today)
        assertTrue(today!!.title.contains("عندك مباراة النهاردة"))
        assertTrue(today.title.contains("ريال مدريد"))
        assertTrue(today.title.contains("برشلونة"))
        assertTrue(today.title.contains("22:00") || today.title.contains("10:00"))
    }

    @Test
    fun weather_shows_once_per_day() {
        val store = MemoryIslandStore()
        val match = fixture(kickoff = "2026-12-18T22:00:00+02:00")
        fun run(n: LocalDateTime, ms: Long) = IslandCore.alerts(
            now = n, nowMs = ms, fixtures = listOf(match), ticks = emptyList(),
            prayer = null, weather = weather(), events = null,
            weatherUntil = ms + IslandCore.WEATHER_WINDOW_MS,
            favorites = favorites, store = store, scoreMemory = HashMap(), zone = cairo,
        )

        assertTrue(run(now, nowMs).any { it.kind == IslandKind.WEATHER })
        store.markWeatherShown(now.toLocalDate())

        val later = now.plusMinutes(5)
        val laterMs = later.atZone(cairo).toInstant().toEpochMilli()
        assertFalse(run(later, laterMs).any { it.kind == IslandKind.WEATHER })

        val tomorrow = now.plusDays(1)
        val tomorrowMs = tomorrow.atZone(cairo).toInstant().toEpochMilli()
        assertTrue(run(tomorrow, tomorrowMs).any { it.kind == IslandKind.WEATHER })
    }

    @Test
    fun weather_not_shown_outside_window() {
        val alerts = IslandCore.alerts(
            now = now, nowMs = nowMs, fixtures = emptyList(), ticks = emptyList(),
            prayer = null, weather = weather(), events = null, weatherUntil = nowMs - 1L,
            favorites = favorites, store = MemoryIslandStore(), scoreMemory = HashMap(), zone = cairo,
        )
        assertFalse(alerts.any { it.kind == IslandKind.WEATHER })
    }

    @Test
    fun live_goal_with_photo_and_assist() {
        val match = fixture(
            gameId = "100", homeScore = 2, awayScore = 1,
            kickoff = "2026-12-18T18:00:00+02:00",
        )
        val feed = MatchEventsFeed(
            gameId = "100", statusGroup = 3, statusText = "2nd Half", minute = 67,
            homeScore = 2, awayScore = 1,
            events = listOf(
                event(
                    order = 9, minute = 66, player = "Kylian Mbappe", partner = "Vinicius Junior",
                    playerPhoto = "https://imagecache.365scores.com/image/upload/v8/Athletes/111",
                    partnerPhoto = "https://imagecache.365scores.com/image/upload/v8/Athletes/222",
                ),
            ),
        )
        val alerts = IslandCore.alerts(
            now = now, nowMs = nowMs, fixtures = listOf(match), ticks = listOf(tick()),
            prayer = null, weather = null, events = feed, weatherUntil = 0L,
            favorites = favorites, store = MemoryIslandStore(), scoreMemory = HashMap(), zone = cairo,
        )
        val goal = alerts.firstOrNull { it.kind == IslandKind.GOAL }
        assertNotNull(goal)
        assertEquals("Kylian Mbappe", goal!!.player)
        assertEquals("Vinicius Junior", goal.partner)
        assertEquals("https://imagecache.365scores.com/image/upload/v8/Athletes/111", goal.playerPhoto)
        assertEquals("https://imagecache.365scores.com/image/upload/v8/Athletes/222", goal.partnerPhoto)
        assertTrue(goal.title.contains("Kylian Mbappe"))
        assertTrue(goal.title.contains("66'"))
        assertTrue(goal.detail!!.contains("صناعة: Vinicius Junior"))
        assertEquals("2 - 1", goal.score)
        assertEquals(IslandCore.LIVE_HOLD_MS, goal.holdUntil - nowMs)
    }

    @Test
    fun live_goal_without_assist_has_no_assist_text() {
        val match = fixture(
            gameId = "100", homeScore = 1, awayScore = 0,
            kickoff = "2026-12-18T18:00:00+02:00",
        )
        val feed = MatchEventsFeed(
            gameId = "100", statusGroup = 3, statusText = "2nd Half", minute = 67,
            homeScore = 1, awayScore = 0,
            events = listOf(
                event(
                    order = 3, minute = 65, player = "Jude Bellingham", partner = null,
                    playerPhoto = "https://imagecache.365scores.com/image/upload/v8/Athletes/333",
                    partnerPhoto = null,
                ),
            ),
        )
        val alerts = IslandCore.alerts(
            now = now, nowMs = nowMs, fixtures = listOf(match),
            ticks = listOf(tick(homeScore = 1, awayScore = 0)),
            prayer = null, weather = null, events = feed, weatherUntil = 0L,
            favorites = favorites, store = MemoryIslandStore(), scoreMemory = HashMap(), zone = cairo,
        )
        val goal = alerts.firstOrNull { it.kind == IslandKind.GOAL }
        assertNotNull(goal)
        assertEquals("Jude Bellingham", goal!!.player)
        assertNull(goal.partner)
        assertNull(goal.partnerPhoto)
        assertFalse(goal.detail.orEmpty().contains("صناعة"))
        assertTrue(goal.detail.orEmpty().contains("ريال مدريد"))
    }

    @Test
    fun score_change_goal_uses_scorer_photo_from_fixture_goals() {
        val goal = IslandGoal(
            minute = 20, home = true,
            player = "Kylian Mbappe", playerAr = "كيليان مبابي",
            image = "https://example.test/mbappe.png",
            assist = "Vinicius Junior", assistAr = "فينيسيوس جونيور",
        )
        val match = fixture(
            gameId = "300", kickoff = "2026-12-18T18:00:00+02:00",
            goals = listOf(goal),
        )
        val store = MemoryIslandStore()
        val memory = HashMap<Long, Pair<Int?, Int?>>()
        IslandCore.alerts(
            now = now, nowMs = nowMs, fixtures = listOf(match),
            ticks = listOf(tick(gameId = 300L, minute = 15, homeScore = 0, awayScore = 0)),
            prayer = null, weather = null, events = null, weatherUntil = 0L,
            favorites = favorites, store = store, scoreMemory = memory, zone = cairo,
        )
        val alerts = IslandCore.alerts(
            now = now, nowMs = nowMs + 30_000L, fixtures = listOf(match),
            ticks = listOf(tick(gameId = 300L, minute = 20, homeScore = 1, awayScore = 0)),
            prayer = null, weather = null, events = null, weatherUntil = 0L,
            favorites = favorites, store = store, scoreMemory = memory, zone = cairo,
        )
        val alert = alerts.firstOrNull { it.kind == IslandKind.GOAL }
        assertNotNull(alert)
        assertEquals("كيليان مبابي", alert!!.player)
        assertEquals("https://example.test/mbappe.png", alert.playerPhoto)
        assertEquals("فينيسيوس جونيور", alert.partner)
        assertTrue(alert.detail!!.contains("صناعة: فينيسيوس جونيور"))
    }

    @Test
    fun finished_match_two_hours_ago_has_no_pre_match_or_after_text() {
        val match = fixture(
            gameId = "400", kickoff = "2026-12-18T16:00:00+02:00",
            status = "finished", homeScore = 3, awayScore = 1,
        )
        val alerts = IslandCore.alerts(
            now = now, nowMs = nowMs, fixtures = listOf(match), ticks = emptyList(),
            prayer = null, weather = null, events = null, weatherUntil = 0L,
            favorites = favorites, store = MemoryIslandStore(), scoreMemory = HashMap(), zone = cairo,
        )
        val forbidden = setOf(
            IslandKind.PRE_MATCH, IslandKind.LINEUP, IslandKind.FAVORITE_MATCH,
            IslandKind.KICKOFF, IslandKind.LIVE,
        )
        assertTrue(alerts.none { it.kind in forbidden })
        assertTrue(alerts.none { it.title.contains("بعد") })
        assertTrue(alerts.none { it.detail.orEmpty().contains("بعد") })
        assertTrue(alerts.any { it.kind == IslandKind.FULL_TIME })
    }

    @Test
    fun live_match_has_red_minute_and_no_stuck_kickoff() {
        val match = fixture(
            gameId = "500", kickoff = "2026-12-18T17:00:00+02:00",
            homeScore = 2, awayScore = 1,
        )
        val alerts = IslandCore.alerts(
            now = now, nowMs = nowMs, fixtures = listOf(match),
            ticks = listOf(tick(gameId = 500L, minute = 67, homeScore = 2, awayScore = 1)),
            prayer = null, weather = null, events = null, weatherUntil = 0L,
            favorites = favorites, store = MemoryIslandStore(), scoreMemory = HashMap(), zone = cairo,
        )
        assertTrue(alerts.none { it.kind == IslandKind.KICKOFF })
        val live = alerts.firstOrNull { it.kind == IslandKind.LIVE }
        assertNotNull(live)
        assertTrue(live!!.title.contains("د 67"))
        assertTrue(live.title.contains("2 - 1"))
        assertEquals("🔴", live.icon)
    }

    @Test
    fun halftime_has_no_duplicate_live_alert() {
        val match = fixture(
            gameId = "600", kickoff = "2026-12-18T17:00:00+02:00",
            homeScore = 1, awayScore = 0,
        )
        val alerts = IslandCore.alerts(
            now = now, nowMs = nowMs, fixtures = listOf(match),
            ticks = listOf(tick(gameId = 600L, statusText = "Halftime", minute = 45, homeScore = 1, awayScore = 0)),
            prayer = null, weather = null, events = null, weatherUntil = 0L,
            favorites = favorites, store = MemoryIslandStore(), scoreMemory = HashMap(), zone = cairo,
        )
        assertTrue(alerts.any { it.kind == IslandKind.HALF_TIME })
        assertTrue(alerts.none { it.kind == IslandKind.LIVE })
    }

    @Test
    fun egyptian_ahly_not_confused_with_saudi_ahly() {
        val jeddah = fixture(
            gameId = "700", home = "Al Ahli", away = "Al Ittihad",
            homeAr = "أهلي جدة", awayAr = "الاتحاد", competition = "الدوري السعودي",
            kickoff = "2026-12-18T20:00:00+02:00",
        )
        assertFalse(IslandCore.favoriteInFixture("الأهلي", jeddah))
        val egypt = fixture(
            gameId = "701", home = "Al Ahly", away = "Zamalek",
            homeAr = "الأهلي", awayAr = "الزمالك", competition = "الدوري المصري",
            kickoff = "2026-12-18T20:00:00+02:00",
        )
        assertTrue(IslandCore.favoriteInFixture("الأهلي", egypt))
    }

    @Test
    fun match_events_parser_builds_player_and_assist_photos() {
        val json = """
            {
              "game": {
                "id": 555,
                "statusGroup": 3,
                "statusText": "2nd Half",
                "gameTime": 67,
                "homeCompetitor": {"id": 10, "name": "Home", "score": 1},
                "awayCompetitor": {"id": 20, "name": "Away", "score": 0},
                "members": [
                  {"id": 1001, "athleteId": 50001, "name": "Scorer One", "jerseyNumber": 9},
                  {"id": 1002, "athleteId": 50002, "name": "Assist One", "jerseyNumber": 10}
                ],
                "events": [
                  {
                    "order": 1, "competitorId": 10, "gameTime": 66, "addedTime": 0,
                    "playerId": 1001, "extraPlayers": [1002],
                    "eventType": {"id": 1, "name": "Goal", "subTypeName": "Field Goal"}
                  }
                ]
              }
            }
        """.trimIndent()
        val feed = MatchEventsRepository.parse(json, "555")
        assertNotNull(feed)
        assertEquals("555", feed!!.gameId)
        assertEquals(1, feed.events.size)
        val goal = feed.events.first()
        assertEquals(MatchEventKind.GOAL, goal.kind)
        assertEquals(MatchEventSide.HOME, goal.side)
        assertEquals("Scorer One", goal.player)
        assertEquals("Assist One", goal.partner)
        assertEquals("https://imagecache.365scores.com/image/upload/v8/Athletes/50001", goal.playerPhoto)
        assertEquals("https://imagecache.365scores.com/image/upload/v8/Athletes/50002", goal.partnerPhoto)
    }

    @Test
    fun finished_match_without_score_shows_x_not_dash() {
        val match = fixture(
            gameId = "800", kickoff = "2026-12-18T16:00:00+02:00",
            status = "finished", homeScore = null, awayScore = null,
        )
        val alerts = IslandCore.alerts(
            now = now, nowMs = nowMs, fixtures = listOf(match), ticks = emptyList(),
            prayer = null, weather = null, events = null, weatherUntil = 0L,
            favorites = favorites, store = MemoryIslandStore(), scoreMemory = HashMap(), zone = cairo,
        )
        val ft = alerts.firstOrNull { it.kind == IslandKind.FULL_TIME }
        assertNotNull(ft)
        assertFalse(ft!!.title.contains("-"))
        assertTrue(ft.title.contains("×"))
        assertTrue(ft.title.contains("ريال مدريد"))
        assertTrue(ft.title.contains("برشلونة"))
    }

    @Test
    fun match_events_parser_goal_without_assist_has_null_partner_photo() {
        val json = """
            {
              "game": {
                "id": 556,
                "statusGroup": 3,
                "statusText": "2nd Half",
                "gameTime": 67,
                "homeCompetitor": {"id": 10, "name": "Home", "score": 1},
                "awayCompetitor": {"id": 20, "name": "Away", "score": 0},
                "members": [
                  {"id": 1001, "athleteId": 50001, "name": "Scorer One"}
                ],
                "events": [
                  {
                    "order": 1, "competitorId": 10, "gameTime": 66,
                    "playerId": 1001,
                    "eventType": {"id": 1, "name": "Goal", "subTypeName": "Penalty"}
                  }
                ]
              }
            }
        """.trimIndent()
        val feed = MatchEventsRepository.parse(json, "556")
        val goal = feed!!.events.first()
        assertEquals("Scorer One", goal.player)
        assertNull(goal.partner)
        assertNull(goal.partnerPhoto)
        assertEquals("https://imagecache.365scores.com/image/upload/v8/Athletes/50001", goal.playerPhoto)
    }
}

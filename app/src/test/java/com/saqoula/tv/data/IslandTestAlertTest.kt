package com.saqoula.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandTestAlertTest {

    @Test
    fun test_alert_lasts_45_seconds_with_player_assist_and_red_minute() {
        val now = 1_800_000_000_000L
        IslandTestAlert.start(now)
        assertTrue(IslandTestAlert.active(now))
        assertTrue(IslandTestAlert.active(now + 44_999L))
        assertFalse(IslandTestAlert.active(now + 45_000L))
        assertEquals(45_000L, IslandTestAlert.remainingMs(now))
        assertEquals(1_000L, IslandTestAlert.remainingMs(now + 44_000L))

        val alerts = IslandTestAlert.alerts(now + 1_000L)
        assertEquals(1, alerts.size)
        val alert = alerts.first()
        assertEquals(IslandKind.GOAL, alert.kind)
        assertTrue(alert.title.contains("هدف"))
        assertTrue(alert.title.contains("🔴"))
        assertTrue(alert.title.contains("د 67"))
        assertNotNull(alert.detail)
        assertTrue(alert.detail!!.contains("صناعة"))
        assertNotNull(alert.player)
        assertFalse(alert.playerPhoto.isNullOrBlank())
        assertNotNull(alert.partner)
        assertFalse(alert.partnerPhoto.isNullOrBlank())
        assertEquals(now + 45_000L, alert.holdUntil)
        IslandTestAlert.stop()
    }

    @Test
    fun test_alert_disappears_after_45_seconds_and_stops_on_demand() {
        val now = 1_800_000_000_000L
        IslandTestAlert.start(now)
        assertTrue(IslandTestAlert.alerts(now + 44_000L).isNotEmpty())
        assertTrue(IslandTestAlert.alerts(now + 45_000L).isEmpty())
        IslandTestAlert.start(now)
        IslandTestAlert.stop()
        assertTrue(IslandTestAlert.alerts(now).isEmpty())
    }

    @Test
    fun test_alert_holds_45_seconds_in_presenter_then_hides() {
        val now = 1_800_000_000_000L
        IslandTestAlert.start(now)
        val presenter = IslandPresenter()
        presenter.update(IslandTestAlert.alerts(now), now, 6_000L)
        assertTrue(presenter.visible)
        assertEquals("test_goal", presenter.current?.id)
        presenter.update(IslandTestAlert.alerts(now + 30_000L), now + 30_000L, 6_000L)
        assertTrue(presenter.visible)
        presenter.update(IslandTestAlert.alerts(now + 46_000L), now + 46_000L, 6_000L)
        assertFalse(presenter.visible)
        IslandTestAlert.stop()
    }
}

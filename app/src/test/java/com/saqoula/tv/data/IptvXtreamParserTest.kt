package com.saqoula.tv.data

import java.io.StringReader
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.90.30: اختبار قارئ get_live_streams اللي بيقرا array عنصر عنصر من غير تحميل الرد كله. */
class IptvXtreamParserTest {

    @Test
    fun readsArrayItemsIncrementally() {
        val items = ArrayList<JSONObject>()
        val ok = XtreamSource.parseJsonArray(
            reader = StringReader(
                """[{"stream_id":"1","name":"BEIN SPORT TOD 1 RAW"},{"stream_id":"2","name":"قناة {اختبار} [x] \"جوجل\""}]"""
            ),
            onItem = { items.add(it) },
        )
        assertTrue(ok)
        assertEquals(2, items.size)
        assertEquals("BEIN SPORT TOD 1 RAW", items[0].getString("name"))
        assertEquals("قناة {اختبار} [x] \"جوجل\"", items[1].getString("name"))
    }

    @Test
    fun readsWrappedDataArray() {
        val items = ArrayList<JSONObject>()
        val ok = XtreamSource.parseJsonArray(
            reader = StringReader("""{"data":[{"name":"A"},{"name":"B"}]}"""),
            onItem = { items.add(it) },
        )
        assertTrue(ok)
        assertEquals(listOf("A", "B"), items.map { it.getString("name") })
    }

    @Test
    fun rejectsBrokenResponse() {
        val items = ArrayList<JSONObject>()
        val ok = XtreamSource.parseJsonArray(
            reader = StringReader("""{"error":"bad"}"""),
            onItem = { items.add(it) },
        )
        assertFalse(ok)
        assertTrue(items.isEmpty())
    }
}

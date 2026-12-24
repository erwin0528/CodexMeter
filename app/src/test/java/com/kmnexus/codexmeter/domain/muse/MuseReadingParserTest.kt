package com.kmnexus.codexmeter.domain.muse

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class MuseReadingParserTest {
    private val now = Instant.parse("2026-12-22T01:30:00Z") // 台北 09:30
    private val taipei = ZoneId.of("Asia/Taipei")

    @Test
    fun `reads the agreed line`() {
        assertEquals(
            MuseReading(
                usedPercent = 53,
                resetAt = Instant.parse("2026-12-25T11:56:00Z"),
                checkedAt = Instant.parse("2026-12-22T01:00:00Z"),
                source = MuseReadingSource.Shared,
            ),
            accepted(shared("MQ1|53|2026-12-25T19:56+08:00|2026-12-22T09:00+08:00")),
        )
    }

    @Test
    fun `finds the last line inside a longer conversation`() {
        val text = """
            MQ1|40|2026-12-25T19:56+08:00|2026-12-22T08:00+08:00
            好的，最新的是：
            **MQ1 ｜ 53% ｜ 2026-12-25T19:56:00+08:00 ｜ 2026-12-22T01:00Z** 謝謝
        """.trimIndent()

        assertEquals(53, accepted(shared(text)).usedPercent)
    }

    @Test
    fun `explains why a shared text is refused`() {
        val reset = "2026-12-25T19:56+08:00"
        val checked = "2026-12-22T09:00+08:00"
        mapOf(
            "" to MuseRejection.NoReadingLine,
            "我這週用了 53%" to MuseRejection.NoReadingLine,
            "MQ1|已用百分比整數|重置時間|查詢時間" to MuseRejection.NoReadingLine,
            "MQ0|53|$reset|$checked" to MuseRejection.TestLine,
            "MQ2|53|$reset|$checked" to MuseRejection.UnsupportedVersion,
            "MQ1|101|$reset|$checked" to MuseRejection.InvalidPercent,
            "MQ1|99999999999|$reset|$checked" to MuseRejection.InvalidPercent,
            "MQ1|53|2026-13-45T19:56+08:00|$checked" to MuseRejection.InvalidTime,
            "MQ1|53|2026-12-25T19:56|$checked" to MuseRejection.InvalidTime,
            "MQ1|53|$checked|$reset" to MuseRejection.InvalidTime,
            "MQ1|53|$reset|2026-12-22T10:00+08:00" to MuseRejection.CheckedInFuture,
            "MQ1|53|2026-12-22T09:10+08:00|$checked" to MuseRejection.AlreadyReset,
            "MQ1|53|2027-01-25T19:56+08:00|$checked" to MuseRejection.ResetTooFar,
        ).forEach { (text, reason) ->
            assertEquals(text, MuseParseResult.Rejected(reason), shared(text))
        }
    }

    @Test
    fun `manual entry uses the phone time zone and the time of entry`() {
        assertEquals(
            MuseReading(0, Instant.parse("2026-12-25T11:56:00Z"), now, MuseReadingSource.Manual),
            accepted(manual("0", "12/25", "19:56")),
        )
        assertEquals(100, accepted(manual(" 100% ", "12月25日", "19：56")).usedPercent)
    }

    @Test
    fun `manual entry crosses the new year`() {
        val yearEnd = Instant.parse("2026-12-29T04:00:00Z")

        val reading = accepted(MuseReadingParser.parseManual("5", "1/1", "19:56", yearEnd, taipei))

        assertEquals(Instant.parse("2027-01-01T11:56:00Z"), reading.resetAt)
    }

    @Test
    fun `manual entry refuses values it cannot read`() {
        assertEquals(MuseParseResult.Rejected(MuseRejection.InvalidPercent), manual("5.5", "12/25", "19:56"))
        assertEquals(MuseParseResult.Rejected(MuseRejection.InvalidTime), manual("5", "", "19:56"))
        assertEquals(MuseParseResult.Rejected(MuseRejection.InvalidTime), manual("5", "2/30", "19:56"))
        assertEquals(MuseParseResult.Rejected(MuseRejection.InvalidTime), manual("5", "12/25", "25:00"))
        assertEquals(MuseParseResult.Rejected(MuseRejection.ResetTooFar), manual("5", "12/21", "19:56"))
    }

    private fun shared(text: String) = MuseReadingParser.parseShared(text, now)

    private fun manual(percent: String, date: String, time: String) =
        MuseReadingParser.parseManual(percent, date, time, now, taipei)

    private fun accepted(result: MuseParseResult) = (result as MuseParseResult.Accepted).reading
}

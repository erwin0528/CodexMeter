package com.kmnexus.codexmeter.data.status

import com.kmnexus.codexmeter.domain.status.ServiceStatus
import com.kmnexus.codexmeter.domain.status.ServiceStatusLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatusPageServiceStatusReaderTest {

    private fun body(indicator: String) = """
        {"page":{"id":"x","name":"Claude","url":"https://status.claude.com","updated_at":"2026-12-14T00:00:00Z"},
         "status":{"indicator":"$indicator","description":"Partial System Outage"}}
    """.trimIndent()

    @Test
    fun `maps every statuspage indicator`() {
        assertEquals(ServiceStatusLevel.Operational, StatusPageServiceStatusReader.parseStatusPage(body("none"))?.level)
        assertEquals(ServiceStatusLevel.Minor, StatusPageServiceStatusReader.parseStatusPage(body("minor"))?.level)
        assertEquals(ServiceStatusLevel.Major, StatusPageServiceStatusReader.parseStatusPage(body("major"))?.level)
        assertEquals(
            ServiceStatusLevel.Critical,
            StatusPageServiceStatusReader.parseStatusPage(body("critical"))?.level,
        )
    }

    @Test
    fun `keeps the status page description`() {
        assertEquals(
            ServiceStatus(ServiceStatusLevel.Major, "Partial System Outage"),
            StatusPageServiceStatusReader.parseStatusPage(body("major")),
        )
    }

    @Test
    fun `unknown indicator or broken json gives no status`() {
        assertNull(StatusPageServiceStatusReader.parseStatusPage(body("maintenance")))
        assertNull(StatusPageServiceStatusReader.parseStatusPage("<html>oops</html>"))
        assertNull(StatusPageServiceStatusReader.parseStatusPage("{}"))
    }
}

package com.pixelwebdev.pulse

import com.pixelwebdev.pulse.domain.DriveUpload
import com.pixelwebdev.pulse.domain.StrapStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DriveUploadTest {
    private val today = LocalDate.of(2026, 12, 14)

    @Test
    fun fileNameMatchesTheLocalDailyCsv() {
        assertEquals("pulse-2026-12-14.csv", DriveUpload.fileName(today))
    }

    @Test
    fun todayIsIncludedSoTheSameDriveFileIsUpdated() {
        val days = listOf(LocalDate.of(2026, 12, 13), today)
        assertEquals(days, DriveUpload.daysToUpload(today, days, emptySet()))
        val marked = DriveUpload.markUploaded(today, days, emptySet())
        assertFalse(today in marked)
        assertEquals(listOf(today), DriveUpload.daysToUpload(today, days, marked))
    }

    @Test
    fun folderAndUrlAreCheckedBeforeAnythingIsSent() {
        assertNull(DriveUpload.folderError(""))
        assertNull(DriveUpload.folderError("PULSE"))
        assertEquals("Use a single Drive folder name", DriveUpload.folderError("Docs/PULSE"))
        assertEquals("PULSE", DriveUpload.folderName("  "))
        assertNull(DriveUpload.urlError("https://script.google.com/macros/s/abc/exec"))
        assertEquals("Web app URL must be https", DriveUpload.urlError("http://script.google.com/macros/s/abc/exec"))
        assertEquals("Web app URL must be a Google Apps Script address", DriveUpload.urlError("https://example.com/exec"))
        assertEquals("Web app URL is required", DriveUpload.urlError("  "))
    }

    @Test
    fun payloadEscapesAndDoesNotTreatNumbersAsFormulas() {
        val body = DriveUpload.payload("a\"b", "PULSE", "pulse-2026-12-14.csv", "bpm\n72", probe = false)
        assertTrue(body.contains("\"token\":\"a\\\"b\""))
        assertTrue(body.contains("\"csv\":\"bpm\\n72\""))
        assertTrue(body.contains("\"probe\":false"))
        assertTrue(DriveUpload.responseOk("{\n  \"ok\": true\n}"))
        assertEquals("unauthorized", DriveUpload.responseError("{\"ok\":false,\"error\":\"unauthorized\"}"))
        assertFalse(DriveUpload.shouldRetry(200, "unauthorized"))
        assertTrue(DriveUpload.shouldRetry(0, null))
    }

    @Test
    fun signalAndReadingAgeComeFromLiveValues() {
        assertEquals("Strong", StrapStatus.signalLabel(-70))
        assertEquals(3, StrapStatus.signalBars(-70))
        assertEquals("Unknown", StrapStatus.signalLabel(null))
        assertEquals(0, StrapStatus.signalBars(null))
        assertEquals("Unknown", StrapStatus.batteryWord(null))
        assertEquals("Good", StrapStatus.batteryWord(78))
        assertEquals("Last reading just now", StrapStatus.readingAge(10_000, 8_000))
        assertEquals("No reading yet", StrapStatus.readingAge(10_000, null))
        assertEquals("Session time 6 h 12 m", StrapStatus.sessionLabel(6 * 3600 + 12 * 60))
    }
}

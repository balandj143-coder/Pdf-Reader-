package com.example

import com.example.studio.cloud.CloudEndpointValidator
import com.example.studio.data.formatByteSize
import com.example.studio.i18n.AppLanguage
import com.example.studio.i18n.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `cloud endpoint validator enforces https and blocks private hosts`() {
        assertTrue(CloudEndpointValidator.validateHttpsUrl("https://cloud.rjacademy.org/api").isSuccess)
        assertTrue(CloudEndpointValidator.validateHttpsUrl("http://cloud.rjacademy.org/api").isFailure)
        assertTrue(CloudEndpointValidator.validateHttpsUrl("https://127.0.0.1/api").isFailure)
        assertTrue(CloudEndpointValidator.validateHttpsUrl("https://localhost/api").isFailure)
        assertTrue(CloudEndpointValidator.validateHttpsUrl("https://192.168.1.10/api").isFailure)
    }

    @Test
    fun `bilingual strings provide English and Hindi studio titles`() {
        val en = stringsFor(AppLanguage.ENGLISH)
        val hi = stringsFor(AppLanguage.HINDI)
        assertEquals("RJ Smart Teaching Studio", en.appTitle)
        assertEquals("RJ स्मार्ट टीचिंग स्टूडियो", hi.appTitle)
    }

    @Test
    fun `byte size formatting works across units`() {
        assertEquals("0 B", formatByteSize(0L))
        assertEquals("512 B", formatByteSize(512L))
        assertEquals("1.50 GB", formatByteSize(1_610_612_736L))
    }
}

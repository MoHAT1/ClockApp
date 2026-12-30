package com.clockapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class IpLocationDetectorTest {

    @Test
    fun parsesIpWhoIsNestedTimezoneAndMatchesNearestArabicCatalogCity() {
        val raw = """
            {
              "success": true,
              "city": "Najaf",
              "latitude": 32.001,
              "longitude": 44.320,
              "timezone": {
                "id": "Asia/Baghdad"
              }
            }
        """.trimIndent()

        val detected = IpLocationParser.parseResponse(raw)
        assertNotNull(detected)
        assertEquals("iq_najaf", detected!!.matchedCatalogCity?.id)
        assertEquals("النجف الأشرف", detected.cityName)
        assertEquals("Asia/Baghdad", detected.timezoneId)
    }

    @Test
    fun parsesFlatIpApiResponseAndUsesCustomCoordinatesWhenFarFromCatalog() {
        val raw = """
            {
              "city": "Reykjavik",
              "latitude": 64.1466,
              "longitude": -21.9426,
              "timezone": "Atlantic/Reykjavik"
            }
        """.trimIndent()

        val detected = IpLocationParser.parseResponse(raw)
        assertNotNull(detected)
        assertNull(detected!!.matchedCatalogCity)
        assertEquals("Reykjavik", detected.cityName)
        assertEquals("Atlantic/Reykjavik", detected.timezoneId)
        assertEquals(64.1466, detected.latitude, 0.0001)
    }

    @Test
    fun rejectsMalformedOrOutOfRangeResponsesGracefully() {
        assertNull(IpLocationParser.parseResponse(""))
        assertNull(IpLocationParser.parseResponse("{bad json"))
        assertNull(IpLocationParser.parseResponse("""{"latitude": 999.0, "longitude": 10.0}"""))
    }
}

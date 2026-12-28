package com.example

import com.example.data.DocumentTypeOption
import com.example.data.RideTier
import com.example.data.SheRoadCatalog
import com.example.ui.verification.LivenessChallenges
import com.example.util.RoutePoint
import com.example.util.buildFallbackRoute
import com.example.util.calculateHaversineKm
import com.example.util.decodePolyline
import com.example.util.formatCoordinatesLabel
import com.example.util.isValidCoordinate
import com.example.util.isValidSmsOtpCode
import com.example.util.normalizeE164PhoneNumber
import com.example.viewmodel.ActiveRideState
import com.example.viewmodel.SavedCardAlias
import com.example.viewmodel.WalletUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SheRoadLogicTest {

    @Test
    fun activeRideFare_matchesTierFormula() {
        val state = ActiveRideState(
            distanceKm = 4.0,
            selectedTier = RideTier.EXPRESS
        )
        // 42.0 base + 11.5 * 4.0 = 88.0
        assertEquals(88.0, state.estimatedFare, 0.01)

        val confortState = state.copy(selectedTier = RideTier.CONFORT)
        // 58.0 base + 14.5 * 4.0 = 116.0
        assertEquals(116.0, confortState.estimatedFare, 0.01)
    }

    @Test
    fun rideTiers_haveValidPositivePricingAndSeats() {
        RideTier.entries.forEach { tier ->
            assertTrue(tier.baseFare > 0.0)
            assertTrue(tier.perKm > 0.0)
            assertTrue(tier.seats >= 1)
            assertTrue(tier.etaMin >= 1)
        }
    }

    @Test
    fun documentTypes_andLivenessChallenges_arePopulated() {
        assertEquals(4, DocumentTypeOption.entries.size)
        assertTrue(LivenessChallenges.prompts.size >= 3)
        assertTrue(LivenessChallenges.prompts.all { it.isNotBlank() })
    }

    @Test
    fun activeRideFare_appliesExtraStopAndCouponDiscount() {
        val base = ActiveRideState(
            distanceKm = 4.0,
            selectedTier = RideTier.EXPRESS,
            extraStop = "Farmacia San Pablo"
        )
        // 42.0 + 11.5 * 4.0 + 18.0 stop = 106.0
        assertEquals(106.0, base.rawFare, 0.01)
        assertEquals(106.0, base.estimatedFare, 0.01)

        val discounted = base.copy(couponCode = "SHEROAD20", couponDiscountPercent = 20)
        // 106.0 * 0.8 = 84.8
        assertEquals(106.0, discounted.rawFare, 0.01)
        assertEquals(84.8, discounted.estimatedFare, 0.01)

        val clamped = base.copy(couponDiscountPercent = 90)
        // Clamped to 50% max discount -> 53.0
        assertEquals(53.0, clamped.estimatedFare, 0.01)
    }

    @Test
    fun gpsFormat_andWalletAliasSelection_workAsExpected() {
        assertEquals("GPS 19.4326, -99.1332", formatCoordinatesLabel(19.432608, -99.133209))

        val cardA = SavedCardAlias("a", "Visa", "1234", "Personal")
        val cardB = SavedCardAlias("b", "Mastercard", "9876", "Trabajo")
        val wallet = WalletUiState(balanceMxn = 250.0, cards = listOf(cardA, cardB), selectedCardId = "b")
        assertEquals(cardB, wallet.selectedCard)

        val fallback = wallet.copy(selectedCardId = "missing")
        assertEquals(cardA, fallback.selectedCard)

        val empty = wallet.copy(cards = emptyList(), selectedCardId = null)
        assertNull(empty.selectedCard)

        val ride = ActiveRideState(routeDeviationDetected = true)
        assertTrue(ride.routeDeviationDetected)
        assertFalse(ride.routeDeviationResolved)
    }

    @Test
    fun haversineDistance_computesReasonableKilometers() {
        // Zócalo CDMX to Ángel de la Independencia (~3.7 km)
        val km = calculateHaversineKm(19.4326, -99.1332, 19.4270, -99.1677)
        assertTrue("Expected ~3.7 km, got $km", km in 3.2..4.2)

        // Same coordinate -> 0 km
        assertEquals(0.0, calculateHaversineKm(19.4326, -99.1332, 19.4326, -99.1332), 0.001)
    }

    @Test
    fun polylineDecoder_andFallbackRoute_workCorrectly() {
        // Canonical Google polyline example: (38.5,-120.2), (40.7,-120.95), (43.252,-126.453)
        val decoded = decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, decoded.size)
        assertEquals(38.5, decoded[0].latitude, 0.001)
        assertEquals(-120.2, decoded[0].longitude, 0.001)
        assertEquals(43.252, decoded[2].latitude, 0.001)
        assertEquals(-126.453, decoded[2].longitude, 0.001)

        assertTrue(decodePolyline("").isEmpty())

        val fallback = buildFallbackRoute(
            listOf(
                RoutePoint(19.4326, -99.1332),
                RoutePoint(19.4270, -99.1677)
            )
        )
        assertFalse(fallback.isStreetRoute)
        assertTrue("Expected road distance > 4 km, got ${fallback.distanceKm}", fallback.distanceKm in 4.0..5.8)
        assertTrue(fallback.durationMin >= 5)
    }

    @Test
    fun coordinateValidation_andQuickDestinationCoords_areValid() {
        assertFalse(isValidCoordinate(0.0, 0.0))
        assertFalse(isValidCoordinate(Double.NaN, -99.1))
        assertFalse(isValidCoordinate(95.0, -99.1))
        assertTrue(isValidCoordinate(19.4270, -99.1677))

        SheRoadCatalog.quickDestinations.forEach { (name, _) ->
            val coords = SheRoadCatalog.quickDestinationCoords[name]
            assertTrue("Missing coordinates for $name", coords != null)
            assertTrue(isValidCoordinate(coords!!.first, coords.second))
        }
    }

    @Test
    fun phoneAuthValidation_normalizesE164_andChecksOtp() {
        assertEquals("+525512345678", normalizeE164PhoneNumber("+52", "55 1234-5678"))
        assertEquals("+14155550199", normalizeE164PhoneNumber("1", "(415) 555-0199"))
        assertNull(normalizeE164PhoneNumber("", "5512345678"))
        assertNull(normalizeE164PhoneNumber("+52", "12345"))
        assertNull(normalizeE164PhoneNumber("+5212", "5512345678"))

        assertTrue(isValidSmsOtpCode("123456"))
        assertTrue(isValidSmsOtpCode(" 009876 "))
        assertFalse(isValidSmsOtpCode("12345"))
        assertFalse(isValidSmsOtpCode("1234567"))
        assertFalse(isValidSmsOtpCode("12ab56"))
    }
}

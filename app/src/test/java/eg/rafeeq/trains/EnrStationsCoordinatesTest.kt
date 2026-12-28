package eg.rafeeq.trains

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The station catalogue is the one source of the numbers the sources sentences show.
 *
 * The defect this exists for: «إحداثيات ٢٥ من ٣٩ محطة» was a number a person read and could not check. A number the
 * screen shows has to come from the data at render time, and the flag has to mean what it says — a station marked
 * verified with no lat/lng would let the sentence claim a pin that does not exist, which is the same untruth as
 * typing the number by hand.
 */
class EnrStationsCoordinatesTest {

    @Test fun everyFlaggedStationCarriesItsOwnCoordinates() {
        val lying = EnrStations.ALL.filter { it.hasVerifiedCoordinates && (it.latitude == null || it.longitude == null) }
        assertTrue("flagged verified with no lat/lng: ${lying.map { it.ar }}", lying.isEmpty())
    }

    @Test fun noStationCarriesCoordinatesItIsNotFlaggedFor() {
        val hidden = EnrStations.ALL.filter { !it.hasVerifiedCoordinates && it.latitude != null && it.longitude != null }
        assertTrue("has coordinates but is not flagged: ${hidden.map { it.ar }}", hidden.isEmpty())
    }

    @Test fun theNumberTheSentencesShowIsCountedFromTheCatalogue() {
        assertEquals(EnrStations.ALL.count { it.hasVerifiedCoordinates && it.latitude != null && it.longitude != null }, EnrStations.WITH_COORDINATES)
        assertEquals(EnrStations.ALL.size, EnrStations.TOTAL)
        assertTrue(EnrStations.WITH_COORDINATES in 1 until EnrStations.TOTAL)
    }
}

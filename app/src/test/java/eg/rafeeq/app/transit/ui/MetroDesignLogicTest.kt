package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.transit.Interchange
import eg.rafeeq.app.transit.MetroFare
import eg.rafeeq.app.transit.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetroDesignLogicTest {

    @Test
    fun missingIndividualTimeUsesOwnerApprovedWording() {
        assertEquals(
            "غير معلن",
            MetroDesignLogic.timeText(null),
        )

        assertEquals(
            "غير معلن",
            MetroDesignLogic.timeText(""),
        )

        assertEquals(
            "غير معلن",
            MetroDesignLogic.timeText("   "),
        )
    }

    @Test
    fun missingTimeNeverUsesRailwayDashFallback() {
        val missing = MetroDesignLogic.timeText(null)

        assertFalse(missing == "—")
        assertFalse(missing == "-")
        assertFalse(missing == "--:--")
        assertFalse(missing.isBlank())
    }

    @Test
    fun completeMissingRowShowsOnePublishedMessage() {
        val result = MetroDesignLogic.times(
            arrival = null,
            departure = null,
            first = false,
            last = false,
        )

        assertEquals(
            "المواعيد مش منشورة",
            result.message,
        )

        assertNull(result.arrival)
        assertNull(result.departure)
    }

    @Test
    fun blankTimesAreAlsoUnpublished() {
        val result = MetroDesignLogic.times(
            arrival = " ",
            departure = "",
            first = false,
            last = false,
        )

        assertEquals(
            MetroDesignLogic.UNPUBLISHED_ROW,
            result.message,
        )

        assertNull(result.arrival)
        assertNull(result.departure)
    }

    @Test
    fun firstStationWithoutDepartureUsesUnpublishedRow() {
        val result = MetroDesignLogic.times(
            arrival = null,
            departure = null,
            first = true,
            last = false,
        )

        assertEquals(
            MetroDesignLogic.UNPUBLISHED_ROW,
            result.message,
        )

        assertNull(result.arrival)
        assertNull(result.departure)
    }

    @Test
    fun lastStationWithoutArrivalUsesUnpublishedRow() {
        val result = MetroDesignLogic.times(
            arrival = null,
            departure = null,
            first = false,
            last = true,
        )

        assertEquals(
            MetroDesignLogic.UNPUBLISHED_ROW,
            result.message,
        )

        assertNull(result.arrival)
        assertNull(result.departure)
    }

    @Test
    fun arrivalOnlyKeepsValueAndMarksMissingDeparture() {
        val suppliedValue = "وقت الوصول المنشور"

        val result = MetroDesignLogic.times(
            arrival = suppliedValue,
            departure = null,
            first = false,
            last = false,
        )

        assertEquals(suppliedValue, result.arrival)
        assertEquals("غير معلن", result.departure)
        assertNull(result.message)
    }

    @Test
    fun departureOnlyKeepsValueAndMarksMissingArrival() {
        val suppliedValue = "وقت القيام المنشور"

        val result = MetroDesignLogic.times(
            arrival = null,
            departure = suppliedValue,
            first = false,
            last = false,
        )

        assertEquals("غير معلن", result.arrival)
        assertEquals(suppliedValue, result.departure)
        assertNull(result.message)
    }

    @Test
    fun firstStationDoesNotPrintArrival() {
        val result = MetroDesignLogic.times(
            arrival = "وقت الوصول المنشور",
            departure = "وقت القيام المنشور",
            first = true,
            last = false,
        )

        assertNull(result.arrival)
        assertEquals("وقت القيام المنشور", result.departure)
        assertNull(result.message)
    }

    @Test
    fun lastStationDoesNotPrintDeparture() {
        val result = MetroDesignLogic.times(
            arrival = "وقت الوصول المنشور",
            departure = "وقت القيام المنشور",
            first = false,
            last = true,
        )

        assertEquals("وقت الوصول المنشور", result.arrival)
        assertNull(result.departure)
        assertNull(result.message)
    }

    @Test
    fun stationSequenceIsNotSortedAlphabetically() {
        val sequence = listOf(
            "المعادي",
            "جمال عبد الناصر",
            "الاستاد",
        )

        val rows = MetroDesignLogic.lineRows(
            stations = sequence,
            line = "line1",
        )

        assertEquals(
            sequence,
            rows.map { it.station },
        )
    }

    @Test
    fun reversedInputStaysReversed() {
        val sequence = listOf(
            "المعادي",
            "جمال عبد الناصر",
            "الاستاد",
        ).reversed()

        val rows = MetroDesignLogic.lineRows(
            stations = sequence,
            line = "line3",
        )

        assertEquals(
            sequence,
            rows.map { it.station },
        )

        assertTrue(rows.first().first)
        assertFalse(rows.first().last)

        assertFalse(rows.last().first)
        assertTrue(rows.last().last)
    }

    @Test
    fun intermediateStationHasNeitherEndpointFlag() {
        val rows = MetroDesignLogic.stationRows(
            steps = listOf(
                Step("المعادي", "line1"),
                Step("جمال عبد الناصر", "line1"),
                Step("الاستاد", "line3"),
            ),
            interchanges = emptyList(),
        )

        assertFalse(rows[1].first)
        assertFalse(rows[1].last)
    }

    @Test
    fun interchangeAppearsExactlyOnce() {
        val change = Interchange(
            station = "جمال عبد الناصر",
            from = "line1",
            to = "line3",
        )

        val steps = listOf(
            Step("المعادي", "line1"),
            Step("جمال عبد الناصر", "line1"),
            Step("الاستاد", "line3"),
        )

        val rows = MetroDesignLogic.stationRows(
            steps = steps,
            interchanges = listOf(change),
        )

        assertEquals(steps.size, rows.size)

        assertEquals(
            1,
            rows.count {
                it.station == "جمال عبد الناصر"
            },
        )

        assertEquals(
            1,
            rows.count {
                it.interchange != null
            },
        )

        assertEquals(change, rows[1].interchange)
        assertNull(rows.first().interchange)
        assertNull(rows.last().interchange)
    }

    @Test
    fun interchangeRequiresMatchingIncomingAndOutgoingLines() {
        val rows = MetroDesignLogic.stationRows(
            steps = listOf(
                Step("المعادي", "line1"),
                Step("جمال عبد الناصر", "line1"),
                Step("الاستاد", "line3"),
            ),
            interchanges = listOf(
                Interchange(
                    station = "جمال عبد الناصر",
                    from = "line3",
                    to = "line1",
                )
            ),
        )

        assertTrue(
            rows.all { it.interchange == null }
        )
    }

    @Test
    fun presentationDoesNotManufactureStationTimes() {
        val rows = MetroDesignLogic.stationRows(
            steps = listOf(
                Step("المعادي", "line1"),
                Step("جمال عبد الناصر", "line1"),
                Step("الاستاد", "line3"),
            ),
            interchanges = emptyList(),
        )

        rows.forEach { row ->
            assertNull(row.arrival)
            assertNull(row.departure)

            val times = MetroDesignLogic.times(
                arrival = row.arrival,
                departure = row.departure,
                first = row.first,
                last = row.last,
            )

            assertEquals(
                "المواعيد مش منشورة",
                times.message,
            )
        }
    }

    @Test
    fun emptyStationSequenceDoesNotCreateStations() {
        val rows = MetroDesignLogic.lineRows(
            stations = emptyList(),
            line = "line3",
        )

        assertTrue(rows.isEmpty())
    }

    @Test
    fun emptyMainAndBranchDoNotCreateRoutes() {
        val sequences = MetroDesignLogic.lineSequences(
            main = emptyList(),
            branch = emptyList(),
        )

        assertTrue(sequences.isEmpty())
    }

    @Test
    fun branchIsNotAppendedToMainLine() {
        val main = listOf("جمال عبد الناصر")
        val branch = listOf("الاستاد")

        val sequences = MetroDesignLogic.lineSequences(
            main = main,
            branch = branch,
        )

        assertEquals(2, sequences.size)
        assertEquals(main, sequences[0])
        assertEquals(branch, sequences[1])
    }

    @Test
    fun duplicateSequenceIsNotPrintedTwice() {
        val sequence = listOf("جمال عبد الناصر")

        val sequences = MetroDesignLogic.lineSequences(
            main = sequence,
            branch = sequence,
        )

        assertEquals(1, sequences.size)
        assertEquals(sequence, sequences.single())
    }

    @Test
    fun firstFareBoundaryIsPreserved() {
        assertEquals(10, MetroFare.fareForCount(9))
        assertEquals(12, MetroFare.fareForCount(10))
    }

    @Test
    fun secondFareBoundaryIsPreserved() {
        assertEquals(12, MetroFare.fareForCount(16))
        assertEquals(15, MetroFare.fareForCount(17))
    }

    @Test
    fun thirdFareBoundaryIsPreserved() {
        assertEquals(15, MetroFare.fareForCount(23))
        assertEquals(20, MetroFare.fareForCount(24))
    }

    @Test
    fun highestRecordedFareTierIsPreserved() {
        assertEquals(20, MetroFare.fareForCount(39))
    }

    @Test
    fun lineOneAndTwoKeepExistingFareCaution() {
        assertTrue(
            MetroFare.needsFareCaution(
                listOf("line1")
            )
        )

        assertTrue(
            MetroFare.needsFareCaution(
                listOf("line2")
            )
        )

        assertTrue(
            MetroFare.needsFareCaution(
                listOf("line1", "line3")
            )
        )
    }

    @Test
    fun lineThreeOnlyKeepsExistingFareTreatment() {
        assertFalse(
            MetroFare.needsFareCaution(
                listOf("line3")
            )
        )
    }

    @Test
    fun stationCountUsesTrainDesignArabicForms() {
        assertEquals(
            "محطة واحدة",
            MetroDesignLogic.stationCountText(1),
        )

        assertEquals(
            "محطتان",
            MetroDesignLogic.stationCountText(2),
        )

        assertEquals(
            "3 محطات",
            MetroDesignLogic.stationCountText(3),
        )

        assertEquals(
            "10 محطات",
            MetroDesignLogic.stationCountText(10),
        )

        assertEquals(
            "17 محطة",
            MetroDesignLogic.stationCountText(17),
        )
    }
}

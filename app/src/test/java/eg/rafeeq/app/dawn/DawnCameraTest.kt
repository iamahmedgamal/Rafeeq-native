package eg.rafeeq.app.dawn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The camera path, proven without a phone.
 *
 * Everything between "the sensor hands over YUV bytes" and "the matcher gets a 192 px ARGB
 * frame" is pure arithmetic, so it runs here: strides, chroma subsampling, odd sizes, the
 * quarter turn, the shrink. What cannot run here is named at the bottom of this file, and it is
 * a short list: the sensor's own byte layout, the permission dialog, the torch, and whether a
 * real bathroom at Fajr has enough light for the fingerprint at all.
 *
 * The rule the last group defends: no frame, a broken frame, an exception or a deadline all end
 * in EMERGENCY. The user is never held in front of a ringing phone by this file.
 */
class DawnCameraTest {

    // ---------------------------------------------------------------- the camera, faked

    /**
     * One frame exactly as CameraX would hand it over: luma padded to a row stride, chroma
     * subsampled 2x2 and either planar (pixelStride 1) or interleaved the way almost every
     * device delivers it (pixelStride 2, U and V in one buffer).
     */
    private class Yuv(
        val y: ByteArray,
        val u: ByteArray,
        val v: ByteArray,
        val width: Int,
        val height: Int,
        val yRowStride: Int,
        val uvRowStride: Int,
        val uvPixelStride: Int,
    ) {
        fun argb(): DawnImage = DawnYuv.toArgb(
            y = y,
            u = u,
            v = v,
            width = width,
            height = height,
            yRowStride = yRowStride,
            yPixelStride = 1,
            uvRowStride = uvRowStride,
            uvPixelStride = uvPixelStride,
        )
    }

    private fun toYuv(img: DawnImage, rowPadding: Int = 0, interleaved: Boolean = true): Yuv {
        val w = img.width
        val h = img.height
        val cw = (w + 1) / 2
        val ch = (h + 1) / 2
        val yRowStride = w + rowPadding
        val uvPixelStride = if (interleaved) 2 else 1
        val uvRowStride = cw * uvPixelStride + rowPadding
        val y = ByteArray(yRowStride * h)
        val u = ByteArray(uvRowStride * ch)
        val v = ByteArray(uvRowStride * ch)
        for (row in 0 until h) for (col in 0 until w) {
            val p = img.argb[row * w + col]
            y[row * yRowStride + col] = encY(red(p), green(p), blue(p)).toByte()
        }
        for (row in 0 until ch) for (col in 0 until cw) {
            var rs = 0
            var gs = 0
            var bs = 0
            var n = 0
            for (dy in 0..1) for (dx in 0..1) {
                val x = (col * 2 + dx).coerceAtMost(w - 1)
                val yy = (row * 2 + dy).coerceAtMost(h - 1)
                val p = img.argb[yy * w + x]
                rs += red(p); gs += green(p); bs += blue(p); n++
            }
            val i = row * uvRowStride + col * uvPixelStride
            u[i] = encU(rs / n, gs / n, bs / n).toByte()
            v[i] = encV(rs / n, gs / n, bs / n).toByte()
        }
        return Yuv(y, u, v, w, h, yRowStride, uvRowStride, uvPixelStride)
    }

    private fun red(p: Int) = (p shr 16) and 0xFF
    private fun green(p: Int) = (p shr 8) and 0xFF
    private fun blue(p: Int) = p and 0xFF

    // BT.601 video range, the encoder side of what DawnYuv decodes.
    private fun encY(r: Int, g: Int, b: Int) = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255)
    private fun encU(r: Int, g: Int, b: Int) = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
    private fun encV(r: Int, g: Int, b: Int) = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)

    private fun assertClose(expected: Int, actual: Int, what: String) =
        assertTrue("$what: expected $expected, got $actual", kotlin.math.abs(expected - actual) <= 4)

    // ---------------------------------------------------------------- YUV -> ARGB

    @Test
    fun everyColourSurvivesTheRoundTrip() {
        // The colours the descriptor actually keys on: tiles, grout, a rug, a faucet, a wall.
        val colours = listOf(
            DawnImage.rgb(255, 255, 255),
            DawnImage.rgb(0, 0, 0),
            DawnImage.rgb(128, 128, 128),
            DawnImage.rgb(200, 198, 190),
            DawnImage.rgb(120, 30, 40),
            DawnImage.rgb(30, 70, 120),
            DawnImage.rgb(40, 90, 60),
        )
        for (c in colours) {
            val frame = DawnImage.solid(4, 4, c)
            val back = toYuv(frame).argb()
            assertClose(red(c), red(back.argb[5]), "red of $c")
            assertClose(green(c), green(back.argb[5]), "green of $c")
            assertClose(blue(c), blue(back.argb[5]), "blue of $c")
        }
    }

    @Test
    fun everyPixelIsDecodedNotJustTheFirst() {
        // A frame whose four quadrants are four different colours: a decoder that ignores the
        // row stride or the chroma subsampling reads the wrong quadrant and this fails.
        val w = 8
        val h = 8
        val px = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            px[y * w + x] = when {
                x < 4 && y < 4 -> DawnImage.rgb(220, 60, 50)
                x >= 4 && y < 4 -> DawnImage.rgb(40, 90, 200)
                x < 4 -> DawnImage.rgb(240, 236, 228)
                else -> DawnImage.rgb(30, 34, 30)
            }
        }
        val back = toYuv(DawnImage(w, h, px)).argb()
        assertClose(220, red(back.argb[1 * w + 1]), "top-left red")
        assertClose(200, blue(back.argb[1 * w + 6]), "top-right blue")
        assertClose(240, red(back.argb[6 * w + 1]), "bottom-left white")
        assertTrue("bottom-right must be dark", red(back.argb[6 * w + 6]) < 40)
    }

    @Test
    fun rowPaddingDoesNotShearTheFrame() {
        val scene = DawnTestScenes.placeA()
        val tight = toYuv(scene, rowPadding = 0)
        val padded = toYuv(scene, rowPadding = 13)
        assertEquals(padded.yRowStride, padded.width + 13)
        assertArrayEquals(tight.argb().argb, padded.argb().argb)
    }

    @Test
    fun interleavedAndPlanarChromaGiveTheSamePixels() {
        val scene = DawnTestScenes.placeB()
        val planar = toYuv(scene, interleaved = false)
        val interleaved = toYuv(scene, interleaved = true)
        assertEquals(1, planar.uvPixelStride)
        assertEquals(2, interleaved.uvPixelStride)
        assertArrayEquals(planar.argb().argb, interleaved.argb().argb)
    }

    @Test
    fun oddAndTinyFramesDecodeWithoutThrowing() {
        // CameraX gives 640x480, but a device is free to hand over anything, and a 1 px frame
        // must not crash the analyzer on the way to "unusable".
        for ((w, h) in listOf(1 to 1, 3 to 5, 5 to 3, 7 to 2, 2 to 7, 129 to 3)) {
            val img = DawnImage.solid(w, h, DawnImage.rgb(180, 180, 180))
            val back = toYuv(img).argb()
            assertEquals(w, back.width)
            assertEquals(h, back.height)
            assertEquals(w * h, back.argb.size)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun aTruncatedLumaPlaneIsRejected() {
        val frame = toYuv(DawnTestScenes.placeA())
        val short = frame.y.copyOf(frame.y.size / 2)
        DawnYuv.toArgb(
            short, frame.u, frame.v, frame.width, frame.height,
            frame.yRowStride, 1, frame.uvRowStride, frame.uvPixelStride,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun aZeroStrideIsRejected() {
        val frame = toYuv(DawnImage.solid(4, 4, DawnImage.rgb(90, 90, 90)))
        DawnYuv.toArgb(frame.y, frame.u, frame.v, 4, 4, 0, 1, frame.uvRowStride, frame.uvPixelStride)
    }

    private fun assertArrayEquals(expected: IntArray, actual: IntArray) {
        assertEquals("size", expected.size, actual.size)
        for (i in expected.indices) {
            if (expected[i] != actual[i]) {
                assertEquals("pixel $i", expected[i], actual[i])
            }
        }
    }

    // ---------------------------------------------------------------- the quarter turn

    private fun marked(w: Int, h: Int): DawnImage {
        // Every pixel is its own colour, so any wrong index shows up as a wrong pixel.
        val px = IntArray(w * h) { i -> DawnImage.rgb((i * 7) % 256, (i * 13) % 256, (i * 29) % 256) }
        return DawnImage(w, h, px)
    }

    @Test
    fun aQuarterTurnSwapsTheSidesAndMovesTheCorner() {
        val src = marked(4, 3)
        val out = DawnRotation.rotate(src, 90)
        assertEquals(3, out.width)
        assertEquals(4, out.height)
        // Top-left of the sensor frame is the top-right of the upright one, clockwise.
        assertEquals(src.argb[0], out.argb[0 * out.width + (out.width - 1)])
        // And the bottom-left of the sensor is the top-left of the upright frame.
        assertEquals(src.argb[(3 - 1) * 4 + 0], out.argb[0])
    }

    @Test
    fun aHalfTurnFlipsBothAxes() {
        val src = marked(4, 3)
        val out = DawnRotation.rotate(src, 180)
        assertEquals(4, out.width)
        assertEquals(3, out.height)
        assertEquals(src.argb[0], out.argb[(3 - 1) * 4 + (4 - 1)])
    }

    @Test
    fun threeQuarterTurnsIsOneTheOtherWay() {
        val src = marked(5, 2)
        val cw = DawnRotation.rotate(src, 270)
        val ccw = DawnRotation.rotate(src, -90)
        assertArrayEquals(cw.argb, ccw.argb)
        assertEquals(2, cw.width)
        assertEquals(5, cw.height)
    }

    @Test
    fun fourQuarterTurnsComeBackToTheStart() {
        val src = marked(6, 4)
        var img = src
        repeat(4) { img = DawnRotation.rotate(img, 90) }
        assertEquals(src.width, img.width)
        assertEquals(src.height, img.height)
        assertArrayEquals(src.argb, img.argb)
    }

    @Test
    fun aFlatFrameStaysFlat() {
        val src = DawnImage.solid(9, 7, DawnImage.rgb(198, 196, 190))
        for (d in listOf(0, 90, 180, 270)) {
            val out = DawnRotation.rotate(src, d)
            for (p in out.argb) assertEquals(DawnImage.rgb(198, 196, 190), p)
        }
    }

    @Test
    fun anOddAngleSnapsInsteadOfThrowing() {
        // CameraX only reports 0/90/180/270; anything else must not blow up mid-alarm.
        assertArrayEquals(
            DawnRotation.rotate(marked(4, 3), 90).argb,
            DawnRotation.rotate(marked(4, 3), 100).argb,
        )
        assertArrayEquals(
            DawnRotation.rotate(marked(4, 3), 0).argb,
            DawnRotation.rotate(marked(4, 3), 20).argb,
        )
        assertArrayEquals(
            DawnRotation.rotate(marked(4, 3), 270).argb,
            DawnRotation.rotate(marked(4, 3), -90).argb,
        )
        // 450 is 90 plus a full turn, not 270: the wrap is modulo 360, the snap is not.
        assertArrayEquals(
            DawnRotation.rotate(marked(4, 3), 90).argb,
            DawnRotation.rotate(marked(4, 3), 450).argb,
        )
    }

    // ---------------------------------------------------------------- the whole pipeline

    @Test
    fun theFrameIsShrunkTo192OnItsLongSideAndKeepsItsShape() {
        for ((w, h, outW, outH) in listOf(
            listOf(640, 480, 192, 144),
            listOf(480, 640, 144, 192),
            listOf(1920, 1080, 192, 108),
            listOf(300, 200, 192, 128),
            listOf(192, 192, 192, 192),
            listOf(96, 64, 96, 64),
        )) {
            val frame = toYuv(DawnImage.solid(w, h, DawnImage.rgb(150, 150, 150)))
            val out = DawnFrames.frame(
                frame.y, frame.u, frame.v, w, h,
                frame.yRowStride, 1, frame.uvRowStride, frame.uvPixelStride, 0,
            )
            assertEquals("width of ${w}x$h", outW, out.width)
            assertEquals("height of ${w}x$h", outH, out.height)
        }
    }

    @Test
    fun theTurnIsAppliedAfterTheShrink() {
        val frame = toYuv(DawnImage.solid(640, 480, DawnImage.rgb(150, 150, 150)))
        val turned = DawnFrames.frame(
            frame.y, frame.u, frame.v, 640, 480,
            frame.yRowStride, 1, frame.uvRowStride, frame.uvPixelStride, 90,
        )
        // 192x144 shrunk, then turned: still 192 on the long side, now upright.
        assertEquals(144, turned.width)
        assertEquals(192, turned.height)
    }

    @Test
    fun theRegisteredPlaceComesBackAsMatchThroughTheCamera() {
        // Registration and verification both go through DawnFrames, so the reference is built the
        // same way the morning frame will be. Three frames in a row is the streak the matcher asks
        // for; anything less is UNCLEAR by design.
        val reference = DawnDescriptors.describe(cameraFrame(DawnTestScenes.placeA(), rotation = 0))
        val verification = DawnVerification(listOf(reference), startedAtMs = 0L)
        val live = cameraFrame(DawnTestScenes.placeA(), rotation = 0)
        // Three frames AND a streak that holds for a second of real time (22 Dec review, P2): three frames a
        // tenth of a second apart was a hundred milliseconds of proof.
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(live, 100L))
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(live, 200L))
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(live, 300L))
        assertEquals(DawnOutcome.MATCH, verification.onFrame(live, 100L + DawnThresholds.CONSECUTIVE_HOLD_MS))
    }

    @Test
    fun aDifferentRoomThroughTheCameraIsRejected() {
        val reference = DawnDescriptors.describe(cameraFrame(DawnTestScenes.placeA(), rotation = 0))
        val verification = DawnVerification(listOf(reference), startedAtMs = 0L)
        val other = cameraFrame(DawnTestScenes.placeB(), rotation = 0)
        var last = DawnOutcome.UNCLEAR
        for (i in 0 until 20) last = verification.onFrame(other, i * 100L)
        assertEquals(DawnOutcome.NO_MATCH, last)
    }

    @Test
    fun theTurnIsNotSilentlyDropped() {
        // If rotation were ignored, a phone held upright would hand the matcher the same sideways
        // frame every time and the score would be identical. It is not: the fingerprint changes.
        val upright = DawnDescriptors.describe(cameraFrame(DawnTestScenes.placeA(), rotation = 0))
        val sideways = DawnDescriptors.describe(cameraFrame(DawnTestScenes.placeA(), rotation = 90))
        assertNotEquals(upright.dHash, sideways.dHash)
        val score = DawnMatcher.matchScore(upright, sideways)
        assertTrue("a quarter turn scored $score", score < DawnThresholds.MATCH_AT)
    }

    /** The scene as the camera would deliver it, through the real pipeline. */
    private fun cameraFrame(img: DawnImage, rotation: Int): DawnImage {
        val frame = toYuv(img)
        return DawnFrames.frame(
            frame.y, frame.u, frame.v, img.width, img.height,
            frame.yRowStride, 1, frame.uvRowStride, frame.uvPixelStride, rotation,
        )
    }

    // ---------------------------------------------------------------- fail open

    @Test
    fun aBrokenFrameOpensTheAlarmInsteadOfHanging() {
        val verification = DawnVerification(
            listOf(DawnDescriptors.describe(DawnTestScenes.placeA())),
            startedAtMs = 0L,
        )
        val outcome = DawnCameraLoop.outcomeOf(
            frame = { throw IllegalStateException("vendor decoder returned nothing") },
            verification = verification,
            nowMs = 0L,
        )
        assertEquals(DawnOutcome.EMERGENCY, outcome)
    }

    @Test
    fun anErrorAndNotOnlyAnExceptionOpensTheAlarm() {
        // An OutOfMemoryError on a big frame is exactly the failure that must not leave a person
        // in front of a ringing phone, so the catch is Throwable, not Exception.
        val verification = DawnVerification(
            listOf(DawnDescriptors.describe(DawnTestScenes.placeA())),
            startedAtMs = 0L,
        )
        assertEquals(
            DawnOutcome.EMERGENCY,
            DawnCameraLoop.outcomeOf({ throw OutOfMemoryError("frame too big") }, verification, 0L),
        )
    }

    @Test
    fun aTruncatedCameraFrameOpensTheAlarm() {
        val verification = DawnVerification(
            listOf(DawnDescriptors.describe(DawnTestScenes.placeA())),
            startedAtMs = 0L,
        )
        val frame = toYuv(DawnTestScenes.placeA())
        val outcome = DawnCameraLoop.outcomeOf(
            frame = {
                DawnYuv.toArgb(
                    frame.y.copyOf(frame.y.size / 3), frame.u, frame.v,
                    frame.width, frame.height, frame.yRowStride, 1, frame.uvRowStride, frame.uvPixelStride,
                )
            },
            verification = verification,
            nowMs = 0L,
        )
        assertEquals(DawnOutcome.EMERGENCY, outcome)
    }

    @Test
    fun aFullSizeFrameIsShrunkWhileDecodingSoTheBigArrayNeverExists() {
        // The frame the camera actually delivers is 640x480; the matcher works at 192 px. Shrinking during the
        // decode gives the same 192 px picture without the 1.2 MB of Ints the full ARGB frame used to need.
        val frame = toYuv(DawnTestScenes.placeA())
        val full = DawnYuv.toArgb(
            frame.y, frame.u, frame.v, frame.width, frame.height,
            frame.yRowStride, 1, frame.uvRowStride, frame.uvPixelStride,
        )
        val shrunk = DawnYuv.toArgb(
            frame.y, frame.u, frame.v, frame.width, frame.height,
            frame.yRowStride, 1, frame.uvRowStride, frame.uvPixelStride,
            maxSide = DawnDescriptor.WORK_SIDE,
        )
        assertEquals(DawnDescriptor.WORK_SIDE, maxOf(shrunk.width, shrunk.height))
        assertTrue("the full frame is bigger", maxOf(full.width, full.height) > maxOf(shrunk.width, shrunk.height))
        // Same picture: every pixel is one the full frame holds at the sampled position.
        for (y in 0 until shrunk.height) {
            val sy = (y.toFloat() * full.height / shrunk.height).toInt().coerceIn(0, full.height - 1)
            for (x in 0 until shrunk.width) {
                val sx = (x.toFloat() * full.width / shrunk.width).toInt().coerceIn(0, full.width - 1)
                assertEquals(
                    "pixel $x,$y",
                    full.argb[sy * full.width + sx],
                    shrunk.argb[y * shrunk.width + x],
                )
            }
        }
    }

    @Test
    fun theDeadlineOpensTheAlarmEvenIfEveryFrameIsFine() {
        val verification = DawnVerification(
            listOf(DawnDescriptors.describe(DawnTestScenes.placeA())),
            startedAtMs = 0L,
        )
        val good = cameraFrame(DawnTestScenes.placeA(), rotation = 0)
        val outcome = DawnCameraLoop.outcomeOf({ good }, verification, DawnThresholds.GIVE_UP_AFTER_MS)
        assertEquals(DawnOutcome.EMERGENCY, outcome)
    }

    @Test
    fun enoughDarkFramesOpenTheAlarm() {
        // A dark room at Fajr with no torch: unclear, unclear, ... and then the alarm opens by
        // itself rather than asking forever.
        val verification = DawnVerification(
            listOf(DawnDescriptors.describe(DawnTestScenes.placeA())),
            startedAtMs = 0L,
        )
        val dark = DawnTestScenes.brightness(cameraFrame(DawnTestScenes.placeA(), rotation = 0), 0.02f)
        var last = DawnOutcome.UNCLEAR
        // The window is a duration now (22 Dec review, P1): 30 fps for longer than UNUSABLE_MS.
        var t = 0L
        while (t <= DawnThresholds.UNUSABLE_MS_BEFORE_GIVING_UP) {
            last = DawnCameraLoop.outcomeOf({ dark }, verification, t)
            t += 33L
        }
        last = DawnCameraLoop.outcomeOf({ dark }, verification, DawnThresholds.UNUSABLE_MS_BEFORE_GIVING_UP)
        assertEquals(DawnOutcome.EMERGENCY, last)
        assertTrue("a dark room is not a proven dawn", !last.provesDawn)
    }

    /*
     * What these tests cannot reach, and what has to be checked on a real phone:
     *
     *  - the sensor's actual byte layout. Every YUV shape here is one Android is allowed to
     *    produce, not one a particular handset does; a device that pads chroma rows differently
     *    from anything above only shows up on that device.
     *  - the permission dialog, including "don't ask again", which is the path where the launch
     *    returns false at once and the alarm must open.
     *  - the torch: whether enableTorch succeeds on the handset, and whether the light is enough
     *    for DawnQualityMeter at Fajr in a real bathroom. If it is not, every attempt ends
     *    UNCLEAR and then EMERGENCY — safe, and useless.
     *  - frame rate and heat over the 45 s deadline, and the camera being released when the
     *    screen leaves.
     *  - whether 192 px is enough for the registered place: the calibration set is synthetic
     *    (DawnTestScenes), so the first real registration on the first real phone is the test
     *    that matters.
     */
}

package eg.rafeeq.app.notif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * The five bundled recordings, checked as files rather than assumed: each one is a real MP3, each is about three
 * seconds, and no two are the same file. The words themselves are verified by listening (each clip names its own
 * prayer), which a unit test cannot do; what this holds is that a missing, truncated or duplicated file can never
 * ship as a prayer sound.
 */
class PrayerAdhanAssetsTest {

    private val rawDir = File("src/main/res/raw")

    @Test
    fun theFivePrayersEachHaveTheirOwnRecording() {
        assertEquals(
            listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"),
            PrayerAdhanAssets.ASSET_BY_PRAYER.keys.toList(),
        )
        assertEquals(5, PrayerAdhanAssets.ASSET_BY_PRAYER.values.toSet().size)
    }

    @Test
    fun everyRecordingIsAnMp3OfAboutThreeSeconds() {
        for ((prayer, raw) in PrayerAdhanAssets.ASSET_BY_PRAYER) {
            val file = File(rawDir, "$raw.mp3")
            assertTrue("$prayer: $file is missing", file.isFile)
            val bytes = file.readBytes()
            assertTrue("$prayer: file is empty", bytes.size > 20_000)
            val seconds = mp3Seconds(bytes)
            assertTrue("$prayer: ${seconds}s is outside 2.5-3.5s", seconds >= 2.5 && seconds <= 3.5)
        }
    }

    @Test
    fun noTwoRecordingsAreTheSameFile() {
        val digests = PrayerAdhanAssets.ASSET_BY_PRAYER.values.map { raw ->
            MessageDigest.getInstance("SHA-256").digest(File(rawDir, "$raw.mp3").readBytes())
                .joinToString("") { "%02x".format(it) }
        }
        assertEquals(5, digests.toSet().size)
    }

    /**
     * Duration of an MPEG-1/2/2.5 Layer III file by walking its frames: skip an ID3v2 tag, then sum
     * samplesPerFrame/sampleRate per frame. These clips are constant-rate, so no VBR header is needed and a frame
     * that does not parse ends the walk.
     */
    private fun mp3Seconds(bytes: ByteArray): Double {
        var i = 0
        if (bytes.size > 10 && bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte()) {
            i = 10 + ((bytes[6].toInt() and 0x7f) shl 21) + ((bytes[7].toInt() and 0x7f) shl 14) +
                ((bytes[8].toInt() and 0x7f) shl 7) + (bytes[9].toInt() and 0x7f)
        }
        val bitratesMpeg1 = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320)
        val bitratesMpeg2 = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)
        val rates = mapOf(3 to intArrayOf(44100, 48000, 32000), 2 to intArrayOf(22050, 24000, 16000), 0 to intArrayOf(11025, 12000, 8000))
        var total = 0.0
        while (i + 4 <= bytes.size) {
            if ((bytes[i].toInt() and 0xff) != 0xff || (bytes[i + 1].toInt() and 0xe0) != 0xe0) { i++; continue }
            val versionBits = (bytes[i + 1].toInt() shr 3) and 0x03
            val layerBits = (bytes[i + 1].toInt() shr 1) and 0x03
            if (layerBits != 0x01) { i++; continue }
            val bitrateIndex = (bytes[i + 2].toInt() shr 4) and 0x0f
            val rateIndex = (bytes[i + 2].toInt() shr 2) and 0x03
            val padding = (bytes[i + 2].toInt() shr 1) and 0x01
            if (bitrateIndex == 0 || bitrateIndex == 15 || rateIndex == 3) { i++; continue }
            val mpeg1 = versionBits == 3
            val bitrate = (if (mpeg1) bitratesMpeg1 else bitratesMpeg2)[bitrateIndex] * 1000
            val sampleRate = rates[if (mpeg1) 3 else versionBits]!![rateIndex]
            val samplesPerFrame = if (mpeg1) 1152 else 576
            val frameBytes = (if (mpeg1) 144 else 72) * bitrate / sampleRate + padding
            if (frameBytes <= 0) break
            total += samplesPerFrame.toDouble() / sampleRate
            i += frameBytes
        }
        return total
    }
}

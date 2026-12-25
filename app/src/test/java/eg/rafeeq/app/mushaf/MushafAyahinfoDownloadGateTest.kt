package eg.rafeeq.app.mushaf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class MushafAyahinfoDownloadGateTest {
    @Test fun nonemptyInvalidFileIsReplacedRatherThanSkipped() {
        val target = File.createTempFile("ayahinfo-", ".db")
        try {
            target.writeText("bad")
            val result = MushafAyahinfoDownloadGate.ensure(target, { it.readText() == "good" }) {
                target.writeText("good")
                MushafArchive.DbFetch.Downloaded(target)
            }
            assertTrue(result is MushafArchive.DbFetch.Downloaded)
            assertEquals("good", target.readText())
            assertNull(MushafAyahinfoDownloadGate.ensure(target, { it.readText() == "good" }) {
                error("valid file must not download again")
            })
        } finally {
            target.delete()
        }
    }

    @Test fun downloadedButInvalidFileReturnsFailure() {
        val target = File.createTempFile("ayahinfo-", ".db")
        try {
            val result = MushafAyahinfoDownloadGate.ensure(target, { false }) {
                MushafArchive.DbFetch.Downloaded(target)
            }
            assertTrue(result is MushafArchive.DbFetch.Failed)
        } finally {
            target.delete()
        }
    }

    @Test fun concurrentCallersShareTheFirstSuccessfulDownload() {
        val target = File.createTempFile("ayahinfo-", ".db")
        val calls = AtomicInteger()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val done = CountDownLatch(2)
        val valid = { file: File -> file.readText() == "good" }
        val action = {
            try {
                MushafAyahinfoDownloadGate.ensure(target, valid) {
                    calls.incrementAndGet()
                    entered.countDown()
                    check(release.await(5, TimeUnit.SECONDS))
                    target.writeText("good")
                    MushafArchive.DbFetch.Downloaded(target)
                }
            } finally {
                done.countDown()
            }
        }
        try {
            Thread { action() }.start()
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            Thread { action() }.start()
            release.countDown()
            assertTrue(done.await(5, TimeUnit.SECONDS))
            assertEquals(1, calls.get())
        } finally {
            release.countDown()
            target.delete()
        }
    }
}

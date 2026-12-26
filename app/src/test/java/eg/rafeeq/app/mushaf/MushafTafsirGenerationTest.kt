package eg.rafeeq.app.mushaf

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class MushafTafsirGenerationTest {
    private class Memory : MushafKeyValue {
        override fun get(key: String): String? = null
        override fun set(key: String, value: String) {}
        override fun remove(key: String) {}
    }
    private fun meta(page: Int) = MushafAyahinfo.PageMeta(page, 1, 2, "البقرة",
        listOf(MushafAyahinfo.PageAyah(page, 2, "البقرة", page+7, "verse-$page")))
    @Test fun staleReadyCannotMatchSamePageEditionNewGeneration() {
        val old = MushafTafsirRepository.State.Ready(2, "ar.muyassar", 1, emptyList())
        assertTrue(old.forRequest(2, "ar.muyassar", 2) is MushafTafsirRepository.State.Loading)
        assertTrue(old.forRequest(2, "ar.jalalayn", 1) is MushafTafsirRepository.State.Loading)
        assertSame(old, old.forRequest(2, "ar.muyassar", 1))
    }
    @Test fun delayedOldPageNeverOverwritesNewAndExceptionsTerminateLoading() {
        val oldStarted = CountDownLatch(1)
        val releaseOld = CountDownLatch(1)
        val currentReady = CountDownLatch(1)
        val errorReady = CountDownLatch(1)
        val http = object : MushafHttp {
            override fun head(url: String, timeoutMs: Int) = HttpHeadResult(200,null,null)
            override fun get(url: String, rangeStart: Long?, rangeEnd: Long?, timeoutMs: Int): HttpGetResult {
                val page = url.substringAfter("/page/").substringBefore("/").toInt()
                if (page == 2) { oldStarted.countDown(); releaseOld.await(3, TimeUnit.SECONDS) }
                if (page == 4) error("offline")
                val body = """{"code":200,"data":{"number":$page,"edition":{"identifier":"ar.muyassar"},"ayahs":[{"numberInSurah":$page,"number":${page+7},"surah":{"number":2},"text":"comment-$page"}]}}"""
                return HttpGetResult(200,"application/json",body.byteInputStream())
            }
        }
        val repository = MushafTafsirRepository(http, Memory(), ::meta)
        repository.addListener(object : MushafTafsirRepository.Listener {
            override fun onTafsirChanged(state: MushafTafsirRepository.State) {
                if (state is MushafTafsirRepository.State.Ready && state.page == 3) currentReady.countDown()
                if (state is MushafTafsirRepository.State.Error && state.page == 4) errorReady.countDown()
            }
        })
        try {
            repository.load(2)
            assertTrue(oldStarted.await(3, TimeUnit.SECONDS))
            repository.load(3)
            assertTrue(currentReady.await(3, TimeUnit.SECONDS))
            releaseOld.countDown()
            repository.load(4)
            assertTrue(errorReady.await(3, TimeUnit.SECONDS))
            assertEquals(4, repository.snapshot().page)
            assertTrue(repository.snapshot() is MushafTafsirRepository.State.Error)
        } finally { releaseOld.countDown() }
    }
}

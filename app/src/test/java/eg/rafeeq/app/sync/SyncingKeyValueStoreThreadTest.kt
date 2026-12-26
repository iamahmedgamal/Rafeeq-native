package eg.rafeeq.app.sync

import eg.rafeeq.app.storage.KeyValueStore
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SyncingKeyValueStoreThreadTest {
    @Test fun nestedAndOverlappingSilenceNeverSuppressesOtherThreads() {
        val values = ConcurrentHashMap<String, String>()
        val inner = object : KeyValueStore {
            override fun get(key: String): String? = values[key]
            override fun set(key: String, value: String) { values[key] = value }
            override fun remove(key: String) { values.remove(key) }
        }
        val store = SyncingKeyValueStore(inner)
        val dirty = java.util.Collections.synchronizedList(mutableListOf<String>())
        store.onDirty = { _, key, deleted -> dirty.add("$key:$deleted") }
        val inside = CountDownLatch(1)
        val otherDone = CountDownLatch(1)
        val bInside = CountDownLatch(1)
        val releaseB = CountDownLatch(1)
        val errors = java.util.Collections.synchronizedList(mutableListOf<Throwable>())
        val a = Thread {
            try {
                store.runSilenced {
                    store.set("theme", "remote")
                    store.runSilenced { store.remove("theme") }
                    inside.countDown()
                    check(otherDone.await(5, TimeUnit.SECONDS))
                    check(bInside.await(5, TimeUnit.SECONDS))
                    store.set("rfq_lang", "remote")
                }
                // B remains silenced: A's local write must still mark dirty.
                store.set("rfq_haptic_level", "local")
            } catch(t: Throwable) { errors.add(t) }
            finally { releaseB.countDown() }
        }
        val b = Thread {
            try {
                check(inside.await(5, TimeUnit.SECONDS))
                store.set("rfq_app_theme", "local") // A is silenced, this thread is not
                otherDone.countDown()
                store.runSilenced {
                    bInside.countDown()
                    check(releaseB.await(5, TimeUnit.SECONDS))
                    store.remove("rfq_app_theme")
                }
                store.remove("rfq_lang")
            } catch(t: Throwable) { errors.add(t) }
        }
        a.start(); b.start(); a.join(6000); b.join(6000)
        assertFalse(a.isAlive); assertFalse(b.isAlive); assertTrue(errors.toString(), errors.isEmpty())
        assertEquals(listOf("rfq_app_theme:false", "rfq_haptic_level:false", "rfq_lang:true"), dirty)
        try { store.runSilenced { throw IllegalStateException("fixture") } } catch (_: IllegalStateException) {}
        store.set("theme", "again")
        assertEquals("theme:false", dirty.last())
    }
}

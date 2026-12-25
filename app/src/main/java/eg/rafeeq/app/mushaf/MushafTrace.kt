package eg.rafeeq.app.mushaf

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * DIAG ONLY (main, 25 Dec): one line in logcat that says where opening the reader stops.
 *
 * The offline open fails on a device while every code path says it cannot: the press reaches the composable,
 * the host composes, the reader answers its first snapshot. Rather than guess, each step of that chain sets a
 * flag here, and a watchdog started at the press prints them all once, two seconds later, on its own thread:
 *
 * `MUSHAF_TRACE tap=true assigned=true host=true listenerBegin=true listenerEnd=false ...`
 *
 * Reading it: `tap=false` is the touch/button; `assigned=true host=false` or `dispose=true` before `draw` is
 * the host lifecycle; `listenerBegin=true listenerEnd=false` is the synchronous snapshot holding the main
 * thread; `draw=true state=ERROR/LOADING` is the page or the load, not navigation.
 *
 * This file is removed once the defect is closed. It writes nothing, sends nothing and changes no behaviour.
 */
object MushafTrace {
    private const val TAG = "MUSHAF_TRACE"

    private val startedAt = AtomicLong(0)
    private val tap = AtomicBoolean(false)
    private val assigned = AtomicBoolean(false)
    private val host = AtomicBoolean(false)
    private val listenerBegin = AtomicBoolean(false)
    private val listenerEnd = AtomicBoolean(false)
    private val commit = AtomicBoolean(false)
    private val draw = AtomicBoolean(false)
    private val dispose = AtomicBoolean(false)
    private val state = AtomicReference("none")
    private val atAssigned = AtomicLong(-1)
    private val atHost = AtomicLong(-1)
    private val atListenerBegin = AtomicLong(-1)
    private val atListenerEnd = AtomicLong(-1)
    private val atCommit = AtomicLong(-1)
    private val atDraw = AtomicLong(-1)
    private val atDispose = AtomicLong(-1)

    /** Milliseconds since the press, or -1 when the step never happened. */
    private fun since(): Long {
        val t0 = startedAt.get()
        return if (t0 == 0L) -1 else android.os.SystemClock.elapsedRealtime() - t0
    }

    /** The press, and the watchdog: one line two seconds later, printed from a thread of its own. */
    fun tap(page: Int) {
        state.set("tap:$page")
        tap.set(true)
        startedAt.set(android.os.SystemClock.elapsedRealtime())
        Thread {
            try {
                Thread.sleep(2_000L)
                print("watchdog")
            } catch (_: InterruptedException) {
            }
        }.apply { isDaemon = true; name = "mushaf-trace" }.start()
    }

    fun assigned(page: Int) {
        state.set("assigned:$page")
        assigned.set(true)
        atAssigned.set(since())
    }

    fun hostEnter() {
        host.set(true)
        atHost.set(since())
    }

    fun listenerBegin() {
        listenerBegin.set(true)
        atListenerBegin.set(since())
    }

    fun listenerEnd() {
        listenerEnd.set(true)
        atListenerEnd.set(since())
    }

    fun commit(pageState: String, page: Int) {
        state.set("$pageState/$page")
        commit.set(true)
        atCommit.set(since())
    }

    fun drew(pageState: String, page: Int) {
        state.set("$pageState/$page")
        draw.set(true)
        atDraw.set(since())
    }

    fun hostDispose() {
        dispose.set(true)
        atDispose.set(since())
    }

    /** The same line the log gets, for the diagnostic build's on-screen strip. */
    fun line(): String =
        "tap=${tap.get()} asg=${assigned.get()} host=${host.get()} " +
            "lb=${atListenerBegin.get()} le=${atListenerEnd.get()} cm=${atCommit.get()} " +
            "dr=${atDraw.get()} dis=${dispose.get()} ${state.get()}"

    /** One line, on demand — callers may print it themselves at any point. */
    fun print(reason: String) {
        android.util.Log.i(
            TAG,
            "$reason tap=${tap.get()} assigned=${assigned.get()} host=${host.get()} " +
                "listenerBegin=${listenerBegin.get()} listenerEnd=${listenerEnd.get()} " +
                "commit=${commit.get()} draw=${draw.get()} dispose=${dispose.get()} state=${state.get()} " +
                "ms(assigned=${atAssigned.get()} host=${atHost.get()} lb=${atListenerBegin.get()} " +
                "le=${atListenerEnd.get()} commit=${atCommit.get()} draw=${atDraw.get()} dispose=${atDispose.get()})",
        )
    }
}

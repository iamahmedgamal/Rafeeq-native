package parity

import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

/**
 * Runs a suspend function in a test without a coroutine library on the classpath.
 *
 * The gate runs plain kotlinc with junit, org.json and the stdlib, so there is no runBlocking here. Every
 * loader path under test completes without ever suspending: the fakes answer immediately. If one ever does
 * suspend, this throws instead of returning a half-finished state, which is the failure a test should see.
 */
fun <T> runSuspendForTest(block: suspend () -> T): T {
    var outcome: Result<T>? = null
    block.startCoroutine(Continuation(EmptyCoroutineContext) { outcome = it })
    return (outcome ?: throw AssertionError("the block suspended; this helper only runs work that completes at once")).getOrThrow()
}

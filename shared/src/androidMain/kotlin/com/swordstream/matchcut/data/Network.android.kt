package com.swordstream.matchcut.data

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.Dispatcher
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Android Ktor engine = OkHttp, with a crash-guarded dispatcher (MCG-83).
 *
 * Networking is best-effort and every ScoreApiClient/PackSync call wraps the suspend in
 * `catch (Throwable)`, which covers anything the engine delivers to the coroutine. But a
 * **non-IOException** thrown on OkHttp's own dispatcher thread (e.g. a `SecurityException`
 * from a missing INTERNET permission — exactly how MCG-82 hard-crashed) is *rethrown*
 * there: OkHttp first resumes the call's continuation with a wrapped failure (so the
 * coroutine still degrades gracefully), then the bare rethrow reaches the thread's default
 * uncaught handler and kills the whole process. Give those threads an uncaught-exception
 * handler so that rethrow can never take the app down — defense-in-depth so the MCG-82
 * class can't silently recur (a future permission/policy/cleartext SecurityException, or
 * any other RuntimeException escaping the engine's threads).
 */
actual fun httpClientEngine(): HttpClientEngine = OkHttp.create {
    config { dispatcher(crashGuardedDispatcher()) }
}

private fun crashGuardedDispatcher(): Dispatcher {
    val threads = ThreadFactory { runnable ->
        Thread(runnable, "OkHttp Dispatcher").apply {
            // Swallowed by design: the coroutine has already been resumed with the failure,
            // so best-effort networking degrades to its null/empty result; we only stop the
            // rethrow from crashing the app.
            setUncaughtExceptionHandler { _, _ -> }
        }
    }
    // Mirrors OkHttp's own default executor, just with the guarded thread factory.
    val executor = ThreadPoolExecutor(0, Int.MAX_VALUE, 60L, TimeUnit.SECONDS, SynchronousQueue(), threads)
    return Dispatcher(executor)
}

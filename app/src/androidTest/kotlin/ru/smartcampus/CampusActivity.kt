package ru.smartcampus

import android.content.Intent
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/** The animated home screen can keep ActivityScenario's waitForIdleSync busy indefinitely. */
internal fun withCampusActivity(test: (MainActivity) -> Unit) {
    val inst = InstrumentationRegistry.getInstrumentation()
    val monitor = ActivityLifecycleMonitorRegistry.getInstance()
    val launch = SystemClock.elapsedRealtimeNanos()
    val resumed = CompletableFuture<MainActivity>()
    val destroyed = CompletableFuture<Unit>()
    var host: MainActivity? = null
    val observer = ActivityLifecycleCallback { activity, stage ->
        if (activity is MainActivity && activity.intent.getLongExtra("testLaunch", -1L) == launch) {
            host = activity
            if (stage == Stage.RESUMED) resumed.complete(activity)
            if (stage == Stage.DESTROYED) destroyed.complete(Unit)
        }
    }
    monitor.addLifecycleCallback(observer)
    try {
        inst.targetContext.startActivity(Intent(inst.targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
            .putExtra("testLaunch", launch))
        test(resumed.get(15, TimeUnit.SECONDS))
    } finally {
        try {
            inst.runOnMainSync { host?.finishAndRemoveTask() }
            if (host != null) destroyed.get(10, TimeUnit.SECONDS)
        } finally {
            monitor.removeLifecycleCallback(observer)
        }
    }
}

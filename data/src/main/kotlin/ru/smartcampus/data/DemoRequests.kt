package ru.smartcampus.data

import kotlinx.coroutines.delay
import ru.smartcampus.domain.Demo
import ru.smartcampus.domain.Failure
import ru.smartcampus.domain.Problem
import ru.smartcampus.domain.Speed

/** Every operation runs in the caller's scope, including the slow-response callback. */
internal class DemoRequests(private val pause: suspend (Long) -> Unit = { delay(it) }) {
    suspend fun request(operation: Failure, demo: Demo, onSlow: suspend () -> Unit = {}): Problem? {
        if (demo.offline && operation != Failure.Logout) return Problem.Offline
        val duration = when {
            operation == Failure.Logout -> 260L
            demo.speed == Speed.Fast -> 100L
            demo.speed == Speed.Slow -> 5_000L
            demo.speed == Speed.Timeout -> 10_000L
            operation == Failure.Login -> 920L
            operation == Failure.Week -> 1_140L
            operation == Failure.Search -> 800L
            operation == Failure.Path -> 1_070L
            else -> error("Unsupported demo operation $operation")
        }
        if (duration > 3_000L) {
            pause(3_000L)
            onSlow()
            pause(duration - 3_000L)
        } else pause(duration)
        return when {
            duration >= 10_000L -> Problem.Timeout
            demo.failure == operation -> Problem.Failed
            else -> null
        }
    }
}

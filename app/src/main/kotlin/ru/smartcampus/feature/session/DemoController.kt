package ru.smartcampus.feature.session

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.smartcampus.domain.*
import java.time.LocalDateTime

internal class DemoController(
    private val saved: SavedStateHandle, private val scope: CoroutineScope,
) {
    private val mutable = MutableStateFlow(Demo(
        now = saved.get<String>("now")?.let { LocalDateTime.parse(it) } ?: demoStart,
        offline = saved["offline"] ?: false,
        speed = Speed.entries.firstOrNull { it.name == saved.get<String>("speed") } ?: Speed.Normal,
        sample = Sample.entries.firstOrNull { it.name == saved.get<String>("sample") } ?: Sample.Fresh,
        failure = Failure.entries.firstOrNull { it.name == saved.get<String>("failure") } ?: Failure.None,
    ))
    val state = mutable.asStateFlow()
    var running = saved["running"] ?: true
        private set
    private var clock: Job? = null

    init { if (running) apply(mutable.value, true) }

    fun apply(demo: Demo, live: Boolean) {
        saved["offline"] = demo.offline
        saved["now"] = demo.now.toString()
        saved["speed"] = demo.speed.name
        saved["sample"] = demo.sample.name
        saved["failure"] = demo.failure.name
        saved["running"] = live
        mutable.value = demo
        running = live
        clock?.cancel()
        if (live) clock = scope.launch {
            while (mutable.value.now < monday.plusDays(6).atTime(23, 59)) {
                delay(60_000)
                val next = mutable.value.now.plusMinutes(1)
                saved["now"] = next.toString()
                mutable.value = mutable.value.copy(now = next)
            }
            running = false
            saved["running"] = false
        }
    }
}

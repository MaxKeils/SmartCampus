package ru.smartcampus.review

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import ru.smartcampus.data.DemoWeek
import ru.smartcampus.data.LocalCampusRepository
import ru.smartcampus.domain.*
import ru.smartcampus.feature.session.SessionViewModel
import ru.smartcampus.navigation.Navigator
import ru.smartcampus.navigation.Tab
import java.time.LocalTime

/** Inputs corresponding to the numbered HTML references. No fixtures write to DataStore. */
internal class ReviewScenario(val id: String) {
    val group = id.take(2).toInt()
    val index = id.takeLast(2).toInt()
    private val clock = listOf("12:02", "12:15", "12:35", "13:50", "16:00", "18:00", "12:02", "10:45", "11:45", "12:02", "12:02")
    private val sample = when (id) {
        "03-08", "03-09", "04-06" -> Sample.Old
        "05-03" -> Sample.Empty
        "06-05" -> Sample.Missing
        "07-04" -> Sample.Plain
        "08-07", "12-03" -> Sample.Move
        else -> Sample.Fresh
    }
    private val demo = Demo(
        now = when {
            group == 3 -> monday.withDayOfMonth(if (index == 7) 14 else 11).atTime(LocalTime.parse(clock[index - 1]))
            id == "08-06" -> demoStart.plusDays(3)
            else -> demoStart
        },
        offline = id in setOf("01-07", "01-08", "02-07", "03-11", "04-06", "07-07", "09-06", "10-03", "11-05", "14-04"),
        failure = when (id) {
            "08-08" -> Failure.Art
            "09-05" -> Failure.Search
            "11-04" -> Failure.Path
            "13-05" -> Failure.Floor
            else -> Failure.None
        },
        speed = if (id == "09-04" || id == "11-03") Speed.Slow else Speed.Fast,
        sample = sample,
    )
    val week = ReviewWeek(initialWeek())

    private fun initialWeek(): WeekState {
        val data = DemoWeek.snapshot(demo)
        val stable = WeekState(schedule = data, savedAt = data.savedAt)
        return when (id) {
            "01-02" -> WeekState(loading = true)
            "01-04" -> WeekState(loading = true, slow = true)
            "01-06" -> WeekState(error = Problem.Failed)
            "01-07" -> WeekState(error = Problem.Offline)
            "01-08" -> WeekState(corrupted = true, error = Problem.Offline)
            "01-09" -> WeekState(error = Problem.Timeout)
            "03-09" -> stable.copy(loading = true, stale = true)
            "03-10" -> stable.copy(unsaved = true, savedAt = DemoWeek.snapshot(demo.copy(sample = Sample.Old)).savedAt)
            "07-02", "07-03" -> stable.copy(seen = data.changes(demo.now.toLocalDate())
                .take(if (index == 2) 2 else 4).map { it.version() }.toSet())
            else -> stable.copy(stale = sample == Sample.Old || demo.offline)
        }
    }

    val model = SessionViewModel(ReviewSession(id), week, LocalCampusRepository(), SavedStateHandle(mapOf(
        "now" to demo.now.toString(), "offline" to demo.offline, "speed" to demo.speed.name,
        "sample" to demo.sample.name, "failure" to demo.failure.name, "running" to false,
    )))

    fun open(nav: Navigator) {
        when (group) {
            4, 5 -> nav.schedule(monday.withDayOfMonth(when (id) {
                "04-02" -> 10
                "04-03" -> 14
                "05-02" -> 12
                else -> 11
            }), group == 5)
            6 -> nav.lesson(when (index) {
                2 -> "networks"
                3 -> "quality"
                4 -> "systems"
                else -> "databases"
            })
            7 -> nav.changes()
            8 -> nav.select(Tab.Campus)
            9 -> nav.search()
            10 -> if (index == 2) nav.lesson("networks") else nav.search()
            11 -> nav.place("1-312", "databases")
            12 -> nav.arrival(if (index == 2) null else "databases")
            13 -> nav.floor(when (index) { 2 -> "eat"; 3 -> "med"; else -> "none" })
            14 -> nav.floor("eat")
            15 -> nav.session()
        }
    }

    fun update() {
        when (id) {
            "04-04", "05-04", "06-06", "07-05" -> week.week.value = WeekState(loading = true)
            "04-05", "05-05", "06-07", "07-06" -> week.week.value = WeekState(error = Problem.Failed)
            "11-06" -> week.week.value = week.week.value.copy(schedule = DemoWeek.snapshot(demo.copy(sample = Sample.Move)))
            "11-07" -> model.simulation.apply(demo.copy(offline = true), false)
        }
    }

    /** Only wait for map controls on settled screens, so we can still capture the loader. */
    fun mapActions(): Set<String> {
        if (group !in setOf(11, 13, 14) || id in setOf("11-03", "11-04", "11-05", "13-04", "13-05")) {
            return emptySet()
        }
        if (id == "11-06") return setOf("Открыть новое место")
        val zoom = setOf("Приблизить", "Отдалить")
        if (id == "13-01") {
            return zoom + setOf("Выбрать место", "Изменить начало маршрута", "Весь этаж", "Сбросить масштаб", "Изменить наклон")
        }
        val route = zoom + setOf("К маршруту", "Весь путь на этаже", "По шагам", "Изменить начало маршрута")
        val controls = if (group == 11) {
            setOf("1-й этаж", "2-й этаж", "3-й этаж")
        } else {
            setOf("Выбрать место", "Закрыть маршрут и показать все места")
        }
        val navigation = when (id) {
            "11-01", "11-09" -> setOf("На 2-й этаж")
            "11-02", "11-07" -> setOf("На 2-й этаж", "К аудитории")
            "11-08" -> setOf("На 1-й этаж", "На 3-й этаж")
            "11-10" -> setOf("Предыдущий шаг", "На 2-й этаж")
            "11-12" -> setOf("Предыдущий шаг", "Я на месте")
            "14-02" -> setOf("Предыдущий шаг", "Дальше")
            "14-03" -> setOf("Предыдущий шаг", "Готово")
            "11-11", "14-01", "14-04" -> setOf("Дальше")
            else -> emptySet()
        }
        return route + controls + navigation + if (id == "11-09") "Объём" else "Сверху"
    }

    companion object {
        val all = listOf(9, 7, 11, 6, 5, 7, 7, 8, 7, 3, 12, 3, 5, 4, 3).flatMapIndexed { i, count ->
            (1..count).map { n -> (i + 1).toString().padStart(2, '0') + "-" + n.toString().padStart(2, '0') }
        }
    }
}

internal class ReviewWeek(initial: WeekState) : ScheduleRepository {
    override val week = MutableStateFlow(initial)
    override suspend fun restore() = Unit
    override suspend fun refresh(demo: Demo) = Unit
    override suspend fun retrySave(demo: Demo) = Unit
    override suspend fun markRead(lessons: List<Lesson>) {
        week.value = week.value.copy(seen = week.value.seen + lessons.map { it.version() })
    }
    override suspend fun clearMemory() = Unit
    override suspend fun seed(sample: Sample?, corrupted: Boolean, demo: Demo) = Unit
}

private class ReviewSession(private val id: String) : SessionRepository {
    override val preferences = MutableStateFlow(Preferences(signedIn = !id.startsWith("02-"), theme = Theme.Light))
    override suspend fun restore(demo: Demo): Problem? = when (id) {
        "01-01" -> awaitCancellation()
        "01-05" -> Problem.Failed
        else -> null
    }
    override suspend fun login(login: String, password: String, demo: Demo): Problem? = when (id) {
        "02-03" -> Problem.Invalid
        "02-04" -> awaitCancellation()
        "02-05" -> Problem.Failed
        "02-06" -> Problem.Save
        "02-07" -> Problem.Offline
        else -> null
    }
    override suspend fun logout(demo: Demo) = if (id == "15-03") Problem.Failed else null
    override suspend fun setTheme(theme: Theme) = Unit
    override suspend fun remember(recent: Recent) = Unit
}

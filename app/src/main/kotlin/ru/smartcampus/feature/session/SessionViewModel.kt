package ru.smartcampus.feature.session

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import ru.smartcampus.domain.*
import javax.inject.Inject

internal enum class Gate { Restoring, Unavailable, SignedOut, Active }
internal data class SessionState(
    val gate: Gate = Gate.Restoring, val busy: Boolean = false, val error: Problem? = null,
    val temporary: Boolean = false,
)

@HiltViewModel
internal class SessionViewModel @Inject constructor(
    private val session: SessionRepository,
    private val schedule: ScheduleRepository,
    val campus: CampusRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val mutable = MutableStateFlow(SessionState())
    val access = mutable.asStateFlow()
    val prefs = session.preferences
    val week = schedule.week
    val simulation = DemoController(saved, viewModelScope)
    private val demo get() = simulation.state.value
    private var update: Job? = null

    init { restore() }

    fun restore() {
        if (mutable.value.busy) return
        mutable.value = SessionState(busy = true)
        viewModelScope.launch {
            update?.cancelAndJoin()
            if (session.restore(demo) != null) mutable.value = SessionState(Gate.Unavailable)
            else if (prefs.value.signedIn) start()
            else {
                schedule.clearMemory()
                signedOut()
            }
        }
    }

    private fun signedOut() { mutable.value = SessionState(Gate.SignedOut) }

    // A read failure is not proof that the previous signed-in flag has disappeared.
    fun discardPreviousSession() {
        if (mutable.value.gate != Gate.Unavailable || mutable.value.busy) return
        mutable.update { it.copy(busy = true) }
        viewModelScope.launch {
            val problem = session.logout(demo)
            if (problem != null) mutable.value = SessionState(Gate.Unavailable, error = problem)
            else {
                schedule.clearMemory()
                signedOut()
            }
        }
    }
    fun clearError() { mutable.update { it.copy(error = null) } }

    fun login(login: String, password: String) {
        val auth = mutable.value
        if (auth.busy || auth.gate != Gate.SignedOut) return
        mutable.value = auth.copy(busy = true, error = null)
        viewModelScope.launch {
            val problem = session.login(login, password, demo)
            if (problem != null) mutable.value = auth.copy(error = problem)
            else start()
        }
    }

    fun once() {
        if (mutable.value.error != Problem.Save || mutable.value.busy) return
        mutable.update { it.copy(busy = true) }
        viewModelScope.launch { start(temporary = true) }
    }

    private suspend fun start(temporary: Boolean = false) {
        schedule.restore()
        refresh()
        mutable.value = SessionState(Gate.Active, temporary = temporary)
    }

    fun logout() {
        val auth = mutable.value
        if (auth.busy || auth.gate != Gate.Active) return
        mutable.value = auth.copy(busy = true, error = null)
        viewModelScope.launch {
            val error = session.logout(demo)
            if (error != null) mutable.value = auth.copy(error = error)
            else {
                update?.cancelAndJoin()
                schedule.clearMemory()
                signedOut()
            }
        }
    }

    fun refresh() {
        if (update?.isActive == true) return
        update = viewModelScope.launch { schedule.refresh(demo) }
    }

    fun retrySave() { viewModelScope.launch { schedule.retrySave(demo) } }
    fun mark(items: List<Lesson>) { viewModelScope.launch { schedule.markRead(items) } }
    fun theme(theme: Theme) { viewModelScope.launch { session.setTheme(theme) } }
    fun record(recent: Recent) { viewModelScope.launch { session.remember(recent) } }
}

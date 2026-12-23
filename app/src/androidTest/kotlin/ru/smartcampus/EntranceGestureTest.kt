package ru.smartcampus

import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.webkit.WebView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import ru.smartcampus.domain.monday
import ru.smartcampus.feature.campus.MapEngine
import ru.smartcampus.ui.dayName
import ru.smartcampus.ui.monthName
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/** Exercises the actual Compose -> WebView -> Compose boundary on a portrait emulator. */
@RunWith(AndroidJUnit4::class)
class EntranceGestureTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val automation get() = inst.uiAutomation
    private val plan = "План корпуса №1"

    private fun atHome(block: (MainActivity) -> Unit) {
        withCampusActivity { activity ->
            await { node("Кампус") != null || node("Вход в SmartCampus") != null }
            if (node("Вход в SmartCampus") != null) {
                for (password in listOf(false, true)) {
                    val edit = checkNotNull(find { it.isEditable && it.isPassword == password })
                    val value = Bundle().apply {
                        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "stud")
                    }
                    assertTrue(edit.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, value))
                }
                click("Войти")
            }
            await { node("Сегодня") != null }
            block(activity)
        }
    }

    private fun atFacade(block: (MainActivity, Rect) -> Unit) {
        atHome { activity ->
            click("Кампус")
            await { node(plan) != null }
            automation.waitForIdle(450, 5_000)
            val bounds = Rect().also { checkNotNull(node(plan)).getBoundsInScreen(it) }
            block(activity, bounds)
        }
    }

    @Test fun firstMapIsPrivateUntilTheCampusTabOpens() = checkFirstMap(viaSchedule = false)

    @Test fun preparedMapSurvivesTheFirstVisitToSchedule() = checkFirstMap(viaSchedule = true)

    private fun checkFirstMap(viaSchedule: Boolean) {
        // Capture the process state before launching the activity. By the time
        // the home title appears a newly prepared WebView may have come and gone.
        var cold = false
        inst.runOnMainSync { cold = MapEngine.needsFirstView }
        atHome { activity ->
            // Run this method in a fresh instrumentation process to exercise warmup.
            // A previous test may already have consumed the process's first map.
            if (cold) await { activity.floor() != null }
            val prepared = activity.floor()
            if (cold) checkNotNull(prepared)
            check(node("Сегодня") != null && node(plan) == null && node("Первый этаж") == null)
            check(node("Развернуть карту") == null && node("Пн") == null)
            if (viaSchedule) {
                click("Расписание")
                await { node("Пн") != null && node("Сегодня") == null }
                check(node(plan) == null && node("Первый этаж") == null)
                // A first visit may keep the existing renderer, never start another.
                check(activity.floor() === prepared)
            }
            click("Кампус")
            await { node(plan) != null && activity.floor() != null }
            if (prepared != null) check(activity.floor() === prepared)
            click("Сейчас")
            await { node("Сегодня") != null && activity.floor() == null }
            check(node(plan) == null && node("Первый этаж") == null)
        }
    }

    @Test fun preparedDayStaysHiddenAcrossAnInterruptedFirstVisit() {
        atHome { activity ->
            // Leave Now while the journal may still be preparing, then give the
            // next visit time to finish preparation before the first real tap.
            SystemClock.sleep(800)
            check(node("Пн") == null)
            click("Кампус")
            await { node(plan) != null && node("Сегодня") == null }
            check(node("Пн") == null)
            click("Сейчас")
            await { node("Сегодня") != null && activity.floor() == null }
            SystemClock.sleep(1_800)
            check(node("Сегодня") != null && node("Пн") == null && node(plan) == null)
            click("Расписание")
            await {
                node("Пн") != null && node("Сегодня") == null &&
                    find { it.isHeading && it.text?.toString()?.startsWith("Сегодня, ") == true } != null
            }
        }
    }

    @Test fun tabsExposeOnlyTheirOwnContentAndReleaseTheMap() {
        atFacade { activity, _ ->
            await { activity.floor() != null }
            repeat(2) {
                click("Расписание")
                await { node("Пн") != null && activity.floor() == null }
                check(node("Сегодня") == null && node(plan) == null)
                click("Сейчас")
                await { node("Сегодня") != null }
                check(node("Пн") == null && node(plan) == null)
                click("Кампус")
                await { node(plan) != null }
                check(node("Пн") == null && node("Сегодня") == null)
            }
            click("Расписание")
            // The strip always contains Friday's content description. Wait for the
            // journal heading itself to change before opening the weekly view.
            val friday = monday.plusDays(4)
            fun fridayDisplayed() = find { it.isHeading && it.text?.toString() == friday.dayName() } != null
            click("Пт")
            await { fridayDisplayed() }
            click(friday.monthName())
            await { node("Неделя") != null }
            click("Кампус")
            await { node(plan) != null && node("Неделя") == null }
            click("Расписание")
            click("День")
            await { node("Пн") != null && fridayDisplayed() }
        }
    }

    @Test fun spreadOpensTheFloorAndPinchReturnsToTheFacade() {
        atFacade { activity, bounds ->
            val width = automation.rootInActiveWindow.let { root -> Rect().also { root.getBoundsInScreen(it) }.width() }
            stretch(width.toFloat(), bounds.top * .76f, expand = true)
            await { node("Первый этаж") != null && node("Ожидание ответа") == null }
            check(node("Не удалось показать план") == null)
            // Wait for the floor to occupy the full viewport before touching the native WebView.
            automation.waitForIdle(650, 5_000)
            val previous = checkNotNull(activity.floor())
            val screen = Rect().also { automation.rootInActiveWindow.getBoundsInScreen(it) }
            stretch(width.toFloat(), screen.exactCenterY(), expand = false)
            await { node(plan) != null && node("Первый этаж") == null }
            automation.waitForIdle(650, 5_000)
            check(node("Развернуть карту") == null)
            check(activity.floor() === previous) { "Returning to the facade replaced the renderer" }
            click(plan)
            await { node("Первый этаж") != null && node("Ожидание ответа") == null }
            check(activity.floor() === previous) { "Re-entry recreated the floor renderer" }
            val reset = previous.readMap(
                "(() => { const s = snapshot(); return s.place === 'none' && !s.manual && !s.flat && !s.whole })()"
            )
            check(reset == "true") { "The previous pinch persisted on re-entry" }
        }
    }

    private fun WebView.readMap(script: String): String {
        val answer = CompletableFuture<String>()
        inst.runOnMainSync { evaluateJavascript(script) { answer.complete(it) } }
        return answer.get(3, TimeUnit.SECONDS)
    }

    @Test fun dragFromRoomPinMovesThePlanAndAShortTapStillOpensTheRoom() {
        atFacade { activity, _ ->
            click(plan)
            await { node("Первый этаж") != null && node("Ожидание ответа") == null }
            automation.waitForIdle(650, 5_000)
            val web = checkNotNull(activity.floor())
            val origin = IntArray(2)
            inst.runOnMainSync { web.getLocationOnScreen(origin) }
            // Locate a real unobscured pin in CSS pixels. Inject native touch
            // events to exercise the browser's implicit capture and click.
            fun gesture(drag: Boolean): JSONArray {
                val pin = JSONArray(web.readMap("""
                    (() => {
                      for (const p of document.querySelectorAll('button.pin')) {
                        const r = p.getBoundingClientRect()
                        const x = r.x + r.width/2, y = r.y + r.height/2
                        if (document.elementFromPoint(x,y)?.closest('button') === p)
                          return [x,y,devicePixelRatio,snapshot().tx,p.dataset.act.split(':')[1],innerWidth]
                      }
                    })()
                """.trimIndent()))
                val x = pin.getDouble(0)
                val ratio = pin.getDouble(2).toFloat()
                val distance = if (x < pin.getDouble(5) / 2) 64f else -64f
                val down = SystemClock.uptimeMillis()
                fun touch(action: Int, delta: Float) {
                    injectTouch(down, action, origin[0] + (x.toFloat() + delta) * ratio,
                        origin[1] + pin.getDouble(1).toFloat() * ratio)
                    SystemClock.sleep(24)
                }
                touch(MotionEvent.ACTION_DOWN, 0f)
                if (drag) for (i in 1..8) touch(MotionEvent.ACTION_MOVE, distance * i / 8)
                touch(MotionEvent.ACTION_UP, if (drag) distance else 0f)
                return pin
            }
            val before = gesture(true)
            await { kotlin.math.abs(web.readMap("snapshot().tx").toDouble() - before.getDouble(3)) > 60 }
            check(web.readMap("snapshot().place === 'none'") == "true")
            val tapped = gesture(false)
            await { web.readMap("snapshot().place").trim('"') == tapped.getString(4) }
        }
    }

    @Test fun corridorTapStartsAnInterfloorRoute() {
        atFacade { activity, _ ->
            click(plan)
            await { node("Первый этаж") != null && node("Ожидание ответа") == null }
            automation.waitForIdle(650, 5_000)
            val web = checkNotNull(activity.floor())
            val offset = IntArray(2)
            inst.runOnMainSync { web.getLocationOnScreen(offset) }
            fun press(action: String) {
                val script = """(() => {
                    const button = document.querySelector('[data-act="$action"]')
                    if (!button) return false
                    button.click()
                    return true
                })()"""
                check(web.readMap(script) == "true") { "Missing map control $action" }
            }
            press("flat")
            press("origin")
            // Pick a free spot in the main corridor, away from the floating room labels.
            val tap = JSONArray(web.readMap("""
                (() => {
                  const s = snapshot()
                  if (!s.flat || !s.picking) return null
                  for (const x of [410,430,450,470,490,530,550]) {
                    const u = s.tx + 623 * s.scale, v = s.ty - x * s.scale
                    if (document.elementFromPoint(u,v)?.id === 'stage')
                      return [u * devicePixelRatio, v * devicePixelRatio, x]
                  }
                })()
            """.trimIndent()))
            val down = SystemClock.uptimeMillis()
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                injectTouch(down, action, offset[0] + tap.getDouble(0).toFloat(), offset[1] + tap.getDouble(1).toFloat())
                SystemClock.sleep(32)
            }
            await { web.readMap("snapshot().origin.id==='point'") == "true" }
            val x = tap.getInt(2)
            check(web.readMap("Math.abs(snapshot().origin.x-$x)<3 && Math.abs(snapshot().origin.y-623)<3") == "true")
            press("search")
            press("locate:1-414")
            press("plan")
            check(web.readMap("snapshot().targetId==='1-414' && snapshot().origin.id==='point' && snapshot().level===1") == "true")
            press("level:4")
            check(web.readMap("snapshot().level===4 && !!document.querySelector('.guideTitle')") == "true")
        }
    }

    private fun injectTouch(down: Long, action: Int, x: Float, y: Float) {
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        try { assertTrue(automation.injectInputEvent(event, true)) } finally { event.recycle() }
    }

    private fun MainActivity.floor(): WebView? {
        fun surface(view: View): WebView? {
            if (view is WebView) return view
            if (view is ViewGroup) for (index in 0 until view.childCount) {
                surface(view.getChildAt(index))?.let { return it }
            }
            return null
        }
        var result: WebView? = null
        inst.runOnMainSync {
            result = surface(window.decorView)?.also {
                assertTrue(it.isHardwareAccelerated && it.layerType != View.LAYER_TYPE_SOFTWARE)
            }
        }
        return result
    }

    @Test fun cancelledPressDisposesThePreviewAndNextTapOpensAnAcceleratedFloor() {
        atFacade { activity, bounds ->
            // Use real touch. Accessibility ACTION_CLICK skips the press and its cancellation.
            var down = SystemClock.uptimeMillis()
            fun touch(action: Int) = injectTouch(down, action, bounds.exactCenterX(), bounds.exactCenterY())
            touch(MotionEvent.ACTION_DOWN)
            // A preloaded view already exists at DOWN. Let the press reach Compose
            // before sending CANCEL, including on a fully prepared facade.
            SystemClock.sleep(95)
            await { activity.floor() != null }
            touch(MotionEvent.ACTION_CANCEL)
            await { activity.floor() == null && node(plan) != null }
            await { activity.floor() != null }
            check(node("Первый этаж") == null && node("Развернуть карту") == null)
            // The lesson panel may finish sliding in between the two gestures.
            checkNotNull(node(plan)).getBoundsInScreen(bounds)
            down = SystemClock.uptimeMillis()
            touch(MotionEvent.ACTION_DOWN)
            SystemClock.sleep(95)
            touch(MotionEvent.ACTION_UP)
            await { node("Первый этаж") != null && node("Ожидание ответа") == null }
            assertTrue(activity.floor() != null)
        }
    }

    private fun node(label: String) = find {
        it.text?.toString()?.trim() == label || it.contentDescription?.toString()?.trim() == label
    }

    private fun find(matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        fun visit(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            n ?: return null
            if (matches(n)) return n
            for (i in 0 until n.childCount) visit(n.getChild(i))?.let { return it }
            return null
        }
        // During navigation Compose may move the pin without replacing its semantics node.
        if (Build.VERSION.SDK_INT >= 34) automation.clearCache()
        return visit(automation.rootInActiveWindow)
    }

    private fun click(label: String) {
        await { node(label) != null }
        var target = checkNotNull(node(label))
        while (!target.isClickable) target = checkNotNull(target.parent)
        assertTrue(target.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    private fun await(condition: () -> Boolean) {
        val limit = SystemClock.uptimeMillis() + 15_000
        while (!condition()) {
            check(SystemClock.uptimeMillis() < limit) { "Timed out waiting for the screen" }
            SystemClock.sleep(80)
        }
    }

    private fun stretch(width: Float, y: Float, expand: Boolean) {
        val start = SystemClock.uptimeMillis()
        val properties = Array(2) { i -> MotionEvent.PointerProperties().apply {
            id = i
            toolType = MotionEvent.TOOL_TYPE_FINGER
        } }
        fun send(action: Int, n: Int, step: Int) {
            val distance = width * (.07f + (if (expand) step else 12 - step) * .014f)
            val coords = Array(2) { i -> MotionEvent.PointerCoords().apply {
                x = width / 2 + (if (i == 0) -distance else distance)
                this.y = y
                pressure = 1f
                size = 1f
            } }
            val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, n, properties, coords,
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
            try { assertTrue(automation.injectInputEvent(event, true)) } finally { event.recycle() }
            SystemClock.sleep(16)
        }
        val second = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        send(MotionEvent.ACTION_DOWN, 1, 0)
        send(MotionEvent.ACTION_POINTER_DOWN or second, 2, 0)
        for (step in 1..12) send(MotionEvent.ACTION_MOVE, 2, step)
        send(MotionEvent.ACTION_POINTER_UP or second, 2, 12)
        send(MotionEvent.ACTION_UP, 1, 12)
    }
}

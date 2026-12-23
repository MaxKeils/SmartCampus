package ru.smartcampus.review

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Instrumentation
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.webkit.WebView
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.cancel
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import ru.smartcampus.MainActivity
import ru.smartcampus.navigation.CampusNavigation
import ru.smartcampus.navigation.Navigator
import ru.smartcampus.navigation.rememberNavigator
import ru.smartcampus.withCampusActivity

/**
 * Opt in with -e review all or -e review 01,02-01. Uses the production screens, Navigator
 * and gesture handlers. Only time and repository responses are controlled by the fixture.
 */
@RunWith(AndroidJUnit4::class)
class ScreenReviewTest {
    private val inst: Instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val automation get() = inst.uiAutomation
    private lateinit var host: MainActivity
    private lateinit var fixture: ReviewScenario
    @Volatile private var current: Navigator? = null

    @Test fun checkUpperFloors() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("review") == "floors")
        val folder = File(inst.targetContext.filesDir, "review").also { it.mkdirs() }
        withReviewAccessibility(listOf("13-01", "09-01")) { id ->
            display(id)
            if (id == "09-01") {
                search("1-534")
                click("1‑534")
                waitForActiveMap(".guideTitle")
                check(script("snapshot().level===1 && snapshot().targetId==='1-534' && snapshot().origin.id==='entry'") == "true")
                press("level:5")
                captureImage(File(folder, "search-534.png"))
                press("origin")
                press("browse:4")
                captureImage(File(folder, "origin-floor.png"))
                press("search")
                script("document.querySelector('#query').value='416Б';document.querySelector('#query').dispatchEvent(new Event('input'))")
                press("locate:1-416Б")
                check(script("snapshot().level===4 && snapshot().origin.id==='1-416Б' && snapshot().targetId==='1-534'") == "true")
                captureImage(File(folder, "from-416B.png"))
                press("up")
                press("start")
                check(script("snapshot().step===0 && snapshot().level===5") == "true")
                captureImage(File(folder, "to-534.png"))
                press("origin")
                press("entry")
                check(script("snapshot().level===1 && snapshot().origin.id==='entry' && !snapshot().picking") == "true")
                press("level:5")
                press("start")
                repeat(checkNotNull(script("snapshot().lastStep")).toInt() + 1) { press("next") }
                waitUntil { label("Вы на месте") != null && label("1‑534") != null }
                SystemClock.sleep(360)
                captureImage(File(folder, "arrived-534.png"))
            } else {
                for (level in listOf(2, 3, 4, 5, 1)) {
                    press("browse:$level")
                    val title = if (level == 1) "Первый этаж" else "Корпус №1, $level-й этаж"
                    waitUntil { label(title) != null }
                    check(script("snapshot().level===$level && !document.querySelector('#plan').innerHTML.includes('NaN')") == "true")
                    captureImage(File(folder, "level-$level.png"))
                    if (level == 4) {
                        press("flat")
                        captureImage(File(folder, "level-4-flat.png"))
                        press("volume")
                    }
                }
            }
        }
    }

    @Test fun checkStairRoutes() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("review") == "stairs")
        val folder = File(inst.targetContext.filesDir, "review").also { it.mkdirs() }
        fun room(number: Int) {
            press("search")
            script("document.querySelector('#query').value='$number';document.querySelector('#query').dispatchEvent(new Event('input'))")
            press("locate:1-$number")
        }
        fun start(number: Int) {
            press("origin")
            room(number)
        }
        fun verify(stair: String, floor: Int, from: String, to: Int) {
            val expected = "s.stairId==='$stair' && s.level===$floor && !s.picking && " +
                "s.origin.id==='$from' && s.targetId==='1-$to'"
            check(script("((s)=>$expected)(snapshot())") == "true") {
                "Expected $from → 1-$to via $stair on floor $floor, got ${script("snapshot()")}"
            }
            waitUntil { script("document.querySelector('.legLine')?.getAnimations().length===0") == "true" }
            // Let WebView present the last frame of the route animation.
            inst.waitForIdleSync()
            SystemClock.sleep(90)
            captureImage(File(folder, "${from.removePrefix("1-")}-$to-floor$floor.png"))
        }
        withReviewAccessibility(listOf("13-01", "11-01")) { id ->
            display(id)
            if (id == "13-01") {
                start(211)
                room(527)
                press("plan")
                verify("east", 2, "1-211", 527)
                press("up")
                verify("east", 3, "1-211", 527)
                press("start")
                press("next")
                verify("east", 4, "1-211", 527)
                press("next")
                verify("east", 5, "1-211", 527)
                press("unselect")

                // The west stair is nearer 527, yet the route to 211 is shorter via the east.
                start(527)
                room(211)
                press("plan")
                verify("east", 5, "1-527", 211)
                press("up")
                verify("east", 4, "1-527", 211)
                press("unselect")
                room(231)
                press("plan")
                verify("west", 5, "1-527", 231)
                press("up")
                verify("west", 4, "1-527", 231)
                press("unselect")

                // Change only the destination, keeping both floor numbers fixed.
                start(231)
                for ((to, stair) in listOf(301 to "east", 305 to "dining", 312 to "central", 338 to "west")) {
                    room(to)
                    press("plan")
                    verify(stair, 2, "1-231", to)
                    press("up")
                    verify(stair, 3, "1-231", to)
                    press("unselect")
                }
                start(251)
                room(304)
                press("plan")
                verify("dining", 2, "1-251", 304)
                press("up")
                verify("dining", 3, "1-251", 304)
            } else {
                verify("central", 1, "entry", 312)
                start(251)
                verify("east", 2, "1-251", 312)
                press("up")
                verify("east", 3, "1-251", 312)
                press("origin")
                press("entry")
                check(script("snapshot().stairId==='central' && snapshot().targetId==='1-312'") == "true")
            }
        }
    }

    @Test fun capture() {
        val groups = InstrumentationRegistry.getArguments().getString("review", "").split(",")
        assumeTrue("Pass -e review all to collect screenshots", groups.first().isNotBlank() && groups.none { it == "floors" || it == "stairs" })
        val ids = ReviewScenario.all.filter { "all" in groups || it in groups || it.take(2) in groups }
        check(ids.isNotEmpty())
        val folder = File(inst.targetContext.filesDir, "review").also { it.mkdirs() }
        val failures = mutableListOf<String>()
        withReviewAccessibility(ids) { id ->
            val image = File(folder, "$id.png")
            val text = File(folder, "$id.txt")
            val diagnostic = File(folder, "$id.failed.png")
            listOf(image, text, diagnostic).forEach { if (it.exists()) check(it.delete()) }
            try {
                display(id)
                val required = fixture.mapActions()
                val mapWords = if (required.isEmpty()) null else stableMapLabels(required)
                captureImage(image)
                val words = mapWords ?: labels()
                val forbidden = Regex("демонстрац|учебная сессия|нумерация.*условн|встроенный справочник|[·—]", RegexOption.IGNORE_CASE)
                check(words.none(forbidden::containsMatchIn)) { "$id: ${words.filter(forbidden::containsMatchIn)}" }
                text.writeText(words.joinToString("\n"))
                report("OK $id")
            } catch (e: Exception) {
                runCatching { captureImage(diagnostic) }
                val problem = "$id ${e.message} ${e.stackTrace.firstOrNull()}"
                failures.add(problem)
                report("ERROR $problem")
            } finally {
                if (::fixture.isInitialized) fixture.model.viewModelScope.cancel()
            }
        }
        check(failures.isEmpty()) { failures.joinToString("\n") }
    }

    private fun captureImage(file: File) {
        val frame = checkNotNull(automation.takeScreenshot())
        try {
            file.outputStream().buffered().use {
                check(frame.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { frame.recycle() }
    }

    private fun withReviewAccessibility(ids: List<String>, capture: (String) -> Unit) {
        val service = checkNotNull(automation.serviceInfo)
        val original = service.flags
        val mapFlags = (original or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS) and
            AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS.inv()
        fun configure(flags: Int) {
            if (service.flags == flags) return
            service.flags = flags
            automation.serviceInfo = service
        }
        try {
            for ((group, cases) in ids.groupBy { it.take(2).toInt() }) {
                val maps = group in 11..14
                configure(if (maps) mapFlags else original)
                // Chromium exposes virtual nodes. Replacing its ComposeView alone
                // can leave the next document with a stale window accessibility root.
                // Give each map its own window and still require two complete reads.
                for (batch in cases.chunked(if (maps) 1 else cases.size)) {
                    withCampusActivity { activity ->
                        host = activity
                        if (maps) {
                            // A visible accessibility node can appear while the window
                            // is still scaling in over the launcher. Wait before starting
                            // the fixture so a short loading state can be captured intact.
                            waitUntil {
                                var focused = false
                                inst.runOnMainSync { focused = activity.hasWindowFocus() }
                                focused
                            }
                            SystemClock.sleep(500)
                        }
                        batch.forEach(capture)
                    }
                }
            }
        } finally {
            configure(original)
        }
    }

    private fun report(message: String) {
        inst.sendStatus(1, Bundle().apply { putString("stream", "$message\n") })
    }

    private fun display(id: String) {
        current = null
        inst.runOnMainSync {
            val case = ReviewScenario(id)
            fixture = case
            // Detach the old Android view tree (including any WebView) before creating
            // a fresh accessibility root. Reusing one ComposeView can leave stale nodes.
            host.setContentView(ComposeView(host).apply {
                setContent {
                    CampusNavigation(case.model) { today ->
                        val nav = rememberNavigator(case.model, today)
                        // Start the first frame at the requested destination. A transient loader
                        // may finish before the animation from the home screen has ended.
                        val start = remember(nav) { nav.also(case::open) }
                        SideEffect { current = start }
                        start
                    }
                }
            })
        }
        if (id == "13-04") {
            waitUntil { label("Первый этаж") != null && label("Ожидание ответа") != null }
            // Semantics may precede the first buffer with the loading indicator.
            val displayed = CountDownLatch(1)
            inst.runOnMainSync {
                val root = host.window.decorView
                if (Build.VERSION.SDK_INT >= 29 && root.isHardwareAccelerated) {
                    root.viewTreeObserver.registerFrameCommitCallback { displayed.countDown() }
                    root.invalidate()
                } else root.postOnAnimation { root.postOnAnimation { displayed.countDown() } }
            }
            check(displayed.await(2, TimeUnit.SECONDS)) { "No frame for the map loader" }
            check(label("Ожидание ответа") != null) { "Map already replaced its loader" }
            return
        }
        if (fixture.group >= 3) waitUntil { current != null }
        SystemClock.sleep(when {
            id == "01-03" -> 1950
            id == "01-01" -> 1150
            fixture.group in listOf(2, 3, 8, 9, 10, 15) -> 855
            else -> 600
        })
        when (fixture.group) {
            2 -> auth()
            in 4..7 -> { inst.runOnMainSync { fixture.update() }; SystemClock.sleep(375) }
            8 -> {
                if (fixture.index in 2..5) {
                    click("Вся площадь")
                    if (fixture.index > 2) click(listOf("Корпус №2", "Драмтеатр", "Фонтан")[fixture.index - 3])
                    SystemClock.sleep(620)
                }
            }
            9 -> search(listOf("", "312", "999", "столовая", "312", "312", "фонтан")[fixture.index - 1])
            10 -> {
                if (id != "10-02") search("512")
                val target = if (id == "10-02") "1-404" else "1-512"
                inst.runOnMainSync { checkNotNull(current).place(target, if (id == "10-02") "networks" else null) }
                if (id == "10-03") {
                    waitUntil { label("Нет подключения") != null }
                    click("Построить по плану")
                }
                waitForActiveMap(".guideTitle")
                check(script("snapshot().targetId==='$target'") == "true")
                if (id == "10-03") {
                    press("origin")
                    press("search")
                    press("locate:1-501")
                    check(script("snapshot().origin.id==='1-501' && snapshot().level===5") == "true")
                }
                if (id == "10-02") {
                    press("origin")
                    press("search")
                    press("locate:1-534")
                    check(script("snapshot().level===5 && snapshot().origin.id==='1-534'") == "true")
                }
            }
            11, 13, 14 -> map()
            15 -> {
                SystemClock.sleep(275)
                if (fixture.index >= 2) click("Выйти")
                if (fixture.index == 3) click("Выйти")
            }
        }
        SystemClock.sleep(190)
    }

    private fun auth() {
        if (fixture.index == 1) return
        if (fixture.index > 2) {
            enter("stud")
            enter(if (fixture.index == 3) "demo" else "stud", password = true)
        }
        click("Войти")
        SystemClock.sleep(310)
    }

    private fun search(query: String) {
        if (query.isEmpty()) return
        enter(query)
        SystemClock.sleep(660)
    }

    private fun map() {
        val id = fixture.id
        if (fixture.mapActions().isEmpty()) return
        waitForActiveMap("#nav button")
        // Start Chromium's native provider before changing floors. This read is
        // not used for assertions.
        find(prefetch = false) { false }
        focusMapDocument()
        SystemClock.sleep(360)
        if (id in setOf("11-02", "11-07", "11-12")) press("level:3")
        if (id == "11-08") press("level:2")
        if (id == "11-09") press("flat")
        if (id in setOf("11-10", "11-11", "11-12") || fixture.group == 14) {
            press("start")
            repeat(when (id) { "11-10", "11-12", "14-03" -> 2; "14-02" -> 1; else -> 0 }) { press("next") }
        }
        if (id == "11-06" || id == "11-07") {
            inst.runOnMainSync { fixture.update() }
            // A room change replaces the WebView. The previous route also has navigation
            // buttons, so identify the new page before asking Android for its nodes.
            if (id == "11-06") {
                waitForActiveMap("[data-act=newPlace]")
            } else {
                waitUntil { label("Маршрут доступен без сети") != null }
            }
            if (id == "11-06") focusMapDocument() else find(prefetch = false) { false }
        }
        SystemClock.sleep(540)
    }

    // A replaced document can expose only its title until the service focuses it.
    private fun focusMapDocument() {
        val document = find(prefetch = false) {
            it.className == WebView::class.java.name && it.isVisibleToUser
        } ?: return
        if (document.isAccessibilityFocused) document.performAction(AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS)
        document.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
    }

    private fun waitForActiveMap(selector: String) {
        // The plan builds controls while the page is inert and fonts are still loading.
        waitUntil(12_000) {
            script("typeof window.snapshot==='function' && !document.body.inert && !!document.querySelector('$selector')") == "true"
        }
    }

    private fun press(action: String) {
        val js = """(()=>{const b = [...document.querySelectorAll('[data-act="$action"]')].find(e=>e.offsetWidth); if(!b)return false;b.click();return true})()"""
        check(script(js) == "true") { "Missing map control $action" }
        SystemClock.sleep(230)
    }

    private fun script(js: String): String? {
        fun web(view: View): WebView? {
            if (view is WebView) return view
            if (view is ViewGroup) for (i in 0 until view.childCount) web(view.getChildAt(i))?.let { return it }
            return null
        }
        val latch = CountDownLatch(1)
        var result: String? = null
        inst.runOnMainSync {
            val map = web(host.window.decorView)
            if (map == null) latch.countDown()
            else map.evaluateJavascript(js) { result = it; latch.countDown() }
        }
        latch.await(1, TimeUnit.SECONDS)
        return result
    }

    private fun find(
        prefetch: Boolean = true,
        refresh: Boolean = false,
        matches: (AccessibilityNodeInfo) -> Boolean,
    ): AccessibilityNodeInfo? {
        if (Build.VERSION.SDK_INT >= 34) automation.clearCache()
        fun visit(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            n ?: return null
            if (refresh && !n.refresh()) return null
            if (matches(n)) return n
            for (i in 0 until n.childCount) {
                val child = if (!prefetch && Build.VERSION.SDK_INT >= 33) n.getChild(i, 0) else n.getChild(i)
                visit(child)?.let { return it }
            }
            return null
        }
        // UiAutomation.rootInActiveWindow still prefetches a batch of virtual descendants.
        // Fetch the root itself without that batch when traversing Chromium.
        val root = if (!prefetch && Build.VERSION.SDK_INT >= 33) {
            automation.windows.firstOrNull { it.isActive }?.getRoot(0)
        } else automation.rootInActiveWindow
        return visit(root)
    }

    private enum class Traversal { Individual, Prefetch, Refresh }

    private fun labels(
        actions: MutableSet<String>? = null,
        traversal: Traversal = Traversal.Prefetch,
    ): List<String> {
        val words = mutableListOf<String>()
        find(prefetch = traversal == Traversal.Prefetch, refresh = traversal == Traversal.Refresh) { node ->
            if (!node.isEditable && !node.isPassword) {
                val names = listOfNotNull(node.text, node.contentDescription).map { it.toString() }
                words.addAll(names)
                if (actions != null && node.isVisibleToUser && node.isEnabled && node.isClickable) {
                    names.forEach { actions.add(it.trim()) }
                }
            }
            false
        }
        return words
    }

    // The first native query may start WebView accessibility. Even a fully painted page can
    // initially return only Compose's header. Never merge partial results across attempts.
    private fun stableMapLabels(required: Set<String>): List<String> {
        val deadline = SystemClock.uptimeMillis() + 6_000
        var previous: List<String>? = null
        var traversal = Traversal.Individual
        while (true) {
            val actions = mutableSetOf<String>()
            // A button may repeat the same label on its child text node.
            val current = labels(actions, traversal).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            val missing = required - actions
            if (missing.isEmpty() && current == previous) return current
            previous = current.takeIf { missing.isEmpty() }
            // WebView can replace a subtree between individual reads or omit it from
            // a prefetched batch. Keep the same traversal for the confirmation read.
            if (missing.isNotEmpty()) {
                traversal = Traversal.entries[(traversal.ordinal + 1) % Traversal.entries.size]
                if (traversal == Traversal.Individual) focusMapDocument()
            }
            check(SystemClock.uptimeMillis() < deadline) {
                val zoom = script("""Array.from(document.querySelectorAll('#zoom button'), b =>
                    [b.getAttribute('aria-label'), b.offsetWidth, b.offsetHeight, b.disabled])""")
                "Unstable map accessibility in ${fixture.id}. Missing actions $missing, " +
                    "present but inactive ${missing.intersect(current.toSet())}, zoom $zoom, observed $actions, labels $current"
            }
            SystemClock.sleep(90)
        }
    }

    private fun label(text: String) = find {
        it.text?.toString()?.trim() == text || it.contentDescription?.toString()?.trim() == text
    }

    private fun click(text: String) {
        waitUntil {
            var target = label(text) ?: return@waitUntil false
            while (!target.isClickable) target = target.parent ?: return@waitUntil false
            target.isEnabled && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
        SystemClock.sleep(310)
    }

    private fun enter(text: String, password: Boolean = false) {
        val bundle = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        waitUntil {
            find { it.isEditable && it.isEnabled && it.isPassword == password }
                ?.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, bundle) == true
        }
        SystemClock.sleep(235)
    }

    private fun waitUntil(timeout: Long = 4500, condition: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + timeout
        while (!condition()) {
            check(SystemClock.uptimeMillis() < end) {
                if (::fixture.isInitialized) "Timed out in ${fixture.id}" else "Timed out opening the review window"
            }
            SystemClock.sleep(42)
        }
    }
}

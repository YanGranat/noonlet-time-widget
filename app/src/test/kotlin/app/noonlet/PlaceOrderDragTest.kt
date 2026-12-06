package app.noonlet

import android.app.Activity
import android.content.ClipData
import android.os.SystemClock
import android.view.DragEvent
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import java.time.Duration
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowView
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34, 36], qualifiers = "w400dp-h800dp-mdpi", shadows = [PlaceOrderDragTest.DragView::class])
class PlaceOrderDragTest {
    @Implements(View::class)
    class DragView : ShadowView() {
        @Implementation
        protected fun startDragAndDrop(data: ClipData?, shadow: View.DragShadowBuilder?, state: Any?, flags: Int) = true
    }

    @Test fun adjacentPlaceMovesAsTheDraggedEdgeCrossesItsMiddle() = fixture { list, rows, handle, changes ->
        start(handle, rows[1], 40f)
        drag(list, DragEvent.ACTION_DRAG_STARTED, rows[1], 120f)
        drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 159f)
        assertSame(rows[1], list.getChildAt(1))
        drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 161f)
        assertSame(rows[2], list.getChildAt(1))
        assertSame(rows[1], list.getChildAt(2))
        assertTrue(changes.isEmpty())
        drag(list, DragEvent.ACTION_DROP, rows[1], 161f)
        drag(list, DragEvent.ACTION_DRAG_ENDED, rows[1], 161f, true)
        assertEquals(listOf(1 to 2), changes)
    }

    @Test fun upwardMovementUsesTheTopEdge() = fixture { list, rows, handle, changes ->
        start(handle, rows[1], 40f)
        drag(list, DragEvent.ACTION_DRAG_STARTED, rows[1], 120f)
        drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 81f)
        assertSame(rows[1], list.getChildAt(1))
        drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 79f)
        assertSame(rows[1], list.getChildAt(0))
        drag(list, DragEvent.ACTION_DROP, rows[1], 79f)
        drag(list, DragEvent.ACTION_DRAG_ENDED, rows[1], 79f, true)
        assertEquals(listOf(1 to 0), changes)
    }

    @Test fun grabbingDifferentPartsOfTheHandleKeepsTheSameThreshold() {
        for (grab in listOf(3f, 40f, 77f)) fixture { list, rows, handle, _ ->
            start(handle, rows[1], grab)
            drag(list, DragEvent.ACTION_DRAG_STARTED, rows[1], 80f + grab)
            drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 119f + grab)
            assertSame(rows[1], list.getChildAt(1))
            drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 121f + grab)
            assertSame(rows[1], list.getChildAt(2))
            drag(list, DragEvent.ACTION_DRAG_ENDED, rows[1], 121f + grab)
        }
    }

    @Test fun repeatedMovesAndReversalsDoNotDependOnTheNextLayout() = fixture { list, rows, handle, changes ->
        start(handle, rows[1], 40f)
        drag(list, DragEvent.ACTION_DRAG_STARTED, rows[1], 120f)
        repeat(3) { drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 161f) }
        assertSame(rows[1], list.getChildAt(2))
        layout(list)
        drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 161f)
        assertSame(rows[1], list.getChildAt(2))
        drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 241f)
        assertSame(rows[1], list.getChildAt(3))
        drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 39f)
        assertSame(rows[1], list.getChildAt(0))
        drag(list, DragEvent.ACTION_DROP, rows[1], 39f)
        drag(list, DragEvent.ACTION_DRAG_ENDED, rows[1], 39f, true)
        assertEquals(listOf(1 to 0), changes)
    }

    @Test fun dropUsesItsOwnFinalPosition() = fixture { list, rows, handle, changes ->
        start(handle, rows[1], 40f)
        drag(list, DragEvent.ACTION_DRAG_STARTED, rows[1], 120f)
        drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 120f)
        drag(list, DragEvent.ACTION_DROP, rows[1], 161f)
        assertSame(rows[1], list.getChildAt(2))
        assertTrue(changes.isEmpty())
        drag(list, DragEvent.ACTION_DRAG_ENDED, rows[1], 161f, true)
        assertEquals(listOf(1 to 2), changes)
    }

    @Test fun cancelledAndRejectedDropsRestoreTheOrderAndAllowAnotherDrag() {
        for (drop in listOf(false, true)) fixture { list, rows, handle, changes ->
            start(handle, rows[1], 40f)
            drag(list, DragEvent.ACTION_DRAG_STARTED, rows[1], 120f)
            drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 161f)
            assertSame(rows[1], list.getChildAt(2))
            if (drop) drag(list, DragEvent.ACTION_DROP, rows[1], 161f)
            drag(list, DragEvent.ACTION_DRAG_ENDED, rows[1], 161f, false)
            rows.forEachIndexed { index, row -> assertSame(row, list.getChildAt(index)) }
            assertTrue(changes.isEmpty())
            layout(list)
            start(handle, rows[1], 40f)
            drag(list, DragEvent.ACTION_DRAG_STARTED, rows[1], 120f)
            drag(list, DragEvent.ACTION_DROP, rows[1], 161f)
            drag(list, DragEvent.ACTION_DRAG_ENDED, rows[1], 161f, true)
            assertEquals(listOf(1 to 2), changes)
        }
    }

    @Test fun aTallRowMovingUpDoesNotImmediatelyMoveBackDown() = fixture(listOf(50, 200, 50)) { list, rows, handle, changes ->
        start(handle, rows[1], 100f)
        drag(list, DragEvent.ACTION_DRAG_STARTED, rows[1], 150f)
        repeat(3) { drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 124f) }
        assertSame(rows[1], list.getChildAt(0))
        layout(list)
        drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 124f)
        assertSame(rows[1], list.getChildAt(0))
        drag(list, DragEvent.ACTION_DROP, rows[1], 124f)
        drag(list, DragEvent.ACTION_DRAG_ENDED, rows[1], 124f, true)
        assertEquals(listOf(1 to 0), changes)
    }

    @Test fun edgeScrollingStopsAfterRevealingTheLastPlace() = scrollingFixture(false)

    @Test fun edgeScrollingStopsAfterRevealingTheFirstPlace() = scrollingFixture(true)

    @Test fun cancelledRowReappearsOnlyAfterItsSlotIsClear() = fixture(motion = true) { list, rows, handle, _ ->
        cancelMovedRow(list, rows, handle)
        assertEquals(0f, rows[1].alpha, .001f)
        layout(list)
        list.viewTreeObserver.dispatchOnPreDraw()
        repeat(5) { frame() }
        assertEquals(0f, rows[1].alpha, .001f)
        repeat(30) { frame() }
        assertEquals(1f, rows[1].alpha, .001f)
        rows.forEachIndexed { index, row ->
            assertSame(row, list.getChildAt(index))
            assertEquals(0f, row.translationY, .001f)
        }
    }

    @Test fun anotherGestureFinishesThePendingRollback() = fixture(motion = true) { list, rows, handle, _ ->
        cancelMovedRow(list, rows, handle)
        assertEquals(0f, rows[1].alpha, .001f)
        layout(list)
        list.viewTreeObserver.dispatchOnPreDraw()
        start(handle, rows[1], 40f)
        drag(list, DragEvent.ACTION_DRAG_STARTED, rows[1], 120f)
        drag(list, DragEvent.ACTION_DROP, rows[1], 120f)
        drag(list, DragEvent.ACTION_DRAG_ENDED, rows[1], 120f, true)
        repeat(30) { frame() }
        assertEquals(1f, rows[1].alpha, .001f)
        rows.forEachIndexed { index, row -> assertSame(row, list.getChildAt(index)) }
    }

    @Test fun anAccessibilityMoveFinishesThePendingRollback() = fixture(motion = true) { list, rows, handle, changes ->
        cancelMovedRow(list, rows, handle)
        assertEquals(0f, rows[1].alpha, .001f)
        layout(list)
        list.viewTreeObserver.dispatchOnPreDraw()
        assertTrue(handle.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null))
        assertEquals(0f, rows[1].alpha, .001f)
        layout(list)
        list.viewTreeObserver.dispatchOnPreDraw()
        repeat(30) { frame() }
        assertEquals(1f, rows[1].alpha, .001f)
        assertSame(rows[1], list.getChildAt(0))
        assertEquals(listOf(1 to 0), changes)
    }

    @Test fun anImmediateSuccessfulDropWaitsForTheNeighbour() = fixture(motion = true) { list, rows, handle, changes ->
        start(handle, rows[1], 40f)
        drag(list, DragEvent.ACTION_DRAG_STARTED, rows[1], 120f)
        drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 161f)
        layout(list)
        list.viewTreeObserver.dispatchOnPreDraw()
        frame()
        drag(list, DragEvent.ACTION_DROP, rows[1], 161f)
        drag(list, DragEvent.ACTION_DRAG_ENDED, rows[1], 161f, true)
        assertEquals(0f, rows[1].alpha, .001f)
        repeat(30) { frame() }
        assertEquals(1f, rows[1].alpha, .001f)
        assertSame(rows[1], list.getChildAt(2))
        assertEquals(listOf(1 to 2), changes)
    }

    @Test fun cancellationAtTheOriginalPositionWaitsForTheReverseMotion() = fixture(motion = true) { list, rows, handle, changes ->
        start(handle, rows[1], 40f)
        drag(list, DragEvent.ACTION_DRAG_STARTED, rows[1], 120f)
        drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 161f)
        layout(list)
        list.viewTreeObserver.dispatchOnPreDraw()
        repeat(15) { frame() }
        drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 120f)
        layout(list)
        list.viewTreeObserver.dispatchOnPreDraw()
        frame()
        drag(list, DragEvent.ACTION_DRAG_ENDED, rows[1], 120f, false)
        assertEquals(0f, rows[1].alpha, .001f)
        repeat(30) { frame() }
        assertEquals(1f, rows[1].alpha, .001f)
        rows.forEachIndexed { index, row -> assertSame(row, list.getChildAt(index)) }
        assertTrue(changes.isEmpty())
    }

    @Test fun interruptingTheRevealRestoresEveryRow() = fixture(motion = true) { list, rows, handle, _ ->
        cancelMovedRow(list, rows, handle)
        layout(list)
        list.viewTreeObserver.dispatchOnPreDraw()
        repeat(15) { frame() }
        assertTrue(rows[1].alpha > 0f && rows[1].alpha < 1f)
        val otherHandle = (rows[2] as LinearLayout).getChildAt(0)
        assertTrue(otherHandle.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null))
        layout(list)
        list.viewTreeObserver.dispatchOnPreDraw()
        repeat(30) { frame() }
        rows.forEach { assertEquals(1f, it.alpha, .001f) }
    }

    private fun cancelMovedRow(list: LinearLayout, rows: List<View>, handle: View) {
        start(handle, rows[1], 40f)
        drag(list, DragEvent.ACTION_DRAG_STARTED, rows[1], 120f)
        drag(list, DragEvent.ACTION_DRAG_LOCATION, rows[1], 161f)
        layout(list)
        list.viewTreeObserver.dispatchOnPreDraw()
        repeat(15) { frame() }
        drag(list, DragEvent.ACTION_DRAG_ENDED, rows[1], 161f, false)
    }

    private fun frame() = Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(16))

    private fun scrollingFixture(up: Boolean) {
        org.robolectric.shadows.ShadowChoreographer.setPaused(true)
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        Robolectric.buildActivity(Activity::class.java).setup().visible().use { controller ->
            val activity = controller.get()
            val scroll = ScrollView(activity)
            val content = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            scroll.addView(content)
            activity.setContentView(scroll, android.view.ViewGroup.LayoutParams(300, 240))
            content.addView(View(activity), LinearLayout.LayoutParams(300, 200))
            val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            content.addView(list, LinearLayout.LayoutParams(300, -2))
            content.addView(View(activity), LinearLayout.LayoutParams(300, 400))
            val changes = mutableListOf<Pair<Int, Int>>()
            val ordering = PlaceOrderDrag(list, 0xff444444.toInt()) { a, b -> changes.add(a to b) }
            val rows = (0..3).map {
                LinearLayout(activity).apply {
                    addView(View(activity), LinearLayout.LayoutParams(48, 80))
                    list.addView(this, LinearLayout.LayoutParams(300, 80))
                    ordering.attach(this, getChildAt(0))
                }
            }
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(32))
            assertTrue(list.isAttachedToWindow)
            scroll.measure(View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(240, View.MeasureSpec.EXACTLY))
            scroll.layout(0, 0, 300, 240)
            scroll.scrollTo(0, if (up) 400 else 160)
            val index = if (up) 3 else 1
            val row = rows[index]
            val handle = row.getChildAt(0)
            start(handle, row, 40f)
            drag(list, DragEvent.ACTION_DRAG_STARTED, row, index * 80f + 40)
            val viewport = IntArray(2)
            scroll.getLocationOnScreen(viewport)
            val pointer = viewport[1] + if (up) 16 else 224
            val position = IntArray(2)
            list.getLocationOnScreen(position)
            drag(list, DragEvent.ACTION_DRAG_LOCATION, row, (pointer - position[1]).toFloat())
            repeat(60) {
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
            }
            assertEquals(if (up) 200 else 280, scroll.scrollY)
            list.getLocationOnScreen(position)
            val y = (pointer - position[1]).toFloat()
            drag(list, DragEvent.ACTION_DROP, row, y)
            drag(list, DragEvent.ACTION_DRAG_ENDED, row, y, true)
            assertEquals(listOf(index to if (up) 0 else 3), changes)
        }
    }

    private fun fixture(heights: List<Int> = listOf(80, 80, 80, 80), motion: Boolean = false,
        block: (LinearLayout, List<View>, View, MutableList<Pair<Int, Int>>) -> Unit) {
        if (motion) {
            org.robolectric.shadows.ShadowChoreographer.setPaused(true)
            org.robolectric.shadows.ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        }
        Robolectric.buildActivity(Activity::class.java).setup().visible().use { controller ->
            val context = controller.get()
            val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            context.setContentView(list)
            val changes = mutableListOf<Pair<Int, Int>>()
            val ordering = PlaceOrderDrag(list, 0xff444444.toInt()) { a, b -> changes.add(a to b) }
            val rows = heights.map { height ->
                LinearLayout(context).apply {
                    addView(View(context), LinearLayout.LayoutParams(48, height))
                    list.addView(this, LinearLayout.LayoutParams(300, height))
                    ordering.attach(this, getChildAt(0))
                }
            }
            if (motion) {
                repeat(2) { frame() }
                assertTrue(EditorMotion.enabled(list))
            }
            layout(list)
            block(list, rows, (rows[1] as LinearLayout).getChildAt(0), changes)
        }
    }

    private fun layout(list: View) {
        list.measure(View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(500, View.MeasureSpec.EXACTLY))
        list.layout(0, 0, 300, 500)
    }

    private fun start(handle: View, row: View, grab: Float) {
        val location = IntArray(2)
        row.getLocationOnScreen(location)
        val time = SystemClock.uptimeMillis()
        val movement = android.view.ViewConfiguration.get(handle.context).scaledTouchSlop + 1f
        for ((action, y) in listOf(MotionEvent.ACTION_DOWN to grab, MotionEvent.ACTION_MOVE to grab + movement)) {
            val event = MotionEvent.obtain(time, time + 20, action, location[0] + 24f, location[1] + y, 0)
            event.setLocation(24f, y)
            assertTrue(handle.dispatchTouchEvent(event))
            event.recycle()
        }
        assertEquals(.3f, row.alpha, .001f)
    }

    private fun drag(list: View, action: Int, row: View, y: Float, result: Boolean = false) {
        val event = ReflectionHelpers.callStaticMethod<DragEvent>(DragEvent::class.java, "obtain")
        ReflectionHelpers.setField(event, "mAction", action)
        ReflectionHelpers.setField(event, "mX", 24f)
        ReflectionHelpers.setField(event, "mY", y)
        ReflectionHelpers.setField(event, "mLocalState", row)
        ReflectionHelpers.setField(event, "mDragResult", result)
        list.dispatchDragEvent(event)
        ReflectionHelpers.callInstanceMethod<Unit>(event, "recycle")
    }
}

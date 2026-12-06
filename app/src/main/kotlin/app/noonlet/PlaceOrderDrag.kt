package app.noonlet

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Rect
import android.os.Bundle
import android.view.DragEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewConfiguration
import android.view.ViewTreeObserver
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.ScrollView
import kotlin.math.abs

/** Local drag state is committed only after a successful drop. */
internal class PlaceOrderDrag(
    private val list: LinearLayout,
    private val liftColor: Int,
    private val changed: (Int, Int) -> Unit,
) {
    private val items = ArrayList<View>()
    private var source: View? = null
    private var originalIndex = -1
    private var accepted = false
    private var pointerY = 0f
    private var shadowTouchY = 0
    private var previousPositions: Map<View, Float>? = null
    private var movingRow: View? = null
    private class PendingSettle(val row: View)
    private var pendingSettle: PendingSettle? = null
    private var positionMotion: Any? = null
    private val animatePositions = object : ViewTreeObserver.OnPreDrawListener {
        override fun onPreDraw(): Boolean {
            list.viewTreeObserver.removeOnPreDrawListener(this)
            val previous = previousPositions.orEmpty()
            previousPositions = null
            val lastAnimated = if (EditorMotion.enabled(list)) items.lastOrNull {
                it !== movingRow && (previous[it] ?: it.y) != it.top.toFloat()
            } else null
            val motion = if (lastAnimated != null) Any() else null
            positionMotion = motion
            for (row in items) {
                if (row === movingRow) { row.translationY = 0f; continue }
                row.animate().cancel()
                val offset = (previous[row] ?: row.y) - row.top
                row.translationY = if (EditorMotion.enabled(list)) offset else 0f
                if (row.translationY != 0f) {
                    val animation = row.animate().translationY(0f).setDuration(EditorMotion.DURATION)
                        .setInterpolator(DecelerateInterpolator())
                    if (row === lastAnimated) animation.withEndAction {
                        if (positionMotion === motion) {
                            positionMotion = null
                            pendingSettle?.let(::reveal)
                        }
                    }
                    animation.start()
                }
            }
            movingRow = null
            if (lastAnimated == null) pendingSettle?.let(::reveal)
            return true
        }
    }
    private val scrollStep = object : Runnable {
        override fun run() {
            if (source == null || !list.isAttachedToWindow) return
            var parent = list.parent
            while (parent != null && parent !is ScrollView) parent = parent.parent
            val scroll = parent as? ScrollView ?: return
            val visible = Rect()
            if (!scroll.getGlobalVisibleRect(visible)) return
            val edge = 48f * list.resources.displayMetrics.density
            val distance = when {
                pointerY < visible.top + edge -> pointerY - visible.top - edge
                pointerY > visible.bottom - edge -> pointerY - visible.bottom + edge
                else -> 0f
            }
            if (distance != 0f) {
                val location = IntArray(2)
                list.getLocationOnScreen(location)
                val hiddenAbove = (visible.top - location[1]).coerceAtLeast(0)
                val hiddenBelow = (location[1] + list.height - visible.bottom).coerceAtLeast(0)
                val step = (distance / 4).toInt().coerceIn(-24, 24)
                    .coerceIn(-hiddenAbove, hiddenBelow)
                scroll.scrollBy(0, step)
                list.getLocationOnScreen(location)
                place(pointerY - location[1])
            }
            list.postOnAnimation(this)
        }
    }

    init {
        list.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = Unit
            override fun onViewDetachedFromWindow(view: View) {
                list.removeCallbacks(scrollStep)
                list.viewTreeObserver.removeOnPreDrawListener(animatePositions)
                previousPositions = null
                movingRow = null
                pendingSettle = null
                positionMotion = null
                for (row in items) {
                    row.animate().cancel()
                    row.translationY = 0f
                    row.alpha = 1f
                }
                source?.alpha = 1f
                source = null
                accepted = false
            }
        })
        list.setOnDragListener { _, event ->
            val dragged = source
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> dragged != null && event.localState === dragged
                DragEvent.ACTION_DRAG_LOCATION -> {
                    if (dragged != null) {
                        val location = IntArray(2)
                        list.getLocationOnScreen(location)
                        pointerY = event.y + location[1]
                        place(event.y)
                    }
                    true
                }
                DragEvent.ACTION_DROP -> {
                    accepted = dragged != null
                    if (accepted) {
                        list.removeCallbacks(scrollStep)
                        place(event.y)
                    }
                    accepted
                }
                DragEvent.ACTION_DRAG_ENDED -> {
                    if (dragged != null) {
                        val destination = items.indexOf(dragged)
                        if (!accepted || !event.result) move(dragged, originalIndex)
                        val commit = accepted && event.result && originalIndex != destination
                        val from = originalIndex
                        source = null
                        accepted = false
                        list.removeCallbacks(scrollStep)
                        list.parent?.requestDisallowInterceptTouchEvent(false)
                        if (commit) changed(from, destination)
                        settle(dragged)
                    }
                    true
                }
                else -> dragged != null
            }
        }
    }

    fun attach(row: View, handle: View) {
        items.add(row)
        var downX = 0f
        var downY = 0f
        val slop = ViewConfiguration.get(list.context).scaledTouchSlop
        handle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    finishPendingSettle()
                    downX = event.rawX
                    downY = event.rawY
                    list.parent?.requestDisallowInterceptTouchEvent(true)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (source == null && abs(event.rawY - downY) > slop) {
                        row.animate().cancel()
                        row.alpha = 1f
                        val location = IntArray(2)
                        row.getLocationOnScreen(location)
                        val touchY = (downY - location[1]).toInt().coerceIn(0, row.height)
                        shadowTouchY = touchY
                        val shadow = object : View.DragShadowBuilder(row) {
                            private val background = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = liftColor }

                            override fun onDrawShadow(canvas: Canvas) {
                                val radius = 10f * row.resources.displayMetrics.density
                                canvas.drawRoundRect(0f, 0f, row.width.toFloat(), row.height.toFloat(), radius, radius, background)
                                row.draw(canvas)
                            }

                            override fun onProvideShadowMetrics(size: Point, touch: Point) {
                                size.set(row.width, row.height)
                                touch.set((downX - location[0]).toInt().coerceIn(0, row.width),
                                    touchY)
                            }
                        }
                        source = row
                        originalIndex = items.indexOf(row)
                        accepted = false
                        if (handle.startDragAndDrop(null, shadow, row, View.DRAG_FLAG_OPAQUE)) {
                            row.animate().cancel()
                            row.alpha = .3f
                            pointerY = event.rawY
                            list.postOnAnimation(scrollStep)
                        }
                        else {
                            source = null
                            list.parent?.requestDisallowInterceptTouchEvent(false)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (source == null) list.parent?.requestDisallowInterceptTouchEvent(false)
                    if (event.actionMasked == MotionEvent.ACTION_UP) handle.performClick()
                    true
                }
                else -> false
            }
        }
        handle.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.removeAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
                info.isClickable = false
                val index = items.indexOf(row)
                if (index > 0) info.addAction(AccessibilityNodeInfo.AccessibilityAction(
                    AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, AppLocales.text(list.context, R.string.move_up)))
                if (index < items.lastIndex) info.addAction(AccessibilityNodeInfo.AccessibilityAction(
                    AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, AppLocales.text(list.context, R.string.move_down)))
            }

            override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
                val index = items.indexOf(row)
                val destination = when (action) {
                    AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> index - 1
                    AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> index + 1
                    else -> return super.performAccessibilityAction(host, action, args)
                }
                if (destination !in items.indices) return false
                finishPendingSettle()
                move(row, destination)
                changed(index, destination)
                settle(row)
                return true
            }
        }
    }

    private fun move(row: View, destination: Int) {
        val current = items.indexOf(row)
        if (current == destination || destination !in items.indices) return
        val focus = row.findFocus()
        val accessibilityFocus = accessibilityFocus(row)
        if (EditorMotion.enabled(list) && previousPositions == null) {
            previousPositions = items.associateWith { it.y }
            movingRow = row
            positionMotion = null
            for (item in items) item.animate().cancel()
            list.viewTreeObserver.addOnPreDrawListener(animatePositions)
        }
        items.removeAt(current)
        items.add(destination, row)
        list.removeView(row)
        list.addView(row, destination)
        focus?.requestFocus()
        accessibilityFocus?.post {
            accessibilityFocus.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        }
    }

    private fun accessibilityFocus(view: View): View? {
        if (view.isAccessibilityFocused) return view
        if (view is ViewGroup) for (index in 0 until view.childCount)
            accessibilityFocus(view.getChildAt(index))?.let { return it }
        return null
    }

    private fun settle(row: View) {
        if (EditorMotion.enabled(list) && row.isAttachedToWindow) {
            val pending = PendingSettle(row)
            pendingSettle = pending
            if (previousPositions != null || positionMotion != null) row.alpha = 0f
            else reveal(pending)
        } else row.alpha = 1f
    }

    private fun reveal(pending: PendingSettle) {
        if (pendingSettle !== pending) return
        if (EditorMotion.enabled(pending.row)) {
            pending.row.animate().alpha(1f).setDuration(EditorMotion.DURATION).withEndAction {
                if (pendingSettle === pending) pendingSettle = null
            }.start()
        } else {
            pendingSettle = null
            pending.row.alpha = 1f
        }
    }

    private fun finishPendingSettle() {
        val pending = pendingSettle ?: return
        pendingSettle = null
        positionMotion = null
        list.viewTreeObserver.removeOnPreDrawListener(animatePositions)
        previousPositions = null
        movingRow = null
        for (item in items) {
            item.animate().cancel()
            item.translationY = 0f
            item.alpha = 1f
        }
        pending.row.alpha = 1f
    }

    private fun place(y: Float) {
        val row = source ?: return
        val index = items.indexOf(row)
        val centers = FloatArray(items.size)
        var slotTop = list.paddingTop.toFloat()
        var sourceTop = slotTop
        for ((position, item) in items.withIndex()) {
            val margins = item.layoutParams as? ViewGroup.MarginLayoutParams
            slotTop += margins?.topMargin ?: 0
            if (position == index) sourceTop = slotTop
            centers[position] = slotTop + item.height / 2f
            slotTop += item.height + (margins?.bottomMargin ?: 0)
        }
        val top = y - shadowTouchY
        val bottom = top + row.height
        var destination = index
        if (top < sourceTop) {
            while (destination > 0 && top < centers[destination - 1]) destination--
        } else {
            while (destination < items.lastIndex && bottom > centers[destination + 1]) destination++
        }
        move(row, destination)
    }
}

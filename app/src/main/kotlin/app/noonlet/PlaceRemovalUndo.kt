package app.noonlet

import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.LinearLayout

internal class PlaceRemovalUndo(
    private val ui: EditorUi,
    private val current: () -> WidgetSettings?,
    private val changed: () -> Unit,
) {
    private data class Removal(
        val settings: WidgetSettings,
        val place: String,
        val index: Int,
        val remaining: Array<String>,
        val expires: Long,
    )

    private val handler = Handler(Looper.getMainLooper())
    private var pending: Removal? = null
    private var container: FrameLayout? = null
    private var anchor: View? = null
    private var bar: LinearLayout? = null
    private var rendered: Removal? = null
    private var foreground = false
    private val expire = Runnable { clear() }
    private val position = Runnable { positionBar() }
    private val layout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> positionBar() }

    fun bind(parent: FrameLayout, action: View?) {
        detach()
        container = parent
        anchor = action
        parent.addOnLayoutChangeListener(layout)
        action?.addOnLayoutChangeListener(layout)
        refresh()
    }

    fun remove(place: String) {
        val settings = current() ?: return
        val index = settings.cities.indexOf(place)
        if (index < 0 || settings.cities.size <= 1) return
        val remaining = settings.cities.filterIndexed { position, _ -> position != index }.toTypedArray()
        val timeout = timeout()
        pending = Removal(settings, place, index, remaining.copyOf(), SystemClock.elapsedRealtime() + timeout)
        handler.removeCallbacks(expire)
        handler.postDelayed(expire, timeout)
        settings.cities = remaining
        changed()
        refresh()
    }

    fun refresh() {
        val removal = pending ?: return
        if (current() !== removal.settings || !removal.settings.cities.contentEquals(removal.remaining) ||
            SystemClock.elapsedRealtime() >= removal.expires) {
            clear()
            return
        }
        if (!foreground || anchor == null || container == null) return
        if (rendered === removal && bar != null) { positionBar(); return }
        hideBar()
        val row = ui.horizontal().apply {
            tag = "place-removal-undo"
            minimumHeight = ui.dp(56f)
            setPadding(ui.dp(16f), ui.dp(4f), ui.dp(4f), ui.dp(4f))
            background = ui.shape(ui.palette.controlSurface, 12f)
            elevation = ui.dp(6f).toFloat()
        }
        val name = CityCatalog.name(ui.context, removal.place, ui.locale())
        row.addView(ui.text(ui.tr(R.string.place_removed, name), 14f, ui.palette.text).apply {
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(ui.button(ui.tr(R.string.undo), Color.TRANSPARENT, ui.palette.accent).apply {
            tag = "undo-place-removal"
            minimumHeight = ui.dp(48f)
            minimumWidth = ui.dp(64f)
            setPadding(ui.dp(12f), ui.dp(8f), ui.dp(12f), ui.dp(8f))
            setOnClickListener { restore(this) }
        }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = ui.dp(8f) })
        bar = row
        rendered = removal
        container?.addView(row, FrameLayout.LayoutParams(0, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        handler.post(position)
    }

    fun resume() { foreground = true; refresh() }

    fun pause() { foreground = false; hideBar() }

    fun close() { clear(); detach() }

    private fun restore(action: View) {
        refresh()
        val removal = pending ?: return
        val focused = action.hasFocus()
        val accessibilityFocused = action.isAccessibilityFocused
        val values = removal.settings.cities.toMutableList()
        values.add(removal.index, removal.place)
        clear()
        removal.settings.cities = values.toTypedArray()
        changed()
        val target = container?.findViewWithTag<View>("city-remove:${removal.place}")
        if (focused) target?.requestFocus()
        if (accessibilityFocused) target?.let {
            it.post { it.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) }
        }
    }

    private fun positionBar() {
        val row = bar ?: return
        val parent = container ?: return
        val action = anchor ?: return
        if (action.width == 0 || !action.isAttachedToWindow) return
        val parentPosition = IntArray(2)
        val actionPosition = IntArray(2)
        parent.getLocationOnScreen(parentPosition)
        action.getLocationOnScreen(actionPosition)
        val bottom = parent.height - (actionPosition[1] - parentPosition[1]) + ui.dp(8f)
        val params = row.layoutParams as FrameLayout.LayoutParams
        if (params.width != action.width || params.bottomMargin != bottom) {
            params.width = action.width
            params.bottomMargin = bottom
            row.layoutParams = params
        }
    }

    private fun timeout(): Long {
        val manager = ui.context.getSystemService(AccessibilityManager::class.java)
        return when {
            Build.VERSION.SDK_INT >= 29 -> manager.getRecommendedTimeoutMillis(5_000,
                AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS).coerceAtLeast(5_000)
            manager.isTouchExplorationEnabled -> 30_000
            else -> 5_000
        }.toLong()
    }

    private fun clear() {
        handler.removeCallbacks(expire)
        pending = null
        hideBar()
    }

    private fun hideBar() {
        handler.removeCallbacks(position)
        bar?.let { container?.removeView(it) }
        bar = null
        rendered = null
    }

    private fun detach() {
        hideBar()
        container?.removeOnLayoutChangeListener(layout)
        anchor?.removeOnLayoutChangeListener(layout)
        container = null
        anchor = null
    }
}

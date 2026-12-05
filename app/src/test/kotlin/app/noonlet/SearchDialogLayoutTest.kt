package app.noonlet

import android.app.Activity
import android.content.Context
import android.os.Looper
import android.graphics.Rect
import android.view.Gravity
import android.view.View
import android.widget.EditText
import java.time.Duration
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34, 36], qualifiers = "en-rUS-w400dp-h850dp-mdpi")
class SearchDialogLayoutTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Before fun prepare() {
        AppLocales.setLanguage(context, "en")
        CityCatalog.prepare(context, Locale.ENGLISH).get(30, TimeUnit.SECONDS)
    }

    @Test fun placeSearchKeepsItsWindowOriginWhenTheResultCountChanges() {
        Robolectric.buildActivity(MainActivity::class.java).setup().visible().use { controller ->
            val activity = controller.get()
            activity.placePicker.show(true, emptySet()) {}
            val dialog = DialogTestFixtures.latest()
            fun layout() = DialogTestFixtures.layout(dialog.window!!.decorView, 360, 800)
            layout()
            val origin = dialog.window!!.attributes.y
            val input = dialog.window!!.decorView.findViewWithTag<EditText>("place-search")
            val initial = dialog.window!!.decorView.height
            for (query in listOf("Lisbon", "unmatched-place", "")) {
                input.setText(query)
                layout()
                assertEquals(Gravity.TOP or Gravity.CENTER_HORIZONTAL,
                    dialog.window!!.attributes.gravity and Gravity.DISPLAY_CLIP_VERTICAL.inv())
                assertEquals(origin, dialog.window!!.attributes.y)
            }
            input.setText("unmatched-place")
            layout()
            assertTrue(dialog.window!!.decorView.height <= initial)
        }
    }

    @Test fun keyboardFrameDoesNotPushAnUnresizedSearchWindowAboveItsOrigin() {
        Robolectric.buildActivity(MainActivity::class.java).setup().visible().use { controller ->
            val activity = controller.get()
            activity.placePicker.show(true, emptySet()) {}
            val dialog = DialogTestFixtures.latest()
            DialogTestFixtures.layout(dialog.window!!.decorView, 360, 800)
            val attributes = dialog.window!!.attributes
            val fullFrame = Rect(0, 24, 400, 824)
            val keyboardFrame = Rect(0, 24, 400, 524)
            val windowFrame = Rect()
            Gravity.apply(attributes.gravity, 360, 700, fullFrame, 0, attributes.y, windowFrame)
            val origin = windowFrame.top
            Gravity.applyDisplay(attributes.gravity, keyboardFrame, windowFrame)
            assertEquals(origin, windowFrame.top)
            assertTrue(windowFrame.bottom <= keyboardFrame.bottom)
        }
    }

    @Test fun weatherSearchKeepsItsOriginAcrossLoadingEmptyFailureAndResults() {
        Robolectric.buildActivity(Activity::class.java).setup().visible().use { controller ->
            val requests = mutableListOf<CompletableFuture<List<WeatherPlace>>>()
            val dialog = WeatherLocationDialog.show(controller.get(), Locale.ENGLISH, true, null,
                searchPlaces = { _, _ -> CompletableFuture<List<WeatherPlace>>().also(requests::add) }) {}
            val root = dialog.window!!.decorView
            fun layout() = DialogTestFixtures.layout(root, 360, 800)
            layout()
            val origin = dialog.window!!.attributes.y
            val initial = root.height
            val input = root.findViewWithTag<EditText>("weather-location-search")
            input.setText("Town")
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
            layout()
            assertEquals(origin, dialog.window!!.attributes.y)
            requests.last().complete(emptyList())
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            layout()
            assertEquals(origin, dialog.window!!.attributes.y)
            input.setText("Other")
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
            requests.last().completeExceptionally(IllegalStateException())
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            layout()
            assertEquals(origin, dialog.window!!.attributes.y)
            input.setText("Sample")
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
            requests.last().complete(List(7) { WeatherPlace("Sample town $it", 51000000 + it, 6000000) })
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            layout()
            assertEquals(origin, dialog.window!!.attributes.y)
            assertNotNull(root.findViewWithTag<View>("weather-location-result:6"))
            input.setText("")
            layout()
            assertEquals(origin, dialog.window!!.attributes.y)
            assertEquals(initial, root.height)
        }
    }
}

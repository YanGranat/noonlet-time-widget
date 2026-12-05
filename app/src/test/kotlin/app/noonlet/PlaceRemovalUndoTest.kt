package app.noonlet

import android.content.Context
import android.graphics.Rect
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import android.widget.ScrollView
import java.time.Duration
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
@Config(sdk = [26, 36], qualifiers = "en-rUS-w400dp-h850dp-mdpi")
class PlaceRemovalUndoTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val places = arrayOf("Europe/Oslo", "America/Lima", "Asia/Tokyo", "Africa/Accra")

    @Before fun prepare() {
        for (name in listOf("noonlet_widgets", "widget_drafts", "widget_configuration", "MainActivity"))
            context.getSharedPreferences(name, 0).edit().clear().commit()
        AppLocales.setLanguage(context, "en")
        WidgetSettingsStore.saveUnplaced(context, true, WidgetSettings.defaults(true).apply {
            cities = places.copyOf()
        })
    }

    @Test fun undoRestoresTheOriginalPositionAndPreservesOtherEdits() {
        Robolectric.buildActivity(MainActivity::class.java, EditorIntents.create(context, true))
            .setup().visible().use { controller ->
                val activity = controller.get()
                val root = activity.findViewById<View>(android.R.id.content)
                WidgetTestViews.reveal(root, "cities")
                activity.session.settings.textSize = 57
                root.findViewWithTag<View>("city-remove:America/Lima").performClick()
                assertArrayEquals(arrayOf("Europe/Oslo", "Asia/Tokyo", "Africa/Accra"), activity.session.settings.cities)
                val undo = root.findViewWithTag<View>("undo-place-removal")
                assertNotNull(undo)
                activity.session.settings.dateSize = 20
                undo.performClick()
                assertArrayEquals(places, activity.session.settings.cities)
                assertEquals(57, activity.session.settings.textSize)
                assertEquals(20, activity.session.settings.dateSize)
                assertNull(root.findViewWithTag<View>("place-removal-undo"))
                undo.performClick()
                assertArrayEquals(places, activity.session.settings.cities)
                controller.pause()
                assertArrayEquals(places, WidgetSettingsStore.loadUnplaced(context, true).cities)
            }
    }

    @Test fun repeatedRemovalOffersOnlyTheLastPlaceAndProtectsTheLastRemainingPlace() {
        Robolectric.buildActivity(MainActivity::class.java, EditorIntents.create(context, true))
            .setup().visible().use { controller ->
                val activity = controller.get()
                val root = activity.findViewById<View>(android.R.id.content)
                WidgetTestViews.reveal(root, "cities")
                root.findViewWithTag<View>("city-remove:America/Lima").performClick()
                root.findViewWithTag<View>("city-remove:Asia/Tokyo").performClick()
                root.findViewWithTag<View>("undo-place-removal").performClick()
                assertArrayEquals(arrayOf("Europe/Oslo", "Asia/Tokyo", "Africa/Accra"), activity.session.settings.cities)
                root.findViewWithTag<View>("city-remove:Europe/Oslo").performClick()
                root.findViewWithTag<View>("city-remove:Asia/Tokyo").performClick()
                assertArrayEquals(arrayOf("Africa/Accra"), activity.session.settings.cities)
                assertFalse(root.findViewWithTag<View>("city-remove:Africa/Accra").isEnabled)
                activity.removePlace("Africa/Accra")
                activity.removePlace("Europe/Oslo")
                root.findViewWithTag<View>("undo-place-removal").performClick()
                assertArrayEquals(arrayOf("Asia/Tokyo", "Africa/Accra"), activity.session.settings.cities)
            }
    }

    @Test fun expiryCommitsRemovalAndAnOldButtonCannotRestoreIt() {
        Robolectric.buildActivity(MainActivity::class.java, EditorIntents.create(context, true))
            .setup().visible().use { controller ->
                val activity = controller.get()
                val root = activity.findViewById<View>(android.R.id.content)
                WidgetTestViews.reveal(root, "cities")
                val started = SystemClock.uptimeMillis()
                root.findViewWithTag<View>("city-remove:America/Lima").performClick()
                val undo = root.findViewWithTag<View>("undo-place-removal")
                assertNotNull(undo)
                val untilVisible = (started + 4_900 - SystemClock.uptimeMillis()).coerceAtLeast(0)
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(untilVisible))
                assertNotNull("Elapsed: ${SystemClock.uptimeMillis() - started}",
                    root.findViewWithTag<View>("place-removal-undo"))
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1_100))
                assertNull(root.findViewWithTag<View>("place-removal-undo"))
                undo.performClick()
                assertArrayEquals(arrayOf("Europe/Oslo", "Asia/Tokyo", "Africa/Accra"), activity.session.settings.cities)
            }
    }

    @Test fun changesToThePlaceListCannotRestoreDuplicatesOrExceedCapacity() {
        Robolectric.buildActivity(MainActivity::class.java, EditorIntents.create(context, true))
            .setup().visible().use { controller ->
                val activity = controller.get()
                val root = activity.findViewById<View>(android.R.id.content)
                WidgetTestViews.reveal(root, "cities")
                root.findViewWithTag<View>("city-remove:America/Lima").performClick()
                val undo = root.findViewWithTag<View>("undo-place-removal")
                activity.session.settings.cities = places.copyOf()
                activity.refreshSettingsSections(EditorSection.CITIES)
                undo.performClick()
                assertArrayEquals(places, activity.session.settings.cities)
                assertNull(root.findViewWithTag<View>("place-removal-undo"))
                root.findViewWithTag<View>("city-remove:America/Lima").performClick()
                val reorderedUndo = root.findViewWithTag<View>("undo-place-removal")
                assertNotNull(reorderedUndo)
                val handle = root.findViewWithTag<View>("city-drag:Europe/Oslo")
                assertTrue(handle.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, null))
                val reordered = arrayOf("Asia/Tokyo", "Europe/Oslo", "Africa/Accra")
                assertArrayEquals(reordered, activity.session.settings.cities)
                assertNull(root.findViewWithTag<View>("place-removal-undo"))
                reorderedUndo.performClick()
                assertArrayEquals(reordered, activity.session.settings.cities)
            }
    }

    @Test fun backgroundReturnKeepsUnexpiredUndoAndAnotherEditorInvalidatesIt() {
        Robolectric.buildActivity(MainActivity::class.java).setup().visible().use { controller ->
            val activity = controller.get()
            var root = activity.findViewById<View>(android.R.id.content)
            fun tab(label: String) = DialogTestFixtures.all(root, TextView::class.java)
                .first { it.text.toString() == label && it.isClickable }.performClick()
            tab("World clock")
            root = activity.findViewById(android.R.id.content)
            WidgetTestViews.reveal(root, "cities")
            root.findViewWithTag<View>("city-remove:America/Lima").performClick()
            controller.pause().stop().restart().start().resume().visible()
            root = activity.findViewById(android.R.id.content)
            val undo = root.findViewWithTag<View>("undo-place-removal")
            assertNotNull(undo)
            tab("Clock")
            root = activity.findViewById(android.R.id.content)
            assertNull(root.findViewWithTag<View>("place-removal-undo"))
            undo.performClick()
            tab("World clock")
            assertArrayEquals(arrayOf("Europe/Oslo", "Asia/Tokyo", "Africa/Accra"), activity.session.settings.cities)
        }
    }

    @Test fun undoBarDoesNotResizeTheEditorAndStaysAboveItsPrimaryAction() {
        Robolectric.buildActivity(MainActivity::class.java, EditorIntents.create(context, true))
            .setup().visible().use { controller ->
                val activity = controller.get()
                val root = activity.findViewById<View>(android.R.id.content)
                WidgetTestViews.reveal(root, "cities")
                WidgetTestViews.prepare(root)
                val scroll = DialogTestFixtures.first(root, ScrollView::class.java)!!
                val height = scroll.height
                root.findViewWithTag<View>("city-remove:America/Lima").performClick()
                repeat(2) {
                    Shadows.shadowOf(Looper.getMainLooper()).idle()
                    WidgetTestViews.prepare(root)
                }
                val bar = root.findViewWithTag<View>("place-removal-undo")
                val action = root.findViewWithTag<View>("action-add-widget")
                assertEquals(height, scroll.height)
                assertEquals(action.width, bar.width)
                val visible = Rect()
                assertTrue(bar.getGlobalVisibleRect(visible))
                assertEquals(bar.height, visible.height())
                val position = IntArray(2)
                action.getLocationOnScreen(position)
                assertTrue(visible.bottom < position[1])
            }
    }
}

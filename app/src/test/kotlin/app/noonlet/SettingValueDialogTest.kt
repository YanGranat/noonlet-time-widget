package app.noonlet

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.os.Looper
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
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
class SettingValueDialogTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Before fun prepare() {
        for (name in listOf("noonlet_widgets", "widget_drafts", "widget_configuration", "MainActivity"))
            context.getSharedPreferences(name, 0).edit().clear().commit()
        AppLocales.setLanguage(context, "en")
    }

    @Test fun invalidNumbersAndOffStepValuesKeepTheDialogOpenWithoutApplying() {
        Robolectric.buildActivity(Activity::class.java).setup().visible().use { controller ->
            val selected = mutableListOf<Int>()
            val dialog = SettingValueDialog.show(controller.get(), "Offset", 0, -10, 90, 10, selected::add)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val input = dialog.window!!.decorView.findViewWithTag<EditText>("setting-value-input")
            val error = dialog.window!!.decorView.findViewWithTag<TextView>("setting-value-error")
            DialogTestFixtures.layout(dialog.window!!.decorView, 360, 800)
            for (text in listOf("", "2147483648", "-20", "100", "35")) {
                input.setText(text)
                assertEquals(AppTheme.palette(controller.get()).muted, error.currentTextColor)
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
                DialogTestFixtures.layout(dialog.window!!.decorView, 360, 800)
                assertTrue(text, dialog.isShowing)
                assertTrue(text, selected.isEmpty())
                assertEquals(text, View.VISIBLE, error.visibility)
                assertTrue(text, error.text.isNotEmpty())
                assertTrue(text, error.height >= error.lineHeight + error.paddingTop + error.paddingBottom)
            }
            input.setText("-10")
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            assertFalse(dialog.isShowing)
            assertEquals(listOf(-10), selected)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            assertEquals(listOf(-10), selected)
        }
    }

    @Test fun cancellationKeepsTheValueAndKeyboardDoneAppliesOnce() {
        Robolectric.buildActivity(Activity::class.java).setup().visible().use { controller ->
            val selected = mutableListOf<Int>()
            val cancelled = SettingValueDialog.show(controller.get(), "Size", 20, 1, 65, 1, selected::add)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            cancelled.window!!.decorView.findViewWithTag<EditText>("setting-value-input").setText("61")
            cancelled.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertTrue(selected.isEmpty())
            val saved = SettingValueDialog.show(controller.get(), "Size", 20, 1, 65, 1, selected::add)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val input = saved.window!!.decorView.findViewWithTag<EditText>("setting-value-input")
            input.setText("65")
            input.onEditorAction(EditorInfo.IME_ACTION_DONE)
            assertEquals(listOf(65), selected)
            assertFalse(saved.isShowing)
        }
    }

    @Test fun exactEntryUpdatesTheSliderAndPersistsWithoutChangingOtherFields() {
        Robolectric.buildActivity(MainActivity::class.java).setup().visible().use { controller ->
            val activity = controller.get()
            val root = activity.findViewById<View>(android.R.id.content)
            WidgetTestViews.reveal(root, "time")
            val value = root.findViewWithTag<TextView>("slider-value:Time size")
            assertTrue(value.performClick())
            val dialog = DialogTestFixtures.latest()
            dialog.window!!.decorView.findViewWithTag<EditText>("setting-value-input").setText("61")
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            assertEquals(61, activity.session.settings.textSize)
            assertEquals("61", value.text.toString())
            assertEquals(16, activity.session.settings.dateSize)
            root.findViewWithTag<View>("slider-reset:Time size").performClick()
            assertEquals(56, activity.session.settings.textSize)
            assertEquals("56", value.text.toString())
            value.performClick()
            val second = DialogTestFixtures.latest()
            second.window!!.decorView.findViewWithTag<EditText>("setting-value-input").setText("62")
            second.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            controller.pause()
            assertEquals(62, WidgetSettingsStore.loadUnplaced(context, false).textSize)
            assertEquals(16, WidgetSettingsStore.loadUnplaced(context, false).dateSize)
        }
    }
}

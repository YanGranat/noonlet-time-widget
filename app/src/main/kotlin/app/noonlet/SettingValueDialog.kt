package app.noonlet

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

internal object SettingValueDialog {
    fun show(context: Context, title: String, current: Int, minimum: Int, maximum: Int,
        step: Int, changed: (Int) -> Unit): AlertDialog {
        val palette = AppTheme.palette(context)
        fun dp(value: Int) = AppDialogBuilder.dp(context, value)
        val input = EditText(context).apply {
            tag = "setting-value-input"
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_NUMBER or
                if (minimum < 0) InputType.TYPE_NUMBER_FLAG_SIGNED else 0
            imeOptions = EditorInfo.IME_ACTION_DONE
            filters = arrayOf(InputFilter.LengthFilter(12))
            setText(current.toString())
            setTextColor(palette.text)
            textSize = 16f
            contentDescription = title
        }
        val range = AppLocales.text(context, R.string.setting_value_range, minimum, maximum)
        val error = TextView(context).apply {
            tag = "setting-value-error"
            textSize = 13f
            text = range
            minLines = 2
            setTextColor(palette.muted)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0, dp(8), 0, 0)
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
                error.text = range
                error.setTextColor(palette.muted)
            }
            override fun afterTextChanged(text: Editable?) = Unit
        })
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(16), dp(24), dp(8))
            addView(input, LinearLayout.LayoutParams(-1, dp(56)))
            addView(error, LinearLayout.LayoutParams(-1, -2))
        }
        val dialog = AppDialogBuilder(context).setTitle(title).setView(body)
            .setNegativeButton(AppLocales.text(context, R.string.cancel), null)
            .setPositiveButton(AppLocales.text(context, R.string.save), null).create()
        fun showError(message: String) {
            error.text = message
            error.setTextColor(if (palette.isDark) Color.rgb(255, 180, 171) else Color.rgb(186, 26, 26))
            error.post {
                if (dialog.isShowing)
                    error.requestRectangleOnScreen(Rect(0, 0, error.width, error.height), true)
            }
        }
        fun commit() {
            if (!dialog.isShowing) return
            val number = input.text.toString().trim().toIntOrNull()
            if (number == null || number !in minimum..maximum) {
                showError(range)
                return
            }
            if ((number.toLong() - minimum) % step != 0L) {
                showError(AppLocales.text(context, R.string.setting_value_step, step, minimum))
                return
            }
            dialog.dismiss()
            changed(number)
        }
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { commit() }
            input.requestFocus()
            input.selectAll()
            dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        }
        input.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) { commit(); true } else false
        }
        dialog.show()
        return dialog
    }
}

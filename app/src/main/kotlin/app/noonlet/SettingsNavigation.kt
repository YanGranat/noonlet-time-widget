package app.noonlet

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast

internal object SettingsNavigation {
    fun open(context: Context, intent: Intent, errorMessage: Int = R.string.weather_settings_unavailable): Boolean = try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        unavailable(context, errorMessage)
    } catch (_: SecurityException) {
        unavailable(context, errorMessage)
    }

    private fun unavailable(context: Context, errorMessage: Int): Boolean {
        Toast.makeText(context, AppLocales.text(context, errorMessage),
            Toast.LENGTH_LONG).show()
        return false
    }
}

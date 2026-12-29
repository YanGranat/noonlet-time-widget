package app.noonlet

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build

internal fun Context.observeClockChanges(receiver: BroadcastReceiver, includeAlarms: Boolean = false) {
    val filter = IntentFilter(Intent.ACTION_TIME_CHANGED).apply {
        addAction(Intent.ACTION_TIMEZONE_CHANGED)
        if (includeAlarms) addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
    }
    if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
    else registerReceiver(receiver, filter)
}

/** Refresh static thumbnails when the clock changes without a trip through onResume. */
internal abstract class WidgetGalleryActivity : AppScreenActivity() {
    private val clockChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            renderScreen()
        }
    }

    override fun onResume() {
        super.onResume()
        observeClockChanges(clockChanged)
    }

    override fun onPause() {
        unregisterReceiver(clockChanged)
        super.onPause()
    }
}
